package com.aimail.web;

import com.aimail.gmail.GmailService;
import com.aimail.draft.DraftService;
import com.aimail.model.AccountEntity;
import com.aimail.model.Category;
import com.aimail.model.EmailEntity;
import com.aimail.model.SenderRule;
import com.aimail.repo.EmailRepo;
import com.aimail.repo.SenderRuleRepo;
import com.aimail.service.AuditService;
import com.aimail.sync.EmailSyncService;
import com.aimail.web.Dtos.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api")
public class EmailController {
    private final CurrentAccount current;
    private final EmailRepo emails;
    private final SenderRuleRepo rules;
    private final GmailService gmail;
    private final DraftService drafts;
    private final EmailSyncService sync;
    private final AuditService audit;

    public EmailController(CurrentAccount current, EmailRepo emails, SenderRuleRepo rules, GmailService gmail,
                           DraftService drafts, EmailSyncService sync, AuditService audit) {
        this.current = current;
        this.emails = emails;
        this.rules = rules;
        this.gmail = gmail;
        this.drafts = drafts;
        this.sync = sync;
        this.audit = audit;
    }

    @GetMapping("/emails")
    public List<EmailDto> list(HttpSession s,
                               @RequestParam(required = false) String category,
                               @RequestParam(required = false) String q,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "50") int size) {
        AccountEntity acc = current.require(s);
        String pat = "%" + (q == null ? "" : q.trim().toLowerCase(Locale.ROOT)) + "%";
        PageRequest paging = PageRequest.of(Math.max(0, page), Math.min(100, size));
        if (category == null || category.isBlank()) {
            return emails.searchAll(acc.id, pat, paging).map(EmailDto::of).getContent();
        }
        return emails.searchByCategory(acc.id, parse(category), pat, paging).map(EmailDto::of).getContent();
    }

    @GetMapping("/emails/{id}")
    public EmailDetail get(HttpSession s, @PathVariable Long id) {
        AccountEntity acc = current.require(s);
        EmailEntity e = find(acc, id);
        DraftDto d = drafts.pendingFor(e.id).map(x -> DraftDto.of(x, e)).orElse(null);
        return new EmailDetail(EmailDto.of(e), e.body, d);
    }

    @GetMapping("/autopay")
    public List<EmailDto> autopay(HttpSession s) {
        AccountEntity acc = current.require(s);
        return emails.findByAccountIdAndAutopayTrueAndTrashedFalseOrderByReceivedAtDesc(acc.id)
                .stream().map(EmailDto::of).toList();
    }

    /** User re-judges a mail. The choice is remembered for that sender. Moving to TRASH is reversible. */
    @PostMapping("/emails/{id}/category")
    public EmailDto recategorize(HttpSession s, @PathVariable Long id, @RequestBody CategoryRequest req) throws IOException {
        AccountEntity acc = current.require(s);
        EmailEntity e = find(acc, id);
        Category target = parse(req.category());

        if (e.autopay && target == Category.TRASH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Autopay mails can't be trashed from here - cancel the subscription first, then change the category.");
        }
        if (target == Category.TRASH && !e.trashed) {
            gmail.trash(acc, e.gmailId);
            e.trashed = true;
        } else if (target != Category.TRASH && e.trashed) {
            gmail.untrash(acc, e.gmailId);
            e.trashed = false;
        }
        e.autoTrashed = false;
        e.category = target;
        e.userOverride = true;
        e.categoryReason = "Set by you";
        emails.save(e);

        SenderRule r = rules.findByAccountIdAndSenderEmail(acc.id, e.senderEmail).orElseGet(SenderRule::new);
        r.accountId = acc.id;
        r.senderEmail = e.senderEmail;
        r.category = target;
        rules.save(r);

        audit.log(acc.id, "RECATEGORIZED", e.subject + " -> " + target);
        return EmailDto.of(e);
    }

    @PostMapping("/sync")
    public EmailSyncService.SyncResult syncNow(HttpSession s) throws IOException {
        return sync.sync(current.require(s));
    }

    private EmailEntity find(AccountEntity acc, Long id) {
        return emails.findByIdAndAccountId(id, acc.id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static Category parse(String c) {
        try {
            return Category.valueOf(c.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category: " + c);
        }
    }
}
