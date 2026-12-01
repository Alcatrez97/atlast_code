package com.vi.atlas.workflow.journeyviewer.config.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vi.atlas.workflow.journeyviewer.config.entity.JourneyConfigEntity;
import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.repository.JourneyConfigRepository;
import com.vi.atlas.workflow.journeyviewer.query.JourneyConfigValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional
public class JourneyConfigService {

    private final JourneyConfigRepository repository;
    private final JourneyConfigValidator validator;
    private final ObjectMapper objectMapper;

    @Autowired
    public JourneyConfigService(JourneyConfigRepository repository,
                                JourneyConfigValidator validator,
                                ObjectMapper objectMapper) {
        this.repository = repository;
        this.validator = validator;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAll() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (JourneyConfigEntity entity : repository.findAllByOrderByUpdatedAtDesc()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", entity.getId());
            item.put("journeyCode", entity.getJourneyCode());
            item.put("journeyName", entity.getJourneyName());
            item.put("configVersion", entity.getConfigVersion());
            item.put("isActive", entity.getIsActive());
            item.put("updatedBy", entity.getUpdatedBy());
            item.put("updatedAt", entity.getUpdatedAt());
            result.add(item);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getConfigResponse(String journeyCode) {
        JourneyConfigEntity entity = repository.findByJourneyCode(journeyCode)
                .orElseThrow(() -> new IllegalArgumentException("Journey configuration not found: " + journeyCode));
        JourneyConfiguration config = deserialize(entity.getConfigJson());
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", entity.getId());
        resp.put("journeyCode", entity.getJourneyCode());
        resp.put("journeyName", entity.getJourneyName());
        resp.put("configVersion", entity.getConfigVersion());
        resp.put("isActive", entity.getIsActive());
        resp.put("updatedBy", entity.getUpdatedBy());
        resp.put("updatedAt", entity.getUpdatedAt());
        resp.put("config", config);
        return resp;
    }

    @Transactional(readOnly = true)
    public JourneyConfiguration loadActive(String journeyCode) {
        JourneyConfigEntity entity = repository.findByJourneyCodeAndIsActiveTrue(journeyCode)
                .orElseThrow(() -> new IllegalArgumentException("Active journey configuration not found: " + journeyCode));
        return deserialize(entity.getConfigJson());
    }

    @Transactional(readOnly = true)
    public Long getActiveVersion(String journeyCode) {
        return repository.findByJourneyCodeAndIsActiveTrue(journeyCode)
                .map(JourneyConfigEntity::getConfigVersion)
                .orElse(1L);
    }

    @Transactional(readOnly = true)
    public List<String> validate(JourneyConfiguration config) {
        return validator.validate(config);
    }

    public Map<String, Object> create(JourneyConfiguration config, String updatedBy) {
        if (config == null || config.getJourneyCode() == null || config.getJourneyCode().isBlank()) {
            throw new IllegalArgumentException("journeyCode is required.");
        }
        if (repository.findByJourneyCode(config.getJourneyCode()).isPresent()) {
            throw new IllegalArgumentException("Journey configuration already exists: " + config.getJourneyCode());
        }
        List<String> errors = validator.validate(config);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Invalid journey configuration: " + String.join("; ", errors));
        }

        JourneyConfigEntity entity = new JourneyConfigEntity();
        entity.setJourneyCode(config.getJourneyCode().trim());
        entity.setJourneyName(config.getJourneyName().trim());
        entity.setConfigJson(serialize(config));
        entity.setConfigVersion(1L);
        entity.setIsActive(true);
        entity.setUpdatedBy(updatedBy != null ? updatedBy : "ADMIN");
        entity.setUpdatedAt(LocalDateTime.now());
        repository.saveAndFlush(entity);
        return getConfigResponse(entity.getJourneyCode());
    }

    public Map<String, Object> update(String journeyCode, Long expectedVersion, JourneyConfiguration config, String updatedBy) {
        JourneyConfigEntity existing = repository.findByJourneyCode(journeyCode)
                .orElseThrow(() -> new IllegalArgumentException("Journey configuration not found: " + journeyCode));
        config.setJourneyCode(journeyCode);

        List<String> errors = validator.validate(config);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Invalid journey configuration: " + String.join("; ", errors));
        }

        long versionToCheck = expectedVersion != null ? expectedVersion : existing.getConfigVersion();
        int updated = repository.updateWithOptimisticVersion(
                journeyCode,
                config.getJourneyName().trim(),
                serialize(config),
                true,
                updatedBy != null ? updatedBy : "ADMIN",
                LocalDateTime.now(),
                versionToCheck
        );
        if (updated == 0) {
            throw new OptimisticLockingFailureException(
                    "Configuration was modified by another user. Expected version " + versionToCheck + ", please reload.");
        }
        return getConfigResponse(journeyCode);
    }

    private String serialize(JourneyConfiguration config) {
        try {
            return objectMapper.writeValueAsString(config);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize journey configuration.", ex);
        }
    }

    private JourneyConfiguration deserialize(String json) {
        try {
            return objectMapper.readValue(json, JourneyConfiguration.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to deserialize journey configuration.", ex);
        }
    }
}
