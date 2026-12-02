package com.vi.atlas.workflow.service;

import com.vi.atlas.common.dto.*;
import com.vi.atlas.workflow.dto.CommandMetadataDto;
import com.vi.atlas.workflow.entity.*;
import com.vi.atlas.workflow.repository.*;
import com.vi.atlas.workflow.service.command.CommandRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration"
})
@Transactional
@ActiveProfiles("test")
@DirtiesContext
public class DeleteRedFamilyCommandIntegrationTest {

    @Autowired
    private WorkflowService workflowService;
    @Autowired
    private ExecutionService executionService;
    @Autowired
    private BucketResolutionService bucketResolutionService;
    @Autowired
    private CommandRegistry commandRegistry;

    @Autowired
    private CustomerFormRepository customerFormRepository;
    @Autowired
    private PostpaidOnboardRedFamilyDtlRepository redFamilyDtlRepository;
    @Autowired
    private WorkflowInstanceRepository instanceRepository;
    @Autowired
    private EventSubscriptionRepository subscriptionRepository;
    @Autowired
    private BucketExecutionRepository bucketExecutionRepository;
    @Autowired
    private EntityRevertRepository entityRevertRepository;

    @MockBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    private String workflowKey;

    @BeforeEach
    public void setUp() {
        workflowKey = "RED_FAM_WF_" + UUID.randomUUID().toString().substring(0, 8);

        WorkflowDefinitionDto defDto = new WorkflowDefinitionDto();
        defDto.setKey(workflowKey);
        defDto.setName("Red Family A2 Rejection Workflow");
        WorkflowDefinitionDto createdDef = workflowService.createWorkflowDefinition(defDto);
        String versionId = createdDef.getVersions().get(0).getId();

        // START -> BUCKET(A2) -> DECISION -> [Accept -> END] / [Reject ->
        // COMMAND(DELETE_RED_FAMILY) -> END]
        WorkflowNodeDto start = node("start", "START", "Start");
        WorkflowNodeDto bucket = node("bucket-a2", "BUCKET", "A2 Bucket");
        bucket.getData().put("bucketId", "A2");

        WorkflowNodeDto decision = node("dec-1", "DECISION", "Evaluate");
        decision.getData().put("decisionField", "lastOutcome");

        WorkflowNodeDto cmdDelete = node("cmd-del-family", "COMMAND", "Delete Red Family");
        cmdDelete.getData().put("commandType", "DELETE_RED_FAMILY");
        cmdDelete.getData().put("formStatus", "Deleted");
        cmdDelete.getData().put("allSecondaryRejectedTopic", "red-family-events");

        WorkflowNodeDto endApproved = node("end-ok", "END", "Approved");
        WorkflowNodeDto endRejected = node("end-rej", "END", "Rejected");

        WorkflowGraphDto graph = new WorkflowGraphDto();
        graph.setNodes(List.of(start, bucket, cmdDelete, endApproved, endRejected));
        WorkflowEdgeDto acceptEdge = edge("e2", "bucket-a2", "end-ok", null);
        acceptEdge.getData().put("outcomeType", "Accept");
        WorkflowEdgeDto rejectEdge = edge("e3", "bucket-a2", "cmd-del-family", null);
        rejectEdge.getData().put("outcomeType", "Reject");
        graph.setEdges(List.of(
                edge("e1", "start", "bucket-a2", null),
                acceptEdge,
                rejectEdge,
                edge("e4", "cmd-del-family", "end-rej", null)));

        workflowService.updateDraftVersion(versionId, graph);
        workflowService.transitionVersionStatus(versionId, "REVIEW");
        workflowService.transitionVersionStatus(versionId, "APPROVED");
        workflowService.transitionVersionStatus(versionId, "PUBLISHED");
    }

    @Test
    public void testCommandCatalogIncludesDeleteRedFamilyWithEditableFormStatus() {
        CommandMetadataDto meta = commandRegistry.getCommandCatalog().stream()
                .filter(c -> "DELETE_RED_FAMILY".equals(c.getType()))
                .findFirst()
                .orElseThrow();

        assertEquals("Delete Red Family", meta.getDisplayName());
        assertEquals("Lifecycle", meta.getCategory());

        var formStatusParam = meta.getParameters().stream()
                .filter(p -> "formStatus".equals(p.getName()))
                .findFirst()
                .orElseThrow();
        assertEquals("Deleted", formStatusParam.getDefaultValue());
        assertEquals("text", formStatusParam.getType());
    }

    @Test
    public void testPrimaryRejectionTerminatesAllSecondariesAndSoftDeletesGroup() {
        String groupId = "GRP-FAM-1001";
        long primaryCaf = 500101L;
        long secCaf1 = 500102L;
        long secCaf2 = 500103L;

        seedGroupMember(primaryCaf, groupId, 22, true, "9800000001");
        seedGroupMember(secCaf1, groupId, 22, false, "9800000002");
        seedGroupMember(secCaf2, groupId, 22, false, "9800000003");

        String primaryInstId = startCafWorkflow(primaryCaf, 22).getInstanceId();
        String secInst1Id = startCafWorkflow(secCaf1, 22).getInstanceId();
        String secInst2Id = startCafWorkflow(secCaf2, 22).getInstanceId();

        assertEquals("WAITING", instanceRepository.findById(secInst1Id).orElseThrow().getStatus());
        assertEquals("WAITING", instanceRepository.findById(secInst2Id).orElseThrow().getStatus());

        // Reject Primary in A2 bucket -> triggers DELETE_RED_FAMILY command
        bucketResolutionService.resolveBucket(primaryInstId, "A2", "Reject", "ops_agent", "Primary KYC invalid");

        assertEquals("COMPLETED", instanceRepository.findById(primaryInstId).orElseThrow().getStatus());
        assertEquals("TERMINATED", instanceRepository.findById(secInst1Id).orElseThrow().getStatus());
        assertEquals("TERMINATED", instanceRepository.findById(secInst2Id).orElseThrow().getStatus());

        // Verify all CustomerForms updated to configured formStatus ("Deleted")
        assertEquals("Deleted", customerFormRepository.findById(primaryCaf).orElseThrow().getFormStatus());
        assertEquals("Deleted", customerFormRepository.findById(secCaf1).orElseThrow().getFormStatus());
        assertEquals("Deleted", customerFormRepository.findById(secCaf2).orElseThrow().getFormStatus());

        // Verify all Red Family DTL rows are soft-deleted
        assertEquals(0, redFamilyDtlRepository.countActiveByCafIdIn(List.of(primaryCaf, secCaf1, secCaf2)));
        for (Long cafId : List.of(primaryCaf, secCaf1, secCaf2)) {
            PostpaidOnboardRedFamilyDtl dtl = redFamilyDtlRepository.findByCafId(cafId).get(0);
            assertFalse(dtl.getIsActive());
            assertTrue(dtl.getIsDeleted());
            assertNotNull(dtl.getDeletedDate());
        }

        // Verify secondary subscriptions, buckets, and entity reverts were closed
        for (String secInstId : List.of(secInst1Id, secInst2Id)) {
            assertTrue(subscriptionRepository.findByWorkflowInstanceIdOrderByCreatedAtDesc(secInstId)
                    .stream().noneMatch(s -> "ACTIVE".equalsIgnoreCase(s.getStatus())));
            assertTrue(bucketExecutionRepository.findByWorkflowInstanceId(secInstId)
                    .stream().allMatch(b -> "RESOLVED".equalsIgnoreCase(b.getStatus())));
            assertTrue(entityRevertRepository.findByWorkflowInstanceId(secInstId)
                    .stream().noneMatch(EntityRevert::isActive));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testSecondaryRejectionAffectsOnlySelfUntilAllSecondariesReject() {
        String groupId = "GRP-FAM-2002";
        long primaryCaf = 600201L;
        long secCaf1 = 600202L;
        long secCaf2 = 600203L;

        seedGroupMember(primaryCaf, groupId, 14, true, "9811111101");
        seedGroupMember(secCaf1, groupId, 14, false, "9811111102");
        seedGroupMember(secCaf2, groupId, 14, false, "9811111103");

        String primaryInstId = startCafWorkflow(primaryCaf, 14).getInstanceId();
        String secInst1Id = startCafWorkflow(secCaf1, 14).getInstanceId();
        String secInst2Id = startCafWorkflow(secCaf2, 14).getInstanceId();

        // 1. Reject first secondary -> only secCaf1 is soft-deleted; primary & secCaf2
        // stay WAITING; no Kafka event yet
        bucketResolutionService.resolveBucket(secInst1Id, "A2", "Reject", "ops_agent", "Secondary 1 rejected");

        assertEquals("COMPLETED", instanceRepository.findById(secInst1Id).orElseThrow().getStatus());
        assertEquals("WAITING", instanceRepository.findById(primaryInstId).orElseThrow().getStatus());
        assertEquals("WAITING", instanceRepository.findById(secInst2Id).orElseThrow().getStatus());

        assertEquals("Deleted", customerFormRepository.findById(secCaf1).orElseThrow().getFormStatus());
        assertEquals("A2 Pending", customerFormRepository.findById(primaryCaf).orElseThrow().getFormStatus());
        assertEquals("A2 Pending", customerFormRepository.findById(secCaf2).orElseThrow().getFormStatus());

        assertFalse(redFamilyDtlRepository.findByCafId(secCaf1).get(0).getIsActive());
        assertTrue(redFamilyDtlRepository.findByCafId(secCaf2).get(0).getIsActive());
        assertTrue(redFamilyDtlRepository.findByCafId(primaryCaf).get(0).getIsActive());
        verify(kafkaTemplate, never()).send(eq("red-family-events"), any(), any());

        // 2. Reject second (last) secondary -> emits ALL_SECONDARY_REJECTED Kafka event
        // with groupId & circleId
        bucketResolutionService.resolveBucket(secInst2Id, "A2", "Reject", "ops_agent", "Secondary 2 rejected");

        assertEquals("Deleted", customerFormRepository.findById(secCaf2).orElseThrow().getFormStatus());
        assertEquals("WAITING", instanceRepository.findById(primaryInstId).orElseThrow().getStatus());
        assertTrue(redFamilyDtlRepository.findByCafId(primaryCaf).get(0).getIsActive());
        assertEquals(0, redFamilyDtlRepository.countActiveByCafIdIn(List.of(secCaf1, secCaf2)));

        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(kafkaTemplate, times(1)).send(eq("red-family-events"), eq(groupId), payloadCaptor.capture());

        Map<String, Object> emitted = payloadCaptor.getValue();
        assertEquals("ALL_SECONDARY_REJECTED", emitted.get("eventType"));
        assertEquals(groupId, emitted.get("groupId"));
        assertEquals(14, emitted.get("circleId"));
        assertEquals(primaryCaf, emitted.get("primaryCafId"));
        assertEquals(secCaf2, emitted.get("lastRejectedCafId"));
    }

    @Test
    public void testEditableCustomFormStatusInCommandConfig() throws Exception {
        String groupId = "GRP-FAM-3003";
        long secCaf = 700302L;
        seedGroupMember(700301L, groupId, 11, true, "9822222201");
        seedGroupMember(secCaf, groupId, 11, false, "9822222202");

        var cmd = commandRegistry.getCommand("DELETE_RED_FAMILY").orElseThrow();
        Map<String, Object> res = cmd.execute(Map.of(
                "cafId", String.valueOf(secCaf),
                "formStatus", "CUSTOM_CANCELLED"));

        assertEquals(true, res.get("deleted"));
        assertEquals("CUSTOM_CANCELLED", customerFormRepository.findById(secCaf).orElseThrow().getFormStatus());
    }

    @Test
    public void testDeleteCommandCancelsActiveWorkflowForMentionedCaf() throws Exception {
        String groupId = "GRP-FAM-4004";
        long primaryCaf = 800401L;
        long secCaf = 800402L;

        seedGroupMember(primaryCaf, groupId, 19, true, "9833333301");
        seedGroupMember(secCaf, groupId, 19, false, "9833333302");

        String primaryInstId = startCafWorkflow(primaryCaf, 19).getInstanceId();
        String secInstId = startCafWorkflow(secCaf, 19).getInstanceId();
        assertEquals("WAITING", instanceRepository.findById(secInstId).orElseThrow().getStatus());
        assertEquals("WAITING", instanceRepository.findById(primaryInstId).orElseThrow().getStatus());

        var cmd = commandRegistry.getCommand("DELETE_RED_FAMILY").orElseThrow();
        Map<String, Object> secRes = cmd.execute(Map.of("cafId", String.valueOf(secCaf)));

        assertEquals(true, secRes.get("deleted"));
        assertEquals(1, secRes.get("terminatedInstances"));
        assertEquals("TERMINATED", instanceRepository.findById(secInstId).orElseThrow().getStatus());
        assertEquals("WAITING", instanceRepository.findById(primaryInstId).orElseThrow().getStatus());

        Map<String, Object> primRes = cmd.execute(Map.of("cafId", String.valueOf(primaryCaf)));
        assertEquals(true, primRes.get("deleted"));
        assertEquals(1, primRes.get("terminatedInstances"));
        assertEquals("TERMINATED", instanceRepository.findById(primaryInstId).orElseThrow().getStatus());
    }

    private void seedGroupMember(Long cafId, String groupId, int circleId, boolean isPrimary, String msisdn) {
        CustomerForm form = new CustomerForm(cafId, "SUBMITTED", circleId);
        form.setIsGroup(true);
        form.setIsPrimaryNumber(isPrimary);
        customerFormRepository.saveAndFlush(form);

        PostpaidOnboardRedFamilyDtl dtl = new PostpaidOnboardRedFamilyDtl();
        dtl.setCafId(cafId);
        dtl.setGroupId(groupId);
        dtl.setMsisdn(msisdn);
        dtl.setCircleId(circleId);
        dtl.setIsActive(true);
        dtl.setIsDeleted(false);
        dtl.setCreatedBy("TEST");
        dtl.setUpdatedBy("TEST");
        redFamilyDtlRepository.saveAndFlush(dtl);
    }

    private ExecutionLogDto startCafWorkflow(Long cafId, int circleId) {
        ExecutionRequestDto req = new ExecutionRequestDto();
        req.setBusinessKey(String.valueOf(cafId));
        req.setContextId(String.valueOf(cafId));
        req.setCircleId(circleId);
        req.setContext(new HashMap<>(Map.of("cafId", cafId, "circleId", circleId)));
        return executionService.execute(workflowKey, req);
    }

    private WorkflowNodeDto node(String id, String type, String label) {
        WorkflowNodeDto n = new WorkflowNodeDto();
        n.setId(id);
        n.setType(type);
        n.setLabel(label);
        return n;
    }

    private WorkflowEdgeDto edge(String id, String source, String target, String condition) {
        WorkflowEdgeDto e = new WorkflowEdgeDto();
        e.setId(id);
        e.setSource(source);
        e.setTarget(target);
        if (condition != null) {
            e.getData().put("condition", condition);
        }
        return e;
    }
}
