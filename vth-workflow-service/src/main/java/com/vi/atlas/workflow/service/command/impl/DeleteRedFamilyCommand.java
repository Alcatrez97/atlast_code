package com.vi.atlas.workflow.service.command.impl;

import com.vi.atlas.workflow.dto.CommandParameterDto;
import com.vi.atlas.workflow.entity.CustomerForm;
import com.vi.atlas.workflow.entity.ExecutionLog;
import com.vi.atlas.workflow.entity.PostpaidOnboardRedFamilyDtl;
import com.vi.atlas.workflow.entity.WorkflowInstance;
import com.vi.atlas.workflow.entity.WorkflowInstanceStatus;
import com.vi.atlas.workflow.repository.CustomerFormRepository;
import com.vi.atlas.workflow.repository.ExecutionRepository;
import com.vi.atlas.workflow.repository.PostpaidOnboardRedFamilyDtlRepository;
import com.vi.atlas.workflow.repository.WorkflowInstanceRepository;
import com.vi.atlas.workflow.service.ExecutionService;
import com.vi.atlas.workflow.service.command.WorkflowCommand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Handles Red Family group rejection/soft-deletion for both Primary and Secondary CAFs:
 * <ul>
 *   <li>Primary rejection ({@code is_group=Y, is_primary_number=Y}): soft-deletes all group rows
 *       in {@code postpaid_onboard_red_family_dtl}, updates all group {@code POSTPAID_ONBOARD_CAF}
 *       statuses to the configured {@code formStatus}, and terminates active secondary workflows.</li>
 *   <li>Secondary rejection ({@code is_group=Y, is_primary_number=N}): soft-deletes only that
 *       secondary CAF and updates its {@code form_status}; if no active secondaries remain in the
 *       group, publishes an {@code ALL_SECONDARY_REJECTED} event with {@code groupId} and
 *       {@code circleId} to Kafka.</li>
 * </ul>
 */
@Component
public class DeleteRedFamilyCommand implements WorkflowCommand {

    private static final Logger log = LoggerFactory.getLogger(DeleteRedFamilyCommand.class);

    private static final String DEFAULT_FORM_STATUS = "Deleted";
    private static final String DEFAULT_TOPIC = "red-family-events";
    private static final String DEFAULT_EVENT_TYPE = "ALL_SECONDARY_REJECTED";

    private static final Collection<WorkflowInstanceStatus> ACTIVE_STATUSES = List.of(
            WorkflowInstanceStatus.CREATED,
            WorkflowInstanceStatus.RUNNING,
            WorkflowInstanceStatus.WAITING
    );

    @Autowired
    private CustomerFormRepository customerFormRepository;

    @Autowired
    private PostpaidOnboardRedFamilyDtlRepository redFamilyDtlRepository;

    @Autowired
    private WorkflowInstanceRepository workflowInstanceRepository;

    @Autowired
    private ExecutionRepository executionRepository;

    @Autowired
    @Lazy
    private ExecutionService executionService;

    @Autowired(required = false)
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Override
    public String getCommandType() {
        return "DELETE_RED_FAMILY";
    }

    @Override
    public String getDisplayName() {
        return "Delete Red Family";
    }

    @Override
    public String getDescription() {
        return "Soft-deletes Red Family group members on rejection. Primary rejection stops all active secondary CAFs; secondary rejection stops only itself and emits a Kafka event when all secondaries are rejected.";
    }

    @Override
    public String getCategory() {
        return "Lifecycle";
    }

    @Override
    public List<CommandParameterDto> getParameters() {
        return List.of(
                new CommandParameterDto(
                        "formStatus",
                        "Form Status Value",
                        "text",
                        false,
                        DEFAULT_FORM_STATUS,
                        "Target form_status to assign in POSTPAID_ONBOARD_CAF (default: Deleted)"
                ),
                new CommandParameterDto(
                        "allSecondaryRejectedTopic",
                        "All-Secondary-Rejected Kafka Topic",
                        "text",
                        false,
                        DEFAULT_TOPIC,
                        "Kafka topic notified with groupId & circleId when all secondary CAFs in the group are rejected"
                ),
                new CommandParameterDto(
                        "allSecondaryRejectedEventType",
                        "All-Secondary-Rejected Event Type",
                        "text",
                        false,
                        DEFAULT_EVENT_TYPE,
                        "eventType field included in the emitted Kafka event payload"
                )
        );
    }

    @Override
    @Transactional
    public Map<String, Object> execute(Map<String, Object> input) throws Exception {
        Long cafId = resolveCafId(input);
        if (cafId == null) {
            log.warn("DELETE_RED_FAMILY skipped: could not resolve cafId from input.");
            return Map.of("deleted", false, "reason", "Missing cafId");
        }

        CustomerForm currentForm = customerFormRepository.findById(cafId).orElse(null);
        if (currentForm == null || !Boolean.TRUE.equals(currentForm.getIsGroup())) {
            log.info("DELETE_RED_FAMILY skipped: cafId={} is not part of a Red Family group.", cafId);
            return Map.of("deleted", false, "isGroup", false, "cafId", cafId);
        }

        String targetFormStatus = firstNonBlank(getStringParam(input, "formStatus", "status"), DEFAULT_FORM_STATUS);
        String topic = firstNonBlank(getStringParam(input, "allSecondaryRejectedTopic", "topic", "kafkaTopic"), DEFAULT_TOPIC);
        String eventType = firstNonBlank(getStringParam(input, "allSecondaryRejectedEventType", "eventType"), DEFAULT_EVENT_TYPE);
        String actor = firstNonBlank(getStringParam(input, "resolvedBy"), "WORKFLOW_ENGINE");
        String currentInstanceId = getStringParam(input, "_instanceId");

        String groupId = resolveGroupId(currentForm.getId());
        boolean isPrimary = Boolean.TRUE.equals(currentForm.getIsPrimaryNumber());

        if (isPrimary) {
            return handlePrimaryRejection(currentForm, groupId, targetFormStatus, actor, currentInstanceId);
        }
        return handleSecondaryRejection(currentForm, groupId, targetFormStatus, topic, eventType, actor, currentInstanceId);
    }

    private Map<String, Object> handlePrimaryRejection(CustomerForm primaryForm,
                                                       String groupId,
                                                       String targetFormStatus,
                                                       String actor,
                                                       String currentInstanceId) {
        List<CustomerForm> groupForms = loadGroupForms(primaryForm, groupId);

        List<Long> groupCafIds = groupForms.stream()
                .map(CustomerForm::getId)
                .filter(Objects::nonNull)
                .toList();

        int softDeletedCount = softDeleteFamilyDetails(groupCafIds, actor);

        int terminatedCount = 0;
        for (CustomerForm member : groupForms) {
            member.setFormStatus(targetFormStatus);
            customerFormRepository.save(member);

            terminatedCount += terminateActiveWorkflowsForCaf(member.getId(), currentInstanceId);
        }

        log.info("DELETE_RED_FAMILY [PRIMARY] cafId={}, groupId={}, formStatus={}, softDeletedDtls={}, terminatedInstances={}",
                primaryForm.getId(), groupId, targetFormStatus, softDeletedCount, terminatedCount);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", true);
        result.put("role", "PRIMARY");
        result.put("cafId", primaryForm.getId());
        result.put("groupId", groupId);
        result.put("formStatus", targetFormStatus);
        result.put("softDeletedDtlCount", softDeletedCount);
        result.put("terminatedInstances", terminatedCount);
        return result;
    }

    private Map<String, Object> handleSecondaryRejection(CustomerForm secondaryForm,
                                                         String groupId,
                                                         String targetFormStatus,
                                                         String topic,
                                                         String eventType,
                                                         String actor,
                                                         String currentInstanceId) {
        secondaryForm.setFormStatus(targetFormStatus);
        customerFormRepository.save(secondaryForm);

        int softDeletedCount = softDeleteFamilyDetails(List.of(secondaryForm.getId()), actor);
        int terminatedCount = terminateActiveWorkflowsForCaf(secondaryForm.getId(), currentInstanceId);

        boolean allSecondariesRejected = false;
        boolean eventEmitted = false;
        Long primaryCafId = null;
        Integer circleId = secondaryForm.getCircleId();

        if (groupId != null && !groupId.isBlank()) {
            List<CustomerForm> groupForms = loadGroupForms(secondaryForm, groupId);
            CustomerForm primaryForm = groupForms.stream()
                    .filter(f -> Boolean.TRUE.equals(f.getIsPrimaryNumber()))
                    .findFirst()
                    .orElse(null);

            if (primaryForm != null) {
                primaryCafId = primaryForm.getId();
                if (circleId == null) {
                    circleId = primaryForm.getCircleId();
                }
            }

            List<Long> secondaryCafIds = groupForms.stream()
                    .filter(f -> !Boolean.TRUE.equals(f.getIsPrimaryNumber()))
                    .map(CustomerForm::getId)
                    .filter(Objects::nonNull)
                    .toList();

            if (!secondaryCafIds.isEmpty()) {
                long remainingActiveSecondaries = redFamilyDtlRepository.countActiveByCafIdIn(secondaryCafIds);
                allSecondariesRejected = (remainingActiveSecondaries == 0);
            }
        }

        if (allSecondariesRejected) {
            eventEmitted = emitAllSecondaryRejectedEvent(topic, eventType, groupId, circleId, primaryCafId, secondaryForm.getId());
        }

        log.info("DELETE_RED_FAMILY [SECONDARY] cafId={}, groupId={}, formStatus={}, softDeletedDtls={}, terminatedInstances={}, allSecondariesRejected={}, eventEmitted={}",
                secondaryForm.getId(), groupId, targetFormStatus, softDeletedCount, terminatedCount, allSecondariesRejected, eventEmitted);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", true);
        result.put("role", "SECONDARY");
        result.put("cafId", secondaryForm.getId());
        result.put("groupId", groupId);
        result.put("circleId", circleId);
        result.put("formStatus", targetFormStatus);
        result.put("softDeletedDtlCount", softDeletedCount);
        result.put("terminatedInstances", terminatedCount);
        result.put("allSecondariesRejected", allSecondariesRejected);
        result.put("eventEmitted", eventEmitted);
        return result;
    }

    private String resolveGroupId(Long cafId) {
        if (cafId == null) {
            return null;
        }
        return redFamilyDtlRepository.findByCafId(cafId).stream()
                .map(PostpaidOnboardRedFamilyDtl::getGroupId)
                .filter(g -> g != null && !g.isBlank())
                .findFirst()
                .orElse(null);
    }

    private List<CustomerForm> loadGroupForms(CustomerForm currentForm, String groupId) {
        if (groupId == null || groupId.isBlank()) {
            return List.of(currentForm);
        }
        Set<Long> cafIds = new LinkedHashSet<>();
        for (PostpaidOnboardRedFamilyDtl dtl : redFamilyDtlRepository.findByGroupId(groupId)) {
            if (dtl.getCafId() != null) {
                cafIds.add(dtl.getCafId());
            }
        }
        if (currentForm.getId() != null) {
            cafIds.add(currentForm.getId());
        }
        List<CustomerForm> forms = customerFormRepository.findAllById(cafIds);
        return forms.isEmpty() ? List.of(currentForm) : forms;
    }

    private int softDeleteFamilyDetails(List<Long> cafIds, String actor) {
        if (cafIds == null || cafIds.isEmpty()) {
            return 0;
        }
        List<PostpaidOnboardRedFamilyDtl> activeDtls = redFamilyDtlRepository.findActiveByCafIdIn(cafIds);
        if (activeDtls.isEmpty()) {
            return 0;
        }
        activeDtls.forEach(dtl -> dtl.softDelete(actor));
        redFamilyDtlRepository.saveAll(activeDtls);
        redFamilyDtlRepository.flush();
        return activeDtls.size();
    }

    private int terminateActiveWorkflowsForCaf(Long secondaryCafId, String currentInstanceId) {
        String key = String.valueOf(secondaryCafId);
        Set<String> instanceIdsToTerminate = new LinkedHashSet<>();

        for (WorkflowInstance wi : workflowInstanceRepository.findByBusinessKeyAndStatusIn(key, ACTIVE_STATUSES)) {
            instanceIdsToTerminate.add(wi.getId());
        }
        for (WorkflowInstanceStatus status : ACTIVE_STATUSES) {
            for (ExecutionLog logEntry : executionRepository.findByContextIdAndStatus(key, status)) {
                if (logEntry.getInstanceId() != null) {
                    instanceIdsToTerminate.add(logEntry.getInstanceId());
                }
            }
        }

        if (currentInstanceId != null) {
            instanceIdsToTerminate.remove(currentInstanceId);
        }

        int count = 0;
        for (String instanceId : instanceIdsToTerminate) {
            try {
                executionService.terminateInstance(instanceId);
                count++;
            } catch (Exception ex) {
                log.warn("Failed to terminate secondary workflow instance {} for cafId={}: {}",
                        instanceId, secondaryCafId, ex.getMessage());
            }
        }
        return count;
    }

    private boolean emitAllSecondaryRejectedEvent(String topic,
                                                  String eventType,
                                                  String groupId,
                                                  Integer circleId,
                                                  Long primaryCafId,
                                                  Long lastRejectedCafId) {
        if (kafkaTemplate == null) {
            log.warn("KafkaTemplate unavailable; skipped publishing {} for groupId={}, circleId={}",
                    eventType, groupId, circleId);
            return false;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventType", eventType);
        payload.put("groupId", groupId);
        payload.put("circleId", circleId);
        if (primaryCafId != null) {
            payload.put("primaryCafId", primaryCafId);
        }
        payload.put("lastRejectedCafId", lastRejectedCafId);

        try {
            kafkaTemplate.send(topic, groupId, payload);
            log.info("Published {} to Kafka topic '{}' for groupId={}, circleId={}",
                    eventType, topic, groupId, circleId);
            return true;
        } catch (Exception ex) {
            log.error("Failed to publish {} to Kafka topic '{}' for groupId={}: {}",
                    eventType, topic, groupId, ex.getMessage(), ex);
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private Long resolveCafId(Map<String, Object> input) {
        String raw = getStringParam(input, "cafId", "businessKey", "trackingId", "_businessKey");
        if (raw == null && input.get("_context") instanceof Map<?, ?> ctx) {
            Object v = ctx.get("cafId");
            if (v == null) v = ctx.get("businessKey");
            if (v == null) v = ctx.get("trackingId");
            if (v != null) raw = String.valueOf(v);
        }
        if (raw == null && input.get("_instanceId") != null) {
            String instId = String.valueOf(input.get("_instanceId"));
            raw = workflowInstanceRepository.findById(instId)
                    .map(WorkflowInstance::getBusinessKey)
                    .orElse(null);
        }
        if (raw == null && input.get("_contextId") != null) {
            raw = String.valueOf(input.get("_contextId"));
        }
        return CustomerForm.parseCafId(raw);
    }

    private String firstNonBlank(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }
}
