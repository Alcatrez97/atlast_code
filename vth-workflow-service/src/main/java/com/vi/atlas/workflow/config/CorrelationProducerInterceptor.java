package com.vi.atlas.workflow.config;

import org.apache.kafka.clients.producer.ProducerInterceptor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.Header;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Kafka {@link ProducerInterceptor} that propagates the active {@code x-correlation-id}
 * from {@link CorrelationContext} into every outgoing Kafka message header.
 */
public class CorrelationProducerInterceptor implements ProducerInterceptor<String, Object> {

    @Override
    public ProducerRecord<String, Object> onSend(ProducerRecord<String, Object> record) {
        if (record == null) {
            return null;
        }
        String corrId = CorrelationContext.get();
        if (corrId != null && !corrId.isBlank()) {
            boolean alreadyPresent = false;
            for (Header header : record.headers()) {
                if (CorrelationContext.HEADER_NAME.equalsIgnoreCase(header.key())) {
                    alreadyPresent = true;
                    break;
                }
            }
            if (!alreadyPresent) {
                record.headers().add(
                        CorrelationContext.HEADER_NAME,
                        corrId.getBytes(StandardCharsets.UTF_8)
                );
            }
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
