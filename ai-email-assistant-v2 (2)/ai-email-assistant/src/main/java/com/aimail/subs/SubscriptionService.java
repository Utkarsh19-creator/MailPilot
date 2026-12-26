package com.aimail.subs;

import com.aimail.classify.Addr;
import com.aimail.model.AccountEntity;
import com.aimail.model.EmailEntity;
import com.aimail.model.Subscription;
import com.aimail.model.Subscription.Status;
import com.aimail.repo.SubscriptionRepo;
import com.aimail.subs.SubscriptionParser.Money;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Turns autopay / renewal emails into a live list of subscriptions with next-charge dates. */
@Service
public class SubscriptionService {

    public record View(Long id, String merchant, BigDecimal amount, String currency, String period,
                       String nextCharge, Integer daysLeft, String status, Long sourceEmailId,
                       BigDecimal monthlyEquivalent) {
    }

    private final SubscriptionRepo repo;

    public SubscriptionService(SubscriptionRepo repo) {
        this.repo = repo;
    }

    /** Called for every stored autopay email. Updates the merchant's row, or creates it. */
    public void recordFrom(AccountEntity acc, EmailEntity e) {
        Money money = SubscriptionParser.parseAmount(e.autopayAmount);
        LocalDate next = SubscriptionParser.parseDate(e.autopayDate, LocalDate.now());
        if (money == null && next == null) return; // nothing concrete to track

        String key = SubscriptionParser.merchantKey(e.senderEmail);
        Subscription s = repo.findByAccountIdAndMerchantKey(acc.id, key).orElseGet(Subscription::new);
        if (s.id == null) {
            s.accountId = acc.id;
            s.merchantKey = key;
            s.merchant = displayName(e, key);
            s.status = Status.ACTIVE;
        }
        s.lastSeen = Instant.now();
        s.sourceEmailId = e.id;
        if (s.status == Status.ACTIVE) {
            if (money != null) {
                s.amount = money.value();
                s.currency = money.currency();
            }
            if (next != null) s.nextCharge = next;
            s.period = SubscriptionParser.detectPeriod(e.subject + " " + e.body);
        }
        repo.save(s);
    }

    public List<View> list(Long accountId) {
        LocalDate today = LocalDate.now();
        return repo.findByAccountId(accountId).stream()
                .sorted(Comparator.comparing((Subscription s) -> s.status != Status.ACTIVE)
                        .thenComparing(s -> s.nextCharge == null ? LocalDate.MAX : s.nextCharge))
                .map(s -> view(s, today)).toList();
    }

    /** Active subscriptions renewing within the next N days. */
    public List<View> renewalsSoon(Long accountId, int days) {
        LocalDate today = LocalDate.now();
        return list(accountId).stream()
                .filter(v -> v.status().equals("ACTIVE") && v.daysLeft() != null && v.daysLeft() >= 0 && v.daysLeft() <= days)
                .toList();
    }

    /** Monthly-equivalent spend per currency, active subscriptions only. */
    public Map<String, BigDecimal> monthlyTotals(Long accountId) {
        Map<String, BigDecimal> out = new TreeMap<>();
        for (Subscription s : repo.findByAccountId(accountId)) {
            if (s.status != Status.ACTIVE || s.amount == null) continue;
            out.merge(s.currency == null ? "INR" : s.currency,
                    SubscriptionParser.monthlyEquivalent(s.amount, s.period), BigDecimal::add);
        }
        return out;
    }

    public Subscription setStatus(Long accountId, Long id, String status) {
        Subscription s = find(accountId, id);
        try {
            s.status = Status.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown status: " + status);
        }
        return repo.save(s);
    }

    public Subscription find(Long accountId, Long id) {
        return repo.findByIdAndAccountId(id, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public String reminderIcs(Subscription s) {
        if (s.nextCharge == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "No charge date known for this subscription");
        }
        String amount = s.amount == null ? "" : (" " + s.currency + " " + s.amount.toPlainString());
        return Ics.reminder("mailpilot-sub-" + s.id + "@mailpilot.local",
                "Cancel or keep? " + s.merchant + " charges" + amount,
                s.nextCharge,
                "MailPilot: " + s.merchant + " is due to charge you on " + s.nextCharge
                        + ". Cancel before this date if you do not want it.",
                Instant.now());
    }

    private View view(Subscription s, LocalDate today) {
        Integer left = s.nextCharge == null ? null : (int) ChronoUnit.DAYS.between(today, s.nextCharge);
        return new View(s.id, s.merchant, s.amount, s.currency, s.period.name(),
                s.nextCharge == null ? null : s.nextCharge.toString(), left, s.status.name(), s.sourceEmailId,
                s.amount == null ? null : SubscriptionParser.monthlyEquivalent(s.amount, s.period));
    }

    private static String displayName(EmailEntity e, String key) {
        String n = Addr.name(e.sender);
        if (!n.isBlank()) return n;
        String base = key.contains(".") ? key.substring(0, key.indexOf('.')) : key;
        return base.isEmpty() ? key : Character.toUpperCase(base.charAt(0)) + base.substring(1);
    }
}
