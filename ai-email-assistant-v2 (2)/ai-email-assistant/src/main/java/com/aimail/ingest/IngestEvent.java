package com.aimail.ingest;

/** "Please fetch, classify and store this Gmail message." One Kafka record per new message. */
public record IngestEvent(long accountId, String gmailId) {
}
