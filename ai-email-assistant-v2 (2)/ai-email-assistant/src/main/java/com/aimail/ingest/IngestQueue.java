package com.aimail.ingest;

/**
 * Where new-mail work goes. With Kafka enabled it is a durable, parallel pipeline with retries and a
 * dead-letter topic; otherwise the same work runs inline so the app still works without a broker.
 */
public interface IngestQueue {
    void publish(IngestEvent event);
}
