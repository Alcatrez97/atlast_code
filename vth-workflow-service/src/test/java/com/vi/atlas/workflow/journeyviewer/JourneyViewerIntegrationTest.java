package com.vi.atlas.workflow.journeyviewer;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.config.service.JourneyConfigService;
import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import com.vi.atlas.workflow.journeyviewer.metadata.RelationshipSuggestionService;
import com.vi.atlas.workflow.journeyviewer.query.SqlPredicateValidator;
import com.vi.atlas.workflow.journeyviewer.runtime.JourneyExplorerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration"
})
@Transactional
@ActiveProfiles("test")
@DirtiesContext
public class JourneyViewerIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private DatabaseMetadataService metadataService;
    @Autowired private RelationshipSuggestionService suggestionService;
    @Autowired private JourneyConfigService configService;
    @Autowired private JourneyExplorerService explorerService;
    @Autowired private SqlPredicateValidator sqlPredicateValidator;

    @BeforeEach
    public void setUpTestTables() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS CAF_STG (" +
                "CAF_ID BIGINT PRIMARY KEY, " +
                "CAF_NUMBER VARCHAR(60) NOT NULL, " +
                "MSISDN VARCHAR(20), " +
                "ALL_DOCUMENTS_ARRIVED VARCHAR(1), " +
                "STATUS VARCHAR(40), " +
                "CREATED_DATE TIMESTAMP)");

        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS DOCUMENTS_STG (" +
                "DOC_ID VARCHAR(50) PRIMARY KEY, " +
                "CAF_NUMBER VARCHAR(60) NOT NULL, " +
                "DOC_TYPE VARCHAR(40), " +
                "STATUS VARCHAR(40), " +
                "CREATED_DATE TIMESTAMP)");

        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS KYC_API_AUDIT (" +
                "AUDIT_ID VARCHAR(50) PRIMARY KEY, " +
                "CAF_NUMBER VARCHAR(60), " +
                "CAF_ID BIGINT, " +
                "MSISDN VARCHAR(20), " +
                "CORRELATION_ID VARCHAR(60), " +
                "API_NAME VARCHAR(80), " +
                "SERVICE_NAME VARCHAR(80), " +
                "STATUS VARCHAR(40), " +
                "ERROR_DESCRIPTION VARCHAR(500), " +
                "REQUEST_PAYLOAD CLOB, " +
                "RESPONSE_PAYLOAD CLOB, " +
                "CREATED_DATE TIMESTAMP)");

        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS OMS_API_AUDIT (" +
                "AUDIT_ID VARCHAR(50) PRIMARY KEY, " +
                "CAF_NUMBER VARCHAR(60), " +
                "CAF_ID BIGINT, " +
                "MSISDN VARCHAR(20), " +
                "CORRELATION_ID VARCHAR(60), " +
                "API_NAME VARCHAR(80), " +
                "SERVICE_NAME VARCHAR(80), " +
                "STATUS VARCHAR(40), " +
                "ERROR_DESCRIPTION VARCHAR(500), " +
                "REQUEST_PAYLOAD CLOB, " +
                "RESPONSE_PAYLOAD CLOB, " +
                "CREATED_DATE TIMESTAMP)");

        metadataService.evictCache();

        jdbcTemplate.update("DELETE FROM OMS_API_AUDIT");
        jdbcTemplate.update("DELETE FROM KYC_API_AUDIT");
        jdbcTemplate.update("DELETE FROM DOCUMENTS_STG");
        jdbcTemplate.update("DELETE FROM CAF_STG");

        // Out-of-order: Document arrives at 10:00:00, CAF arrives at 10:01:00, KYC at 10:02:00, OMS at 10:03:00
        jdbcTemplate.update("INSERT INTO DOCUMENTS_STG VALUES (?, ?, ?, ?, ?)",
                "DOC-1", "CAF-2026-9901", "PASSPORT", "STAGED", Timestamp.from(Instant.parse("2026-12-01T10:00:00Z")));
        // Undated document row to verify explicit null-timestamp handling
        jdbcTemplate.update("INSERT INTO DOCUMENTS_STG VALUES (?, ?, ?, ?, ?)",
                "DOC-2", "CAF-2026-9901", "PHOTO", "STAGED", null);

        jdbcTemplate.update("INSERT INTO CAF_STG VALUES (?, ?, ?, ?, ?, ?)",
                9901L, "CAF-2026-9901", "9876543210", "Y", "IN_PROGRESS", Timestamp.from(Instant.parse("2026-12-01T10:01:00Z")));

        jdbcTemplate.update("INSERT INTO KYC_API_AUDIT VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "KYC-1", "CAF-2026-9901", 9901L, "9876543210", "CORR-1", "VERIFY_KYC", "KYC_SVC", "SUCCESS", null,
                "{\"aadhaar\":\"123456789012\",\"cafNumber\":\"CAF-2026-9901\"}",
                "{\"verified\":true}",
                Timestamp.from(Instant.parse("2026-12-01T10:02:00Z")));

        jdbcTemplate.update("INSERT INTO OMS_API_AUDIT VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "OMS-1", "CAF-2026-9901", 9901L, "9876543210", "CORR-2", "CREATE_ORDER", "OMS_SVC", "FAILED", "Timeout",
                "{\"password\":\"secret123\",\"msisdn\":\"9876543210\"}",
                "{\"error\":\"GATEWAY_TIMEOUT\"}",
                Timestamp.from(Instant.parse("2026-12-01T10:03:00Z")));
    }

    @Test
    public void testMetadataDiscoveryAndRelationshipSuggestions() {
        var cafMeta = metadataService.getTableMetadata("DEFAULT", null, "CAF_STG");
        assertTrue(cafMeta.findColumn("CAF_NUMBER").isPresent());
        assertTrue(cafMeta.findColumn("ALL_DOCUMENTS_ARRIVED").isPresent());

        JourneyConfiguration draft = buildCafJourneyConfig("CAF_SUGGEST_TEST");
        draft.getSources().forEach(s -> s.setRelationship(null));

        var suggestions = suggestionService.suggestRelationships(draft.getSources(), "caf");
        assertFalse(suggestions.isEmpty());
        assertTrue(suggestions.stream().anyMatch(s ->
                "caf".equals(s.getParentSource())
                        && "documents".equals(s.getChildSource())
                        && "CAF_NUMBER".equalsIgnoreCase(s.getJoin().get(0).getSourceColumn())));
    }

    @Test
    public void testSqlPredicateValidationSecurityRules() {
        var kycMeta = metadataService.getTableMetadata("DEFAULT", null, "KYC_API_AUDIT");

        var param = new SourceConfig.FilterParameterConfig();
        param.setKind("CONSTANT");
        param.setValue("SUCCESS");

        List<String> validParams = sqlPredicateValidator.validate(
                "NVL(STATUS, 'UNKNOWN') = :targetStatus",
                Map.of("targetStatus", param),
                kycMeta
        );
        assertEquals(List.of("targetStatus"), validParams);

        assertThrows(IllegalArgumentException.class, () ->
                sqlPredicateValidator.validate("STATUS = 'SUCCESS'; DROP TABLE CAF_STG", Map.of(), kycMeta));
        assertThrows(IllegalArgumentException.class, () ->
                sqlPredicateValidator.validate("STATUS = (SELECT STATUS FROM CAF_STG)", Map.of(), kycMeta));
        assertThrows(IllegalArgumentException.class, () ->
                sqlPredicateValidator.validate("UNKNOWN_COL = :targetStatus", Map.of("targetStatus", param), kycMeta));
        assertThrows(IllegalArgumentException.class, () ->
                sqlPredicateValidator.validate("STATUS = :undeclared", Map.of(), kycMeta));
    }

    @Test
    public void testCycleRejectedAndOptimisticLockingEnforced() {
        JourneyConfiguration cyclic = buildCafJourneyConfig("CAF_CYCLE_TEST");
        cyclic.getSources().get(0).setRelationship(new SourceConfig.RelationshipConfig());
        cyclic.getSources().get(0).getRelationship().setParentSource("documents");
        assertFalse(configService.validate(cyclic).isEmpty());

        JourneyConfiguration valid = buildCafJourneyConfig("CAF_LOCK_TEST");
        var created = configService.create(valid, "admin1");
        assertEquals(1L, created.get("configVersion"));

        var updated = configService.update("CAF_LOCK_TEST", 1L, valid, "admin2");
        assertEquals(2L, updated.get("configVersion"));

        assertThrows(OptimisticLockingFailureException.class, () ->
                configService.update("CAF_LOCK_TEST", 1L, valid, "stale_admin"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testEndToEndJourneySearchTimelineGridAndLazyMaskedPayloads() {
        JourneyConfiguration config = buildCafJourneyConfig("CAF_ONBOARDING_TEST");
        configService.create(config, "architect");

        // 1. Root-only search
        Map<String, Object> searchResp = explorerService.searchRoot(
                "CAF_ONBOARDING_TEST", "CAF_NUMBER", "EQUALS", "CAF-2026-9901", 0, 20);
        List<Map<String, Object>> matches = (List<Map<String, Object>>) searchResp.get("matches");
        assertEquals(1, matches.size());
        String instanceRef = (String) matches.get(0).get("instanceRef");

        // 2. Reconstruct Journey & Verify Chronological Timeline (including out-of-order & undated)
        Map<String, Object> journey = explorerService.getJourneyInstance("CAF_ONBOARDING_TEST", instanceRef);
        assertEquals(false, journey.get("partialResults"));
        List<Map<String, Object>> timeline = (List<Map<String, Object>>) journey.get("timeline");
        assertEquals(5, timeline.size());

        // Document arrived first (10:00), then CAF (10:01), then KYC (10:02), then OMS (10:03), then undated DOC-2
        assertEquals("documents", timeline.get(0).get("sourceId"));
        assertEquals("caf", timeline.get(1).get("sourceId"));
        assertEquals("kycApi", timeline.get(2).get("sourceId"));
        assertEquals("omsApi", timeline.get(3).get("sourceId"));
        assertEquals("FAILED", timeline.get(3).get("semanticStatus"));
        assertEquals(true, timeline.get(4).get("undated"));
        assertNull(timeline.get(4).get("timestamp"));

        // 3. Verify CLOB payloads are NOT in timeline summary fields, and load lazily with masking
        Map<String, Object> kycEvent = timeline.get(2);
        Map<String, Object> summaryFields = (Map<String, Object>) kycEvent.get("summaryFields");
        assertFalse(summaryFields.containsKey("REQUEST_PAYLOAD"));

        String kycRecordRef = (String) kycEvent.get("recordRef");
        Map<String, Object> payloadResp = explorerService.getRecordPayloads(
                "CAF_ONBOARDING_TEST", instanceRef, "kycApi", kycRecordRef);
        Map<String, Object> payloads = (Map<String, Object>) payloadResp.get("payloads");
        assertTrue(payloads.containsKey("REQUEST_PAYLOAD"));
        Map<String, Object> reqPayload = (Map<String, Object>) payloads.get("REQUEST_PAYLOAD");
        assertEquals(true, reqPayload.get("validJson"));
        assertEquals(true, reqPayload.get("masked"));
        assertTrue(String.valueOf(reqPayload.get("content")).contains("***REDACTED***"));
        assertFalse(String.valueOf(reqPayload.get("content")).contains("123456789012"));

        // 4. Verify source grid pagination
        Map<String, Object> docsGrid = explorerService.getSourceGridPage(
                "CAF_ONBOARDING_TEST", instanceRef, "documents", 0, 10, null, null);
        assertEquals(2, docsGrid.get("totalElements"));
    }

    private JourneyConfiguration buildCafJourneyConfig(String code) {
        JourneyConfiguration cfg = new JourneyConfiguration();
        cfg.setSchemaVersion(1);
        cfg.setJourneyCode(code);
        cfg.setJourneyName("CAF Onboarding");
        cfg.setRootSource("caf");

        var search = new JourneyConfiguration.SearchConfig();
        var sf = new JourneyConfiguration.SearchFieldConfig();
        sf.setColumn("CAF_NUMBER");
        sf.setLabel("CAF Number");
        sf.setOperators(List.of("EQUALS", "STARTS_WITH"));
        sf.setDefault(true);
        search.setFields(List.of(sf));
        cfg.setSearch(search);

        SourceConfig caf = new SourceConfig();
        caf.setId("caf");
        caf.setLabel("CAF Staging");
        caf.setTable(table("CAF_STG"));
        caf.setRecordKey(List.of("CAF_ID"));
        caf.setTimeline(timeline("CAF Staged", "CREATED_DATE", "STATUS", 20));
        caf.setColumns(List.of(
                col("CAF_ID", false, false),
                col("CAF_NUMBER", false, false),
                col("MSISDN", true, false),
                col("ALL_DOCUMENTS_ARRIVED", false, false),
                col("STATUS", false, false)
        ));

        SourceConfig docs = new SourceConfig();
        docs.setId("documents");
        docs.setLabel("Documents Staging");
        docs.setTable(table("DOCUMENTS_STG"));
        docs.setRecordKey(List.of("DOC_ID"));
        docs.setRelationship(rel("caf", "CAF_NUMBER", "CAF_NUMBER"));
        docs.setTimeline(timeline("Document Staged", "CREATED_DATE", "STATUS", 10));
        docs.setColumns(List.of(col("DOC_ID", false, false), col("DOC_TYPE", false, false), col("STATUS", false, false)));

        SourceConfig kyc = new SourceConfig();
        kyc.setId("kycApi");
        kyc.setLabel("KYC API Audit");
        kyc.setTable(table("KYC_API_AUDIT"));
        kyc.setRecordKey(List.of("AUDIT_ID"));
        kyc.setRelationship(rel("caf", "CAF_NUMBER", "CAF_NUMBER"));
        kyc.setTimeline(timeline("KYC API Call", "CREATED_DATE", "STATUS", 30));
        kyc.setColumns(List.of(
                col("AUDIT_ID", false, false),
                col("API_NAME", false, false),
                col("STATUS", false, false),
                col("REQUEST_PAYLOAD", true, true),
                col("RESPONSE_PAYLOAD", true, true)
        ));

        SourceConfig oms = new SourceConfig();
        oms.setId("omsApi");
        oms.setLabel("OMS API Audit");
        oms.setTable(table("OMS_API_AUDIT"));
        oms.setRecordKey(List.of("AUDIT_ID"));
        oms.setRelationship(rel("caf", "CAF_NUMBER", "CAF_NUMBER"));
        oms.setTimeline(timeline("OMS API Call", "CREATED_DATE", "STATUS", 40));
        oms.setColumns(List.of(
                col("AUDIT_ID", false, false),
                col("API_NAME", false, false),
                col("STATUS", false, false),
                col("ERROR_DESCRIPTION", false, false),
                col("REQUEST_PAYLOAD", true, true),
                col("RESPONSE_PAYLOAD", true, true)
        ));

        cfg.setSources(List.of(caf, docs, kyc, oms));
        return cfg;
    }

    private SourceConfig.TableConfig table(String name) {
        var t = new SourceConfig.TableConfig();
        t.setConnection("DEFAULT");
        t.setName(name);
        return t;
    }

    private SourceConfig.RelationshipConfig rel(String parent, String pCol, String cCol) {
        var r = new SourceConfig.RelationshipConfig();
        r.setParentSource(parent);
        var j = new SourceConfig.JoinConfig();
        j.setParentColumn(pCol);
        j.setSourceColumn(cCol);
        r.setJoin(List.of(j));
        return r;
    }

    private SourceConfig.TimelineConfig timeline(String title, String tsCol, String statusCol, int priority) {
        var tl = new SourceConfig.TimelineConfig();
        tl.setEnabled(true);
        tl.setTitle(title);
        tl.setTimestampColumn(tsCol);
        tl.setStatusColumn(statusCol);
        tl.setSortPriority(priority);
        return tl;
    }

    private SourceConfig.ColumnConfig col(String name, boolean sensitive, boolean loadOnExpand) {
        var c = new SourceConfig.ColumnConfig();
        c.setName(name);
        c.setLabel(name);
        c.setSensitive(sensitive);
        c.setLoadOnExpand(loadOnExpand);
        c.setShowInGrid(!loadOnExpand);
        c.setShowInTimeline(!loadOnExpand);
        c.setShowInDetail(true);
        if (loadOnExpand) {
            c.setRenderType("JSON");
            c.setMasking("REDACT_CONFIGURED_FIELDS");
        }
        return c;
    }
}
