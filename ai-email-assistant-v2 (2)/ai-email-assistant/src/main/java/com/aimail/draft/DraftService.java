package com.aimail.draft;

import com.aimail.ai.AiService;
import com.aimail.classify.Addr;
import com.aimail.gmail.GmailService;
import com.aimail.model.*;
import com.aimail.repo.DraftRepo;
import com.aimail.repo.EmailRepo;
import com.aimail.service.AuditService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * AI drafts are only ever PENDING suggestions. {@link #send} is the single place a reply leaves the
 * mailbox, and it requires explicit confirmation from the user's click in the UI.
 */
@Service
public class DraftService {
    private final AiService ai;
    private final GmailService gmail;
    private final DraftRepo drafts;
    private final EmailRepo emails;
    private final AuditService audit;

    public DraftService(AiService ai, GmailService gmail, DraftRepo drafts, EmailRepo emails, AuditService audit) {
        this.ai = ai;
        this.gmail = gmail;
        this.drafts = drafts;
        this.emails = emails;
        this.audit = audit;
    }

    /** Creates (replacing any previous pending draft) a new AI draft. Returns empty for no-reply senders. */
    public Optional<DraftReply> generate(AccountEntity acc, EmailEntity e, String tone, String notes) {
        String body = ai.draftReply(acc.email, e, tone, notes);
        if (body.isBlank()) return Optional.empty();

        for (DraftReply old : drafts.findByEmailIdAndStatus(e.id, DraftStatus.PENDING)) {
            old.status = DraftStatus.DISCARDED;
            drafts.save(old);
        }
        DraftReply d = new DraftReply();
        d.accountId = acc.id;
        d.emailId = e.id;
        d.body = body;
        d.tone = tone == null || tone.isBlank() ? "professional" : tone;
        return Optional.of(drafts.save(d));
    }

    /** Used when the email itself disappears (deleted in Gmail). */
    @org.springframework.transaction.annotation.Transactional
    public void discardAllFor(Long emailId) {
        drafts.deleteByEmailId(emailId);
    }

    public Optional<DraftReply> pendingFor(Long emailId) {
        return drafts.findFirstByEmailIdAndStatusOrderByCreatedAtDesc(emailId, DraftStatus.PENDING);
    }

    public List<DraftReply> pending(Long accountId) {
        return drafts.findByAccountIdAndStatusOrderByCreatedAtDesc(accountId, DraftStatus.PENDING);
    }

    public DraftReply edit(AccountEntity acc, Long draftId, String body) {
        DraftReply d = owned(acc, draftId);
        if (d.status != DraftStatus.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Draft already closed");
        d.body = body;
        return drafts.save(d);
    }

    public void discard(AccountEntity acc, Long draftId) {
        DraftReply d = owned(acc, draftId);
        if (d.status == DraftStatus.PENDING) {
            d.status = DraftStatus.DISCARDED;
            drafts.save(d);
        }
    }

    public void send(AccountEntity acc, Long draftId, String finalBody, boolean confirmed) {
        if (!confirmed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sending requires your explicit confirmation");
        }
        DraftReply d = owned(acc, draftId);
        if (d.status != DraftStatus.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Draft already closed");
        EmailEntity e = emails.findByIdAndAccountId(d.emailId, acc.id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (e.category == Category.TRASH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not replying to a trashed email");
        }
        String body = finalBody == null || finalBody.isBlank() ? d.body : finalBody;
        if (body == null || body.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty reply");

        String subject = e.subject != null && e.subject.toLowerCase().startsWith("re:") ? e.subject : "Re: " + e.subject;
        try {
            gmail.sendReply(acc, Addr.email(e.sender), subject, body, e.threadId, e.messageIdHeader);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gmail send failed: " + ex.getMessage());
        }
        d.body = body;
        d.status = DraftStatus.SENT;
        d.sentAt = Instant.now();
        drafts.save(d);
        audit.log(acc.id, "REPLY_SENT", (acc.demo() ? "[demo - not really sent] " : "")
                + "To " + Addr.email(e.sender) + " | " + subject);
    }

    private DraftReply owned(AccountEntity acc, Long id) {
        return drafts.findByIdAndAccountId(id, acc.id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
