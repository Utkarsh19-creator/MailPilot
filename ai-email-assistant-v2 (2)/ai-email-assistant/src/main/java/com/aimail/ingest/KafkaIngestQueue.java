package com.aimail.ingest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Publishes ingest events. Keyed by account id so one mailbox keeps its order within a partition. */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class KafkaIngestQueue implements IngestQueue {
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper om;
    private final String topic;

    public KafkaIngestQueue(KafkaTemplate<String, String> kafka, ObjectMapper om,
                            @Value("${app.kafka.topic:mail.ingest}") String topic) {
        this.kafka = kafka;
        this.om = om;
        this.topic = topic;
    }

    @Override
    public void publish(IngestEvent event) {
        try {
            kafka.send(topic, Long.toString(event.accountId()), om.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
