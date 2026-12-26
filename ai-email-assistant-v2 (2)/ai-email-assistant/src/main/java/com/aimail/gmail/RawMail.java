package com.aimail.gmail;

import java.time.Instant;
import java.util.List;

/** A parsed Gmail message, before classification. */
public record RawMail(
        String gmailId,
        String threadId,
        String from,
        String subject,
        String snippet,
        String body,
        Instant receivedAt,
        String listUnsubscribe,
        String messageIdHeader,
        List<String> labels,
        List<String> links) {
}
