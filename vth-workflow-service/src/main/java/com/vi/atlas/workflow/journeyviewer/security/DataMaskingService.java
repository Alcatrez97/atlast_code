package com.vi.atlas.workflow.journeyviewer.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Applies field-level masking and JSON payload redaction for sensitive attributes.
 */
@Service
public class DataMaskingService {

    private static final Set<String> SENSITIVE_JSON_KEYS = Set.of(
            "password", "passcode", "pin", "otp", "secret", "token",
            "accesstoken", "refreshtoken", "apikey", "authorization",
            "aadhaar", "aadhar", "pan", "ssn", "cvv", "cardnumber"
    );

    private final ObjectMapper objectMapper;

    @Autowired
    public DataMaskingService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Object maskFieldValue(SourceConfig.ColumnConfig colConfig, Object rawValue) {
        if (rawValue == null || colConfig == null || !colConfig.isSensitive()) {
            return rawValue;
        }
        String str = String.valueOf(rawValue);
        if ("FULL".equalsIgnoreCase(colConfig.getMasking())) {
            return "****";
        }
        if ("JSON".equalsIgnoreCase(colConfig.getRenderType()) || "REDACT_CONFIGURED_FIELDS".equalsIgnoreCase(colConfig.getMasking())) {
            return redactJsonPayload(str).text();
        }
        return maskScalar(str);
    }

    public PayloadFormatResult formatAndMaskPayload(SourceConfig.ColumnConfig colConfig, Object rawValue) {
        if (rawValue == null) {
            return new PayloadFormatResult(null, true, false);
        }
        String str = String.valueOf(rawValue);
        if (colConfig != null && colConfig.isSensitive() && "FULL".equalsIgnoreCase(colConfig.getMasking())) {
            return new PayloadFormatResult("****", false, true);
        }
        return redactJsonPayload(str);
    }

    private PayloadFormatResult redactJsonPayload(String raw) {
        String trimmed = raw.trim();
        if (!(trimmed.startsWith("{") || trimmed.startsWith("["))) {
            return new PayloadFormatResult(raw, false, false);
        }
        try {
            JsonNode tree = objectMapper.readTree(trimmed);
            redactNode(tree);
            String pretty = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(tree);
            return new PayloadFormatResult(pretty, true, true);
        } catch (Exception ex) {
            return new PayloadFormatResult(raw, false, false);
        }
    }

    private void redactNode(JsonNode node) {
        if (node instanceof ObjectNode obj) {
            Iterator<Map.Entry<String, JsonNode>> fields = obj.fields();
            List<String> keysToRedact = new ArrayList<>();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String normalizedKey = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[_\\-]", "");
                if (SENSITIVE_JSON_KEYS.contains(normalizedKey)) {
                    keysToRedact.add(entry.getKey());
                } else {
                    redactNode(entry.getValue());
                }
            }
            for (String k : keysToRedact) {
                obj.put(k, "***REDACTED***");
            }
        } else if (node instanceof ArrayNode arr) {
            for (JsonNode child : arr) {
                redactNode(child);
            }
        }
    }

    private String maskScalar(String val) {
        if (val.length() <= 4) {
            return "****";
        }
        return val.substring(0, 2) + "*".repeat(Math.min(8, val.length() - 4)) + val.substring(val.length() - 2);
    }

    public record PayloadFormatResult(String text, boolean validJson, boolean masked) {}
}
