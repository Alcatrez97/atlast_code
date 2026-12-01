package com.vi.atlas.workflow.journeyviewer.runtime;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Encodes and decodes opaque Base64URL references for root instances and source record keys.
 */
@Component
public class ReferenceCodec {

    private final ObjectMapper objectMapper;

    @Autowired
    public ReferenceCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String encode(Map<String, Object> keyMap) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(keyMap);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(json);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encode reference.", ex);
        }
    }

    public Map<String, Object> decode(String ref) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(ref);
            return objectMapper.readValue(new String(decoded, StandardCharsets.UTF_8),
                    new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid or corrupted reference token.", ex);
        }
    }
}
