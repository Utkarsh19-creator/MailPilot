package com.aimail.demo;

import com.aimail.gmail.RawMail;
import com.aimail.ingest.MailProcessor;
import com.aimail.model.AccountEntity;
import com.aimail.repo.AccountRepo;
import com.aimail.repo.EmailRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Demo mode: a seeded fake mailbox that runs through the real pipeline but never touches Gmail. */
@Service
public class DemoService {
    private static final Logger log = LoggerFactory.getLogger(DemoService.class);
    public static final String EMAIL = "demo@demo.local";

    private final AccountRepo accounts;
    private final EmailRepo emails;
    private final MailProcessor processor;

    public DemoService(AccountRepo accounts, EmailRepo emails, MailProcessor processor) {
        this.accounts = accounts;
        this.emails = emails;
        this.processor = processor;
    }

    public AccountEntity start() {
        AccountEntity acc = accounts.findByEmail(EMAIL).orElseGet(() -> {
            AccountEntity a = new AccountEntity();
            a.email = EMAIL;
            a.encryptedRefreshToken = "demo-account-has-no-token";
            return accounts.save(a);
        });
        if (emails.countByAccountId(acc.id) == 0) seed(acc);
        acc.lastSyncAt = Instant.now();
        return accounts.save(acc);
    }

    /** Feeds one new fake email through the pipeline, exactly like a real incoming message. */
    public String simulate(AccountEntity acc, String type) throws Exception {
        RawMail m = DemoMails.simulate(type);
        processor.processRaw(acc, m);
        return m.subject();
    }

    private void seed(AccountEntity acc) {
        List<RawMail> mails = DemoMails.seed();
        try (ExecutorService ex = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Boolean>> futures = mails.stream()
                    .map(m -> ex.submit(() -> processor.processRaw(acc, m))).toList();
            for (Future<Boolean> f : futures) {
                try {
                    f.get();
                } catch (Exception e) {
                    log.warn("demo seed item failed: {}", e.toString());
                }
            }
        }
    }
}
