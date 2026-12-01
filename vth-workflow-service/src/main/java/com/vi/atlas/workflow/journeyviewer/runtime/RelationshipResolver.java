package com.vi.atlas.workflow.journeyviewer.runtime;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import com.vi.atlas.workflow.journeyviewer.query.DynamicQueryCompiler;
import com.vi.atlas.workflow.journeyviewer.query.QueryExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Traverses configured parent-child relationships in bounded batches from the root record,
 * deduplicating each source by its configured {@code recordKey}.
 */
@Service
public class RelationshipResolver {

    private static final Logger log = LoggerFactory.getLogger(RelationshipResolver.class);

    private static final int BATCH_SIZE = 200;
    private static final int MAX_ROWS_PER_SOURCE = 500;
    private static final int MAX_DEPTH = 8;

    private final DatabaseMetadataService metadataService;
    private final DynamicQueryCompiler queryCompiler;
    private final QueryExecutor queryExecutor;

    @Autowired
    public RelationshipResolver(DatabaseMetadataService metadataService,
                                DynamicQueryCompiler queryCompiler,
                                QueryExecutor queryExecutor) {
        this.metadataService = metadataService;
        this.queryCompiler = queryCompiler;
        this.queryExecutor = queryExecutor;
    }

    public ResolvedJourney resolve(JourneyConfiguration config, Map<String, Object> rootRow) {
        Map<String, List<Map<String, Object>>> rowsBySource = new LinkedHashMap<>();
        Map<String, String> sourceErrors = new LinkedHashMap<>();
        boolean partialResults = false;

        Map<String, SourceConfig> sourceById = new LinkedHashMap<>();
        Map<String, List<SourceConfig>> childrenByParent = new HashMap<>();
        for (SourceConfig src : config.getSources()) {
            sourceById.put(src.getId(), src);
            if (!Objects.equals(src.getId(), config.getRootSource())
                    && src.getRelationship() != null
                    && src.getRelationship().getParentSource() != null) {
                childrenByParent.computeIfAbsent(src.getRelationship().getParentSource(), k -> new ArrayList<>()).add(src);
            }
        }

        rowsBySource.put(config.getRootSource(), List.of(rootRow));

        // BFS traversal by depth
        Deque<DepthEntry> queue = new ArrayDeque<>();
        for (SourceConfig child : childrenByParent.getOrDefault(config.getRootSource(), List.of())) {
            queue.add(new DepthEntry(child, 1));
        }

        while (!queue.isEmpty()) {
            DepthEntry entry = queue.poll();
            SourceConfig child = entry.source();
            if (entry.depth() > MAX_DEPTH) {
                sourceErrors.put(child.getId(), "Max traversal depth (" + MAX_DEPTH + ") exceeded.");
                partialResults = true;
                continue;
            }

            String parentId = child.getRelationship().getParentSource();
            List<Map<String, Object>> parentRows = rowsBySource.getOrDefault(parentId, List.of());
            if (parentRows.isEmpty()) {
                rowsBySource.put(child.getId(), List.of());
                continue;
            }

            try {
                TableMetadata childMeta = metadataService.getTableMetadata(
                        child.getTable().getConnection(),
                        child.getTable().getSchema(),
                        child.getTable().getName()
                );

                Map<String, Map<String, Object>> deduped = new LinkedHashMap<>();
                for (int start = 0; start < parentRows.size(); start += BATCH_SIZE) {
                    if (deduped.size() >= MAX_ROWS_PER_SOURCE) {
                        partialResults = true;
                        break;
                    }
                    List<Map<String, Object>> batch = parentRows.subList(start, Math.min(start + BATCH_SIZE, parentRows.size()));
                    DynamicQueryCompiler.CompiledQuery compiled = queryCompiler.compileBatchChildFetch(child, childMeta, batch, rootRow);
                    int remaining = MAX_ROWS_PER_SOURCE - deduped.size();
                    List<Map<String, Object>> fetched = queryExecutor.execute(child.getTable().getConnection(), compiled, remaining);
                    for (Map<String, Object> row : fetched) {
                        String key = buildCompositeKeyString(child.getRecordKey(), row);
                        deduped.putIfAbsent(key, row);
                    }
                }
                rowsBySource.put(child.getId(), new ArrayList<>(deduped.values()));

                for (SourceConfig grandChild : childrenByParent.getOrDefault(child.getId(), List.of())) {
                    queue.add(new DepthEntry(grandChild, entry.depth() + 1));
                }
            } catch (Exception ex) {
                log.warn("Journey '{}' failed fetching source '{}': {}", config.getJourneyCode(), child.getId(), ex.getMessage());
                rowsBySource.put(child.getId(), List.of());
                sourceErrors.put(child.getId(), "Source temporarily unavailable");
                partialResults = true;
            }
        }

        return new ResolvedJourney(rowsBySource, sourceErrors, partialResults);
    }

    public static String buildCompositeKeyString(List<String> recordKeyCols, Map<String, Object> row) {
        if (recordKeyCols == null || recordKeyCols.isEmpty()) {
            return String.valueOf(row.hashCode());
        }
        List<String> parts = new ArrayList<>(recordKeyCols.size());
        for (String col : recordKeyCols) {
            parts.add(col + "=" + getCaseInsensitive(row, col));
        }
        return String.join("|", parts);
    }

    public static Map<String, Object> extractRecordKeyMap(List<String> recordKeyCols, Map<String, Object> row) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (recordKeyCols != null) {
            for (String col : recordKeyCols) {
                map.put(col, getCaseInsensitive(row, col));
            }
        }
        return map;
    }

    public static Object getCaseInsensitive(Map<String, Object> row, String col) {
        if (row == null || col == null) return null;
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (e.getKey().equalsIgnoreCase(col)) return e.getValue();
        }
        return null;
    }

    private record DepthEntry(SourceConfig source, int depth) {}

    public record ResolvedJourney(
            Map<String, List<Map<String, Object>>> rowsBySource,
            Map<String, String> sourceErrors,
            boolean partialResults
    ) {}
}
