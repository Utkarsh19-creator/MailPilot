package com.aimail.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Three parallel consumers. Failures are retried by the container's error handler (see KafkaConfig)
 * and then land on the "<topic>.DLT" dead-letter topic instead of blocking the pipeline.
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class IngestConsumer {
    private final MailProcessor processor;
    private final ObjectMapper om;

    public IngestConsumer(MailProcessor processor, ObjectMapper om) {
        this.processor = processor;
        this.om = om;
    }

    @KafkaListener(topics = "${app.kafka.topic:mail.ingest}", groupId = "mailpilot", concurrency = "3")
    public void onMessage(String payload) throws Exception {
        IngestEvent ev = om.readValue(payload, IngestEvent.class);
        processor.process(ev.accountId(), ev.gmailId());
    }
}
