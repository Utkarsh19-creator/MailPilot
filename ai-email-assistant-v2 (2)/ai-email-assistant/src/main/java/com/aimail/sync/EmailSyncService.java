package com.aimail.sync;

import com.aimail.draft.DraftService;
import com.aimail.gmail.GmailService;
import com.aimail.infra.KeyValueStore;
import com.aimail.ingest.IngestEvent;
import com.aimail.ingest.IngestQueue;
import com.aimail.model.AccountEntity;
import com.aimail.model.Category;
import com.aimail.model.EmailEntity;
import com.aimail.repo.AccountRepo;
import com.aimail.repo.EmailRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Two-way Gmail sync.
 *  - Gmail -> app: ids of new mail are put on the ingest queue (Kafka, or inline when Kafka is off).
 *  - Spam is moved to Gmail TRASH by the pipeline (reversible). It is never permanently deleted here.
 *  - Reconcile: mail the user trashed / restored / permanently deleted directly in Gmail is mirrored locally.
 * A lock in the key-value store (Redis in docker) stops two instances syncing the same mailbox at once.
 */
@Service
public class EmailSyncService {
    private static final Logger log = LoggerFactory.getLogger(EmailSyncService.class);
    private static final Duration LOCK_TTL = Duration.ofMinutes(5);

    public record SyncResult(int queued, int removedInGmail, boolean skipped) {
    }

    private final GmailService gmail;
    private final IngestQueue queue;
    private final DraftService drafts;
    private final EmailRepo emails;
    private final AccountRepo accounts;
    private final KeyValueStore kv;
    private final int maxFetch;
    private final ExecutorService async = Executors.newVirtualThreadPerTaskExecutor();

    public EmailSyncService(GmailService gmail, IngestQueue queue, DraftService drafts, EmailRepo emails,
                            AccountRepo accounts, KeyValueStore kv,
                            @Value("${app.sync.max-fetch:60}") int maxFetch) {
        this.gmail = gmail;
        this.queue = queue;
        this.drafts = drafts;
        this.emails = emails;
        this.accounts = accounts;
        this.kv = kv;
        this.maxFetch = maxFetch;
    }

    public SyncResult sync(AccountEntity acc) throws IOException {
        String lockKey = "sync:lock:" + acc.id;
        if (!lock(lockKey)) return new SyncResult(0, 0, true);
        try {
            int queued = 0;
            for (String id : gmail.listIds(acc, "newer_than:30d", maxFetch)) {
                if (emails.existsByAccountIdAndGmailId(acc.id, id)) continue;
                queue.publish(new IngestEvent(acc.id, id));
                queued++;
            }
            int removed = reconcileTrash(acc);
            acc.lastSyncAt = Instant.now();
            accounts.save(acc);
            return new SyncResult(queued, removed, false);
        } finally {
            try {
                kv.delete(lockKey);
            } catch (RuntimeException ignored) {
                // lock expires on its own
            }
        }
    }

    /** Fire-and-forget sync, used by the Gmail push webhook. */
    public void syncAsync(AccountEntity acc) {
        async.submit(() -> {
            try {
                sync(acc);
            } catch (Exception e) {
                log.warn("async sync failed for {}: {}", acc.email, e.toString());
            }
        });
    }

    private boolean lock(String key) {
        try {
            return kv.setIfAbsent(key, "1", LOCK_TTL);
        } catch (RuntimeException e) {
            log.warn("sync lock unavailable, continuing without it: {}", e.toString());
            return true;
        }
    }

    /** Mirror changes the user made directly in Gmail. */
    private int reconcileTrash(AccountEntity acc) throws IOException {
        Set<String> inGmailTrash = new HashSet<>(gmail.listIds(acc, "in:trash", 500));
        int removed = 0;

        for (EmailEntity e : emails.findByAccountIdAndTrashedFalse(acc.id)) {
            if (inGmailTrash.contains(e.gmailId)) {           // user trashed it in Gmail
                e.trashed = true;
                e.autoTrashed = false;
                e.category = Category.TRASH;
                e.categoryReason = "You trashed this in Gmail";
                emails.save(e);
            }
        }
        for (EmailEntity e : emails.findByAccountIdAndTrashedTrueOrderByReceivedAtDesc(acc.id)) {
            if (inGmailTrash.contains(e.gmailId)) continue;
            Optional<List<String>> labels = gmail.labelsOrGone(acc, e.gmailId);
            if (labels.isEmpty()) {                            // permanently deleted in Gmail itself
                drafts.discardAllFor(e.id);
                emails.delete(e);
                removed++;
            } else if (!labels.get().contains("TRASH")) {      // user restored it in Gmail
                e.trashed = false;
                e.autoTrashed = false;
                e.category = Category.DOUBTFUL;
                e.categoryReason = "You restored this in Gmail";
                emails.save(e);
            }
        }
        return removed;
    }
}
