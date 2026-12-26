package com.aimail.trash;

import com.aimail.gmail.GmailService;
import com.aimail.model.AccountEntity;
import com.aimail.model.Category;
import com.aimail.model.EmailEntity;
import com.aimail.repo.DraftRepo;
import com.aimail.repo.EmailRepo;
import com.aimail.service.AuditService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;

/**
 * The ONLY class allowed to permanently delete mail. Nothing here runs on a timer: trash stays until
 * the user empties it. Deleting here deletes the same message in Gmail (two-way sync).
 */
@Service
public class TrashService {
    private final GmailService gmail;
    private final EmailRepo emails;
    private final DraftRepo drafts;
    private final AuditService audit;

    public TrashService(GmailService gmail, EmailRepo emails, DraftRepo drafts, AuditService audit) {
        this.gmail = gmail;
        this.emails = emails;
        this.drafts = drafts;
        this.audit = audit;
    }

    public List<EmailEntity> list(Long accountId) {
        return emails.findByAccountIdAndTrashedTrueOrderByReceivedAtDesc(accountId);
    }

    /** Moves a message back out of Gmail Trash. It lands in DOUBTFUL so the user re-judges it. */
    public void restore(AccountEntity acc, Long emailId) {
        EmailEntity e = find(acc, emailId);
        try {
            gmail.untrash(acc, e.gmailId);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gmail restore failed: " + ex.getMessage());
        }
        e.trashed = false;
        e.autoTrashed = false;
        e.category = Category.DOUBTFUL;
        e.categoryReason = "Restored from trash by you";
        emails.save(e);
        audit.log(acc.id, "RESTORED", e.subject);
    }

    @Transactional
    public void deletePermanently(AccountEntity acc, Long emailId, boolean confirmed) {
        requireConfirmed(confirmed);
        EmailEntity e = find(acc, emailId);
        if (!e.trashed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only emails in Trash can be deleted permanently");
        }
        purge(acc, e);
    }

    @Transactional
    public int emptyTrash(AccountEntity acc, boolean confirmed) {
        requireConfirmed(confirmed);
        List<EmailEntity> all = list(acc.id);
        for (EmailEntity e : all) purge(acc, e);
        audit.log(acc.id, "TRASH_EMPTIED", all.size() + " emails deleted permanently by user");
        return all.size();
    }

    private void purge(AccountEntity acc, EmailEntity e) {
        try {
            gmail.permanentDelete(acc, new UserDeleteApproval(acc.id, e.gmailId));
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gmail delete failed: " + ex.getMessage());
        }
        drafts.deleteByEmailId(e.id);
        emails.delete(e);
        audit.log(acc.id, "DELETED_PERMANENTLY", e.subject + " (" + e.sender + ")");
    }

    private EmailEntity find(AccountEntity acc, Long id) {
        return emails.findByIdAndAccountId(id, acc.id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static void requireConfirmed(boolean confirmed) {
        if (!confirmed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Permanent delete requires your explicit confirmation");
        }
    }
}
