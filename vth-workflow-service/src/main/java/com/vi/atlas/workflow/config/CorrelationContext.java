package com.vi.atlas.workflow.config;

import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.Headers;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;

/**
 * Holds the active {@code x-correlation-id} for the current thread and synchronizes it
 * with SLF4J {@link MDC} so all application logs and outgoing Kafka messages carry it.
 * All operations are defensive and fail-safe so tracing never interrupts business flow.
 */
public final class CorrelationContext {

    public static final String HEADER_NAME = "x-correlation-id";

    private static final ThreadLocal<String> HOLDER = new ThreadLocal<>();

    private CorrelationContext() {}

    public static void set(String correlationId) {
        try {
            if (correlationId == null || correlationId.isBlank()) {
                clear();
                return;
            }
            String trimmed = correlationId.trim();
            HOLDER.set(trimmed);
            MDC.put(HEADER_NAME, trimmed);
        } catch (Exception ignored) {
            // Never let tracing failure break message processing
        }
    }

    public static String get() {
        try {
            String val = HOLDER.get();
            return (val != null && !val.isBlank()) ? val : MDC.get(HEADER_NAME);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void clear() {
        try {
            HOLDER.remove();
            MDC.remove(HEADER_NAME);
        } catch (Exception ignored) {
            // Never let cleanup throw
        }
    }

    /**
     * Extracts {@code x-correlation-id} case-insensitively from Kafka record headers.
     */
    public static String extractFromHeaders(Headers headers) {
        if (headers == null) {
            return null;
        }
        try {
            for (Header header : headers) {
                if (header != null && HEADER_NAME.equalsIgnoreCase(header.key()) && header.value() != null) {
                    String val = new String(header.value(), StandardCharsets.UTF_8).trim();
                    if (!val.isEmpty()) {
                        return val;
                    }
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    /**
     * Binds {@code x-correlation-id} from the given Kafka headers into {@link CorrelationContext} and {@link MDC}.
     */
    public static String bindFromHeaders(Headers headers) {
        String corrId = extractFromHeaders(headers);
        set(corrId);
        return corrId;
    }
}
