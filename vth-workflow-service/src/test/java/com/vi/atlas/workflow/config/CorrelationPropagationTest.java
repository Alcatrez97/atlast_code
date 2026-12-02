package com.vi.atlas.workflow.config;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class CorrelationPropagationTest {

    @AfterEach
    public void tearDown() {
        CorrelationContext.clear();
    }

    @Test
    public void testExtractBindAndPropagateCaseInsensitiveCorrelationId() {
        RecordHeaders incomingHeaders = new RecordHeaders();
        incomingHeaders.add("X-Correlation-Id", "corr-caf-998877".getBytes(StandardCharsets.UTF_8));

        String bound = CorrelationContext.bindFromHeaders(incomingHeaders);

        assertEquals("corr-caf-998877", bound);
        assertEquals("corr-caf-998877", CorrelationContext.get());
        assertEquals("corr-caf-998877", MDC.get(CorrelationContext.HEADER_NAME));

        try (CorrelationProducerInterceptor interceptor = new CorrelationProducerInterceptor()) {
            ProducerRecord<String, Object> outgoing = new ProducerRecord<>("workflow-bucket-tasks", "A2", "payload");
            ProducerRecord<String, Object> intercepted = interceptor.onSend(outgoing);

            Header header = intercepted.headers().lastHeader(CorrelationContext.HEADER_NAME);
            assertNotNull(header);
            assertEquals("corr-caf-998877", new String(header.value(), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void testExplicitOutgoingCorrelationHeaderIsPreserved() {
        CorrelationContext.set("corr-from-incoming");
        try (CorrelationProducerInterceptor interceptor = new CorrelationProducerInterceptor()) {
            ProducerRecord<String, Object> outgoing = new ProducerRecord<>("workflow-events", "1001", "payload");
            outgoing.headers().add(CorrelationContext.HEADER_NAME, "explicit-corr-id".getBytes(StandardCharsets.UTF_8));

            ProducerRecord<String, Object> intercepted = interceptor.onSend(outgoing);
            Header header = intercepted.headers().lastHeader(CorrelationContext.HEADER_NAME);
            assertNotNull(header);
            assertEquals("explicit-corr-id", new String(header.value(), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void testClearRemovesContextAndMdc() {
        CorrelationContext.set("corr-temp-123");
        assertEquals("corr-temp-123", MDC.get(CorrelationContext.HEADER_NAME));

        CorrelationContext.clear();
        assertNull(CorrelationContext.get());
        assertNull(MDC.get(CorrelationContext.HEADER_NAME));
    }

    @Test
    public void testNullAndReadOnlyHeadersNeverThrowExceptions() {
        assertNull(CorrelationContext.bindFromHeaders(null));
        assertNull(CorrelationContext.extractFromHeaders(null));

        CorrelationContext.set("corr-safe-check");
        RecordHeaders readOnlyHeaders = new RecordHeaders();
        readOnlyHeaders.setReadOnly();

        try (CorrelationProducerInterceptor interceptor = new CorrelationProducerInterceptor()) {
            assertNull(interceptor.onSend(null));
            ProducerRecord<String, Object> roRecord =
                    new ProducerRecord<>("workflow-events", 0, "k", "v", readOnlyHeaders);
            assertSame(roRecord, assertDoesNotThrow(() -> interceptor.onSend(roRecord)));
        }
    }
}
