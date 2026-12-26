package com.aimail.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class InlineIngestQueue implements IngestQueue {
    private static final Logger log = LoggerFactory.getLogger(InlineIngestQueue.class);
    private final MailProcessor processor;

    public InlineIngestQueue(MailProcessor processor) {
        this.processor = processor;
    }

    @Override
    public void publish(IngestEvent event) {
        try {
            processor.process(event.accountId(), event.gmailId());
        } catch (Exception e) {
            log.warn("inline ingest failed for {}: {}", event.gmailId(), e.toString());
        }
    }
}
