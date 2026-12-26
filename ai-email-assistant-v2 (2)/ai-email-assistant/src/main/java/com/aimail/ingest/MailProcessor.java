package com.aimail.ingest;

import com.aimail.classify.Addr;
import com.aimail.classify.ClassifierService;
import com.aimail.draft.DraftService;
import com.aimail.gmail.GmailService;
import com.aimail.gmail.RawMail;
import com.aimail.model.AccountEntity;
import com.aimail.model.Category;
import com.aimail.model.EmailEntity;
import com.aimail.repo.AccountRepo;
import com.aimail.repo.EmailRepo;
import com.aimail.service.AuditService;
import com.aimail.subs.SubscriptionService;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * The per-message pipeline: fetch -> classify -> (auto-trash) -> store -> subscription tracking -> AI draft.
 * Idempotent: safe to run twice for the same message (Kafka may redeliver, syncs may overlap).
 */
@Service
public class MailProcessor {
    private static final Logger log = LoggerFactory.getLogger(MailProcessor.class);

    private final GmailService gmail;
    private final ClassifierService classifier;
    private final DraftService drafts;
    private final EmailRepo emails;
    private final AccountRepo accounts;
    private final AuditService audit;
    private final SubscriptionService subscriptions;
    private final MeterRegistry metrics;

    public MailProcessor(GmailService gmail, ClassifierService classifier, DraftService drafts, EmailRepo emails,
                         AccountRepo accounts, AuditService audit, SubscriptionService subscriptions,
                         MeterRegistry metrics) {
        this.gmail = gmail;
        this.classifier = classifier;
        this.drafts = drafts;
        this.emails = emails;
        this.accounts = accounts;
        this.audit = audit;
        this.subscriptions = subscriptions;
        this.metrics = metrics;
    }

    /** Entry point for queue events: fetches the message from Gmail, then processes it. */
    public void process(long accountId, String gmailId) throws IOException {
        AccountEntity acc = accounts.findById(accountId).orElse(null);
        if (acc == null || emails.existsByAccountIdAndGmailId(accountId, gmailId)) return;
        processRaw(acc, gmail.fetch(acc, gmailId));
    }

    /** Processes an already-fetched message. Returns false if it was a duplicate. */
    public boolean processRaw(AccountEntity acc, RawMail m) throws IOException {
        if (emails.existsByAccountIdAndGmailId(acc.id, m.gmailId())) return false;
        ClassifierService.Result r = classifier.classify(acc, m);

        EmailEntity e = new EmailEntity();
        e.accountId = acc.id;
        e.gmailId = m.gmailId();
        e.threadId = m.threadId();
        e.messageIdHeader = m.messageIdHeader();
        e.sender = cut(m.from(), 500);
        e.senderEmail = Addr.email(m.from());
        e.subject = cut(m.subject(), 1000);
        e.snippet = cut(m.snippet(), 1000);
        e.body = m.body();
        e.summary = cut(r.summary(), 2000);
        e.category = r.category();
        e.categoryReason = cut(r.reason(), 500);
        e.priority = r.priority();
        e.confidence = r.confidence();
        e.autopay = r.autopay().detected();
        e.autopayUpcoming = r.autopay().upcoming();
        e.autopayAmount = r.autopay().amount();
        e.autopayDate = r.autopay().date();
        e.unsubscribeUrl = unsubscribeUrl(m.listUnsubscribe());
        e.flags = cut(String.join("|", r.flags()), 1000);
        e.receivedAt = m.receivedAt();

        if (m.labels().contains("TRASH")) {
            e.category = Category.TRASH;
            e.trashed = true;
            e.categoryReason = "You trashed this in Gmail";
        } else if (r.category() == Category.TRASH) {
            gmail.trash(acc, m.gmailId());          // reversible: Gmail Trash, NOT permanent delete
            e.trashed = true;
            e.autoTrashed = true;
            audit.log(acc.id, "AUTO_TRASHED", e.subject + " (" + e.sender + ") - " + e.categoryReason);
        }

        try {
            emails.save(e);
        } catch (DataIntegrityViolationException dup) {
            return false;                           // another worker stored it first
        }
        metrics.counter("mailpilot.mail.processed", "category", e.category.name()).increment();

        if (e.autopay && !e.trashed) {
            try {
                subscriptions.recordFrom(acc, e);
            } catch (RuntimeException ex) {
                log.warn("subscription tracking failed for email {}: {}", e.id, ex.toString());
            }
        }
        if (!e.trashed) {
            try {
                drafts.generate(acc, e, null, null);
            } catch (RuntimeException ex) {
                log.warn("draft failed for email {}: {}", e.id, ex.toString());
            }
        }
        return true;
    }

    private static String unsubscribeUrl(String header) {
        if (header == null) return null;
        int a = header.indexOf("<http");
        if (a < 0) return null;
        int b = header.indexOf('>', a);
        return b > a ? cut(header.substring(a + 1, b), 1000) : null;
    }

    private static String cut(String s, int n) {
        return s == null ? null : (s.length() <= n ? s : s.substring(0, n));
    }
}
