package com.aimail.web;

import com.aimail.draft.DraftService;
import com.aimail.model.AccountEntity;
import com.aimail.model.DraftReply;
import com.aimail.model.EmailEntity;
import com.aimail.model.Subscription;
import com.aimail.repo.EmailRepo;
import com.aimail.subs.SubscriptionService;
import com.aimail.web.Dtos.DraftDto;
import com.aimail.web.Dtos.StatusRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The money-guard API: every subscription found in your mail, its next charge, and how to stop it. */
@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {
    private final CurrentAccount current;
    private final SubscriptionService subs;
    private final DraftService drafts;
    private final EmailRepo emails;

    public SubscriptionController(CurrentAccount current, SubscriptionService subs, DraftService drafts, EmailRepo emails) {
        this.current = current;
        this.subs = subs;
        this.drafts = drafts;
        this.emails = emails;
    }

    @GetMapping
    public Map<String, Object> list(HttpSession s) {
        AccountEntity acc = current.require(s);
        List<Map<String, Object>> monthly = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> e : subs.monthlyTotals(acc.id).entrySet()) {
            monthly.add(Map.of("currency", e.getKey(), "amount", e.getValue()));
        }
        return Map.of("items", subs.list(acc.id), "monthly", monthly);
    }

    @PostMapping("/{id}/status")
    public ResponseEntity<Void> status(HttpSession s, @PathVariable Long id, @RequestBody StatusRequest req) {
        subs.setStatus(current.require(s).id, id, req.status());
        return ResponseEntity.noContent().build();
    }

    /** Calendar reminder (.ics) with alerts 3 days and 1 day before the charge. Works with any calendar app. */
    @GetMapping("/{id}/reminder.ics")
    public ResponseEntity<byte[]> reminder(HttpSession s, @PathVariable Long id) {
        Subscription sub = subs.find(current.require(s).id, id);
        byte[] body = subs.reminderIcs(sub).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/calendar; charset=utf-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"subscription-reminder-" + id + ".ics\"")
                .body(body);
    }

    /** AI drafts a cancellation request to the sender of the email that revealed this subscription. */
    @PostMapping("/{id}/cancel-draft")
    public DraftDto cancelDraft(HttpSession s, @PathVariable Long id) {
        AccountEntity acc = current.require(s);
        Subscription sub = subs.find(acc.id, id);
        EmailEntity e = sub.sourceEmailId == null ? null
                : emails.findByIdAndAccountId(sub.sourceEmailId, acc.id).orElse(null);
        if (e == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "The original email is no longer available");
        }
        DraftReply d = drafts.generate(acc, e, "formal",
                "Politely cancel this subscription / autopay with immediate effect and ask for written confirmation that no further charges will be made.")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "This sender does not accept replies - open your account settings on their website to cancel."));
        return DraftDto.of(d, e);
    }
}
