package com.aimail.web;

import com.aimail.model.AccountEntity;
import com.aimail.model.AuditLog;
import com.aimail.model.Category;
import com.aimail.model.DraftStatus;
import com.aimail.model.EmailEntity;
import com.aimail.repo.DraftRepo;
import com.aimail.repo.EmailRepo;
import com.aimail.service.AuditService;
import com.aimail.subs.SubscriptionService;
import com.aimail.web.Dtos.EmailDto;
import jakarta.servlet.http.HttpSession;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class StatsController {
    private static final int DAYS = 14;

    private final CurrentAccount current;
    private final EmailRepo emails;
    private final DraftRepo drafts;
    private final AuditService audit;
    private final SubscriptionService subscriptions;

    public StatsController(CurrentAccount current, EmailRepo emails, DraftRepo drafts, AuditService audit,
                           SubscriptionService subscriptions) {
        this.current = current;
        this.emails = emails;
        this.drafts = drafts;
        this.audit = audit;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats(HttpSession s) {
        AccountEntity acc = current.require(s);
        Long id = acc.id;
        Map<String, Object> out = new LinkedHashMap<>();

        out.put("total", emails.countByAccountId(id));
        Map<String, Long> byCat = new LinkedHashMap<>();
        for (Category c : Category.values()) byCat.put(c.name(), emails.countByAccountIdAndCategory(id, c));
        out.put("byCategory", byCat);

        out.put("pendingDrafts", drafts.countByAccountIdAndStatus(id, DraftStatus.PENDING));
        out.put("sentReplies", drafts.countByAccountIdAndStatus(id, DraftStatus.SENT));
        out.put("discardedDrafts", drafts.countByAccountIdAndStatus(id, DraftStatus.DISCARDED));
        out.put("trashHeld", emails.countByAccountIdAndTrashedTrue(id));

        List<EmailEntity> autopay = emails.findByAccountIdAndAutopayTrueAndTrashedFalseOrderByReceivedAtDesc(id);
        out.put("autopayCount", autopay.size());

        // money guard
        List<Map<String, Object>> monthly = new ArrayList<>();
        subscriptions.monthlyTotals(id).forEach((cur, amt) -> monthly.add(Map.of("currency", cur, "amount", amt)));
        out.put("monthlySpend", monthly);
        out.put("renewalsSoon", subscriptions.renewalsSoon(id, 14));

        // volume per day
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate from = today.minusDays(DAYS - 1);
        List<EmailEntity> recent = emails.findByAccountIdAndReceivedAtAfter(id, from.atStartOfDay(zone).toInstant());
        Map<LocalDate, long[]> perDay = new TreeMap<>();
        for (int i = 0; i < DAYS; i++) perDay.put(from.plusDays(i), new long[2]);
        for (EmailEntity e : recent) {
            long[] a = perDay.get(e.receivedAt.atZone(zone).toLocalDate());
            if (a == null) continue;
            a[0]++;
            if (e.category == Category.IMPORTANT) a[1]++;
        }
        out.put("days", perDay.keySet().stream().map(LocalDate::toString).toList());
        out.put("dailyTotal", perDay.values().stream().map(a -> a[0]).toList());
        out.put("dailyImportant", perDay.values().stream().map(a -> a[1]).toList());

        // top senders (non-trash)
        List<EmailEntity> live = emails.findByAccountIdAndTrashedFalse(id);
        Map<String, Long> senders = live.stream()
                .collect(Collectors.groupingBy(e -> e.senderEmail, Collectors.counting()));
        out.put("topSenders", senders.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(5)
                .map(e -> Map.of("sender", e.getKey(), "count", e.getValue())).toList());

        out.put("flaggedCount", live.stream().filter(e -> e.flags != null && !e.flags.isBlank()).count());
        out.put("lastSyncAt", acc.lastSyncAt == null ? null : acc.lastSyncAt.toString());
        out.put("demo", acc.demo());
        return out;
    }

    /** Today's digest: what needs attention, built from stored summaries (no extra AI cost). */
    @GetMapping("/digest")
    public Map<String, Object> digest(HttpSession s) {
        AccountEntity acc = current.require(s);
        List<EmailDto> top = emails.searchByCategory(acc.id, Category.IMPORTANT, "%", PageRequest.of(0, 30))
                .getContent().stream()
                .sorted(Comparator.comparingInt((EmailEntity e) -> e.priority).reversed())
                .limit(5).map(EmailDto::of).toList();
        return Map.of("needsAttention", top, "renewalsSoon", subscriptions.renewalsSoon(acc.id, 7));
    }

    @GetMapping("/audit")
    public List<Map<String, Object>> audit(HttpSession s) {
        AccountEntity acc = current.require(s);
        List<Map<String, Object>> out = new ArrayList<>();
        for (AuditLog a : audit.recent(acc.id)) {
            out.add(Map.of("action", a.action, "detail", String.valueOf(a.detail), "at", a.createdAt.toString()));
        }
        return out;
    }
}
