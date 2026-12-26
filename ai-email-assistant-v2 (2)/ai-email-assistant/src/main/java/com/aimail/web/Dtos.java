package com.aimail.web;

import com.aimail.model.DraftReply;
import com.aimail.model.EmailEntity;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

public final class Dtos {
    private Dtos() {
    }

    public record EmailDto(Long id, String sender, String senderEmail, String subject, String summary,
                           String category, String reason, int priority, boolean autopay, boolean autopayUpcoming,
                           String autopayAmount, String autopayDate, String unsubscribeUrl, List<String> flags,
                           boolean trashed, boolean autoTrashed, Instant receivedAt) {
        public static EmailDto of(EmailEntity e) {
            List<String> flags = e.flags == null || e.flags.isBlank() ? List.of() : Arrays.asList(e.flags.split("\\|"));
            return new EmailDto(e.id, e.sender, e.senderEmail, e.subject, e.summary,
                    e.category.name(), e.categoryReason, e.priority, e.autopay, e.autopayUpcoming,
                    e.autopayAmount, e.autopayDate, e.unsubscribeUrl, flags,
                    e.trashed, e.autoTrashed, e.receivedAt);
        }
    }

    public record DraftDto(Long id, Long emailId, String body, String tone, String status,
                           String subject, String sender) {
        public static DraftDto of(DraftReply d, EmailEntity e) {
            return new DraftDto(d.id, d.emailId, d.body, d.tone, d.status.name(),
                    e == null ? null : e.subject, e == null ? null : e.sender);
        }
    }

    public record EmailDetail(EmailDto email, String body, DraftDto draft) {
    }

    public record CategoryRequest(String category) {
    }

    public record RegenerateRequest(String tone, String notes) {
    }

    public record EditRequest(String body) {
    }

    public record SendRequest(String body, boolean confirmed) {
    }

    public record StatusRequest(String status) {
    }

    public record AskRequest(String question) {
    }
}
