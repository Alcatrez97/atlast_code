package com.vi.atlas.workflow.journeyviewer.runtime;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.config.service.JourneyConfigService;
import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import com.vi.atlas.workflow.journeyviewer.query.DynamicQueryCompiler;
import com.vi.atlas.workflow.journeyviewer.query.QueryExecutor;
import com.vi.atlas.workflow.journeyviewer.security.DataMaskingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class JourneyExplorerService {

    private static final int MAX_GRID_PAGE_SIZE = 200;

    private final JourneyConfigService configService;
    private final DatabaseMetadataService metadataService;
    private final DynamicQueryCompiler queryCompiler;
    private final QueryExecutor queryExecutor;
    private final RelationshipResolver relationshipResolver;
    private final TimelineAssembler timelineAssembler;
    private final DataMaskingService maskingService;
    private final ReferenceCodec referenceCodec;

    @Autowired
    public JourneyExplorerService(JourneyConfigService configService,
                                  DatabaseMetadataService metadataService,
                                  DynamicQueryCompiler queryCompiler,
                                  QueryExecutor queryExecutor,
                                  RelationshipResolver relationshipResolver,
                                  TimelineAssembler timelineAssembler,
                                  DataMaskingService maskingService,
                                  ReferenceCodec referenceCodec) {
        this.configService = configService;
        this.metadataService = metadataService;
        this.queryCompiler = queryCompiler;
        this.queryExecutor = queryExecutor;
        this.relationshipResolver = relationshipResolver;
        this.timelineAssembler = timelineAssembler;
        this.maskingService = maskingService;
        this.referenceCodec = referenceCodec;
    }

    public List<JourneyConfiguration.SearchFieldConfig> getSearchFields(String journeyCode) {
        JourneyConfiguration config = configService.loadActive(journeyCode);
        return config.getSearch() != null ? config.getSearch().getFields() : List.of();
    }

    public Map<String, Object> searchRoot(String journeyCode, String field, String operator, Object value, int page, int pageSize) {
        JourneyConfiguration config = configService.loadActive(journeyCode);
        SourceConfig root = findSource(config, config.getRootSource());

        JourneyConfiguration.SearchFieldConfig fieldCfg = config.getSearch().getFields().stream()
                .filter(f -> f.getColumn().equalsIgnoreCase(field))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Search field is not permitted: " + field));

        String op = operator != null ? operator.toUpperCase(Locale.ROOT) : "EQUALS";
        if (fieldCfg.getOperators() != null && !fieldCfg.getOperators().isEmpty()
                && fieldCfg.getOperators().stream().noneMatch(o -> o.equalsIgnoreCase(op))) {
            throw new IllegalArgumentException("Operator '" + op + "' is not permitted for field '" + field + "'.");
        }

        int maxResults = config.getSearch().getMaxResults() != null ? Math.min(config.getSearch().getMaxResults(), 200) : 100;
        TableMetadata rootMeta = metadataService.getTableMetadata(root.getTable().getConnection(), root.getTable().getSchema(), root.getTable().getName());
        DynamicQueryCompiler.CompiledQuery compiled = queryCompiler.compileRootSearch(root, rootMeta, fieldCfg.getColumn(), op, value, maxResults + 1);
        List<Map<String, Object>> rows = queryExecutor.execute(root.getTable().getConnection(), compiled, maxResults + 1);

        boolean truncated = rows.size() > maxResults;
        if (truncated) {
            rows = rows.subList(0, maxResults);
        }

        int safeSize = Math.max(1, Math.min(pageSize, 100));
        int safePage = Math.max(0, page);
        int from = Math.min(safePage * safeSize, rows.size());
        int to = Math.min(from + safeSize, rows.size());

        List<Map<String, Object>> matches = new ArrayList<>();
        for (Map<String, Object> row : rows.subList(from, to)) {
            Map<String, Object> rootKeyMap = RelationshipResolver.extractRecordKeyMap(root.getRecordKey(), row);
            Map<String, Object> match = new LinkedHashMap<>();
            match.put("instanceRef", referenceCodec.encode(rootKeyMap));
            match.put("rootRecordKey", rootKeyMap);
            match.put("summary", maskRowForDisplay(root, row));
            matches.add(match);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("journeyCode", journeyCode);
        resp.put("matches", matches);
        resp.put("totalReturned", rows.size());
        resp.put("page", safePage);
        resp.put("pageSize", safeSize);
        resp.put("hasMore", to < rows.size() || truncated);
        return resp;
    }

    public Map<String, Object> getJourneyInstance(String journeyCode, String instanceRef) {
        JourneyConfiguration config = configService.loadActive(journeyCode);
        Long configVersion = configService.getActiveVersion(journeyCode);
        SourceConfig root = findSource(config, config.getRootSource());
        Map<String, Object> rootRow = fetchRootRow(root, referenceCodec.decode(instanceRef));

        RelationshipResolver.ResolvedJourney resolved = relationshipResolver.resolve(config, rootRow);
        List<Map<String, Object>> timeline = timelineAssembler.assemble(config, resolved.rowsBySource(), referenceCodec);

        List<Map<String, Object>> sourceSummaries = new ArrayList<>();
        for (SourceConfig src : config.getSources()) {
            List<Map<String, Object>> rows = resolved.rowsBySource().getOrDefault(src.getId(), List.of());
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("sourceId", src.getId());
            s.put("label", src.getLabel() != null ? src.getLabel() : src.getId());
            s.put("gridEnabled", src.getGrid() == null || src.getGrid().isEnabled());
            s.put("recordCount", rows.size());
            s.put("error", resolved.sourceErrors().get(src.getId()));
            s.put("columns", src.getColumns());
            sourceSummaries.add(s);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("journeyCode", journeyCode);
        resp.put("journeyName", config.getJourneyName());
        resp.put("configVersion", configVersion);
        resp.put("instanceRef", instanceRef);
        resp.put("summary", maskRowForDisplay(root, rootRow));
        resp.put("timeline", timeline);
        resp.put("sources", sourceSummaries);
        resp.put("partialResults", resolved.partialResults());
        return resp;
    }

    public Map<String, Object> getSourceGridPage(String journeyCode,
                                                 String instanceRef,
                                                 String sourceId,
                                                 int page,
                                                 int size,
                                                 String sortColumn,
                                                 String sortDirection) {
        JourneyConfiguration config = configService.loadActive(journeyCode);
        SourceConfig root = findSource(config, config.getRootSource());
        SourceConfig target = findSource(config, sourceId);
        Map<String, Object> rootRow = fetchRootRow(root, referenceCodec.decode(instanceRef));

        RelationshipResolver.ResolvedJourney resolved = relationshipResolver.resolve(config, rootRow);
        List<Map<String, Object>> allRows = new ArrayList<>(resolved.rowsBySource().getOrDefault(sourceId, List.of()));

        if (sortColumn != null && !sortColumn.isBlank()) {
            boolean asc = "ASC".equalsIgnoreCase(sortDirection);
            allRows.sort((a, b) -> {
                Object va = RelationshipResolver.getCaseInsensitive(a, sortColumn);
                Object vb = RelationshipResolver.getCaseInsensitive(b, sortColumn);
                int cmp = Comparator.<String>nullsLast(Comparator.naturalOrder())
                        .compare(va != null ? String.valueOf(va) : null, vb != null ? String.valueOf(vb) : null);
                return asc ? cmp : -cmp;
            });
        }

        int defaultSize = target.getGrid() != null && target.getGrid().getPageSize() != null ? target.getGrid().getPageSize() : 50;
        int safeSize = Math.max(1, Math.min(size > 0 ? size : defaultSize, MAX_GRID_PAGE_SIZE));
        int safePage = Math.max(0, page);
        int from = Math.min(safePage * safeSize, allRows.size());
        int to = Math.min(from + safeSize, allRows.size());

        List<Map<String, Object>> records = new ArrayList<>();
        for (Map<String, Object> row : allRows.subList(from, to)) {
            Map<String, Object> keyMap = RelationshipResolver.extractRecordKeyMap(target.getRecordKey(), row);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("recordRef", referenceCodec.encode(keyMap));
            item.put("recordKey", keyMap);
            item.put("fields", maskRowForDisplay(target, row));
            records.add(item);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("sourceId", sourceId);
        resp.put("totalElements", allRows.size());
        resp.put("page", safePage);
        resp.put("pageSize", safeSize);
        resp.put("columns", target.getColumns());
        resp.put("records", records);
        resp.put("error", resolved.sourceErrors().get(sourceId));
        return resp;
    }

    public Map<String, Object> getRecordDetail(String journeyCode,
                                               String instanceRef,
                                               String sourceId,
                                               String recordRef,
                                               boolean includePayloads) {
        JourneyConfiguration config = configService.loadActive(journeyCode);
        SourceConfig src = findSource(config, sourceId);
        TableMetadata meta = metadataService.getTableMetadata(src.getTable().getConnection(), src.getTable().getSchema(), src.getTable().getName());
        Map<String, Object> keyMap = referenceCodec.decode(recordRef);

        DynamicQueryCompiler.CompiledQuery detailQuery = queryCompiler.compileRecordDetail(src, meta, keyMap, false);
        List<Map<String, Object>> rows = queryExecutor.execute(src.getTable().getConnection(), detailQuery, 1);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Record not found for source '" + sourceId + "'.");
        }

        Map<String, Object> row = rows.get(0);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("sourceId", sourceId);
        resp.put("recordKey", keyMap);
        resp.put("fields", maskRowForDisplay(src, row));

        if (includePayloads) {
            resp.put("payloads", loadPayloadsInternal(src, meta, keyMap));
        }
        return resp;
    }

    public Map<String, Object> getRecordPayloads(String journeyCode,
                                                 String instanceRef,
                                                 String sourceId,
                                                 String recordRef) {
        JourneyConfiguration config = configService.loadActive(journeyCode);
        SourceConfig src = findSource(config, sourceId);
        TableMetadata meta = metadataService.getTableMetadata(src.getTable().getConnection(), src.getTable().getSchema(), src.getTable().getName());
        Map<String, Object> keyMap = referenceCodec.decode(recordRef);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("sourceId", sourceId);
        resp.put("recordKey", keyMap);
        resp.put("payloads", loadPayloadsInternal(src, meta, keyMap));
        return resp;
    }

    private Map<String, Object> loadPayloadsInternal(SourceConfig src, TableMetadata meta, Map<String, Object> keyMap) {
        DynamicQueryCompiler.CompiledQuery payloadQuery = queryCompiler.compileRecordDetail(src, meta, keyMap, true);
        if (payloadQuery.sql() == null) {
            return Map.of();
        }
        List<Map<String, Object>> rows = queryExecutor.execute(src.getTable().getConnection(), payloadQuery, 1);
        if (rows.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> rawRow = rows.get(0);
        Map<String, Object> payloads = new LinkedHashMap<>();
        for (String colName : payloadQuery.selectedColumns()) {
            SourceConfig.ColumnConfig colCfg = findColumnConfig(src, colName);
            Object val = RelationshipResolver.getCaseInsensitive(rawRow, colName);
            DataMaskingService.PayloadFormatResult formatted = maskingService.formatAndMaskPayload(colCfg, val);
            Map<String, Object> pEntry = new LinkedHashMap<>();
            pEntry.put("label", colCfg != null && colCfg.getLabel() != null ? colCfg.getLabel() : colName);
            pEntry.put("content", formatted.text());
            pEntry.put("validJson", formatted.validJson());
            pEntry.put("masked", formatted.masked());
            payloads.put(colName, pEntry);
        }
        return payloads;
    }

    private Map<String, Object> fetchRootRow(SourceConfig root, Map<String, Object> rootKeyMap) {
        TableMetadata rootMeta = metadataService.getTableMetadata(root.getTable().getConnection(), root.getTable().getSchema(), root.getTable().getName());
        DynamicQueryCompiler.CompiledQuery compiled = queryCompiler.compileRecordDetail(root, rootMeta, rootKeyMap, false);
        List<Map<String, Object>> rows = queryExecutor.execute(root.getTable().getConnection(), compiled, 1);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Root journey record not found.");
        }
        return rows.get(0);
    }

    private Map<String, Object> maskRowForDisplay(SourceConfig src, Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (src.getColumns() != null && !src.getColumns().isEmpty()) {
            for (SourceConfig.ColumnConfig cc : src.getColumns()) {
                if (cc.isLoadOnExpand()) continue;
                Object val = RelationshipResolver.getCaseInsensitive(row, cc.getName());
                out.put(cc.getName(), maskingService.maskFieldValue(cc, val));
            }
            // Always preserve recordKey values even if not explicitly listed in columns
            for (String rk : src.getRecordKey()) {
                if (!out.containsKey(rk)) {
                    out.put(rk, RelationshipResolver.getCaseInsensitive(row, rk));
                }
            }
        } else {
            out.putAll(row);
        }
        return out;
    }

    private SourceConfig findSource(JourneyConfiguration config, String sourceId) {
        return config.getSources().stream()
                .filter(s -> s.getId().equals(sourceId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Source not found in journey: " + sourceId));
    }

    private SourceConfig.ColumnConfig findColumnConfig(SourceConfig src, String colName) {
        if (src.getColumns() == null) return null;
        return src.getColumns().stream()
                .filter(c -> c.getName().equalsIgnoreCase(colName))
                .findFirst()
                .orElse(null);
    }
}
