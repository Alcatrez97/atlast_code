package com.vi.atlas.workflow.config;

import org.apache.kafka.clients.producer.ProducerInterceptor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.Headers;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Kafka {@link ProducerInterceptor} that propagates the active {@code x-correlation-id}
 * from {@link CorrelationContext} into every outgoing Kafka message header without
 * ever throwing exceptions (e.g. if headers are null or read-only).
 */
public class CorrelationProducerInterceptor implements ProducerInterceptor<String, Object> {

    @Override
    public ProducerRecord<String, Object> onSend(ProducerRecord<String, Object> record) {
        if (record == null) {
            return null;
        }
        try {
            String corrId = CorrelationContext.get();
            Headers headers = record.headers();
            if (corrId != null && !corrId.isBlank() && headers != null) {
                boolean alreadyPresent = false;
                for (Header header : headers) {
                    if (header != null && CorrelationContext.HEADER_NAME.equalsIgnoreCase(header.key())) {
                        alreadyPresent = true;
                        break;
                    }
                }
                if (!alreadyPresent) {
                    headers.add(
                            CorrelationContext.HEADER_NAME,
                            corrId.getBytes(StandardCharsets.UTF_8)
                    );
                }
            }
        } catch (Exception ignored) {
            // Do not fail Kafka sends if headers are read-only or unavailable
        }
        return record;
    }

    @Override
    public void onAcknowledgement(RecordMetadata metadata, Exception exception) {
        // No-op
    }

    @Override
    public void close() {
        // No-op
    }

    @Override
    public void configure(Map<String, ?> configs) {
        // No-op
    }
}
