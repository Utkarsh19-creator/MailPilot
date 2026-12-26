package com.aimail.sync;

import com.aimail.gmail.GmailService;
import com.aimail.model.AccountEntity;
import com.aimail.repo.AccountRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background jobs. Only fetches, classifies, drafts and moves spam to Trash - never deletes or sends. */
@Component
public class SyncScheduler {
    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);
    private final AccountRepo accounts;
    private final EmailSyncService sync;
    private final GmailService gmail;

    public SyncScheduler(AccountRepo accounts, EmailSyncService sync, GmailService gmail) {
        this.accounts = accounts;
        this.sync = sync;
        this.gmail = gmail;
    }

    /** Safety-net polling. With Gmail push configured this just catches anything a push missed. */
    @Scheduled(initialDelay = 60_000, fixedDelayString = "${app.sync.interval-ms:300000}")
    public void poll() {
        for (AccountEntity a : accounts.findAll()) {
            if (a.demo()) continue;
            try {
                sync.sync(a);
            } catch (Exception e) {
                log.warn("sync failed for {}: {}", a.email, e.toString());
            }
        }
    }

    /** Gmail watches expire after ~7 days, so renew every night. */
    @Scheduled(cron = "0 0 3 * * *")
    public void renewWatches() {
        if (!gmail.pushConfigured()) return;
        accounts.findAll().forEach(gmail::tryWatch);
    }
}
