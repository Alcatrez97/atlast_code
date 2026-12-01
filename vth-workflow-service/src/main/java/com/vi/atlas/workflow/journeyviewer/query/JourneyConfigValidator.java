package com.vi.atlas.workflow.journeyviewer.query;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import com.vi.atlas.workflow.journeyviewer.metadata.RelationshipSuggestionService;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Validates a {@link JourneyConfiguration} against structural rules and live database metadata.
 */
@Component
public class JourneyConfigValidator {

    private static final int SUPPORTED_SCHEMA_VERSION = 1;
    private static final int MAX_PAGE_SIZE = 200;

    private final DatabaseMetadataService metadataService;
    private final FilterCompiler filterCompiler;

    @Autowired
    public JourneyConfigValidator(DatabaseMetadataService metadataService, FilterCompiler filterCompiler) {
        this.metadataService = metadataService;
        this.filterCompiler = filterCompiler;
    }

    public List<String> validate(JourneyConfiguration config) {
        List<String> errors = new ArrayList<>();
        if (config == null) {
            return List.of("Journey configuration must not be null.");
        }
        if (config.getSchemaVersion() == null || config.getSchemaVersion() != SUPPORTED_SCHEMA_VERSION) {
            errors.add("Unsupported schemaVersion: " + config.getSchemaVersion() + " (expected " + SUPPORTED_SCHEMA_VERSION + ").");
        }
        if (isBlank(config.getJourneyCode())) {
            errors.add("journeyCode is required.");
        }
        if (isBlank(config.getJourneyName())) {
            errors.add("journeyName is required.");
        }
        if (isBlank(config.getRootSource())) {
            errors.add("rootSource is required.");
        }
        if (config.getSources() == null || config.getSources().isEmpty()) {
            errors.add("At least one source must be configured.");
            return errors;
        }

        // 1. Source uniqueness & table metadata discovery
        Map<String, SourceConfig> sourceById = new LinkedHashMap<>();
        Map<String, TableMetadata> metaById = new LinkedHashMap<>();

        for (SourceConfig src : config.getSources()) {
            if (isBlank(src.getId())) {
                errors.add("Every source must have a non-blank id.");
                continue;
            }
            if (sourceById.containsKey(src.getId())) {
                errors.add("Duplicate source id: " + src.getId());
                continue;
            }
            sourceById.put(src.getId(), src);

            if (src.getTable() == null || isBlank(src.getTable().getName())) {
                errors.add("Source '" + src.getId() + "' is missing table.name.");
                continue;
            }
            try {
                TableMetadata meta = metadataService.getTableMetadata(
                        src.getTable().getConnection(),
                        src.getTable().getSchema(),
                        src.getTable().getName()
                );
                metaById.put(src.getId(), meta);
            } catch (Exception ex) {
                errors.add("Source '" + src.getId() + "' table error: " + ex.getMessage());
            }
        }

        SourceConfig root = sourceById.get(config.getRootSource());
        if (root == null) {
            errors.add("rootSource '" + config.getRootSource() + "' does not match any configured source.");
        } else if (root.getRelationship() != null && !isBlank(root.getRelationship().getParentSource())) {
            errors.add("Root source '" + root.getId() + "' must not define a parent relationship.");
        }

        // 2. Graph reachability & cycle check
        if (root != null) {
            validateGraphReachabilityAndCycles(sourceById, root.getId(), errors);
        }

        // 3. Root search fields
        TableMetadata rootMeta = root != null ? metaById.get(root.getId()) : null;
        if (config.getSearch() == null || config.getSearch().getFields() == null || config.getSearch().getFields().isEmpty()) {
            errors.add("At least one root search field must be configured.");
        } else if (rootMeta != null) {
            for (JourneyConfiguration.SearchFieldConfig sf : config.getSearch().getFields()) {
                if (isBlank(sf.getColumn())) {
                    errors.add("Search field column must not be blank.");
                } else if (rootMeta.findColumn(sf.getColumn()).isEmpty()) {
                    errors.add("Search field '" + sf.getColumn() + "' does not exist on root source '" + root.getId() + "'.");
                }
            }
        }

        // 4. Per-source keys, relationships, filters, timeline, grid, columns
        for (SourceConfig src : config.getSources()) {
            TableMetadata meta = metaById.get(src.getId());
            if (meta == null) continue;

            if (src.getRecordKey() == null || src.getRecordKey().isEmpty()) {
                errors.add("Source '" + src.getId() + "' must define at least one recordKey column.");
            } else {
                for (String rk : src.getRecordKey()) {
                    if (meta.findColumn(rk).isEmpty()) {
                        errors.add("Source '" + src.getId() + "' recordKey column '" + rk + "' not found in table.");
                    }
                }
            }

            if (!Objects.equals(src.getId(), config.getRootSource())) {
                if (src.getRelationship() == null || isBlank(src.getRelationship().getParentSource())) {
                    errors.add("Non-root source '" + src.getId() + "' must define a parentSource relationship.");
                } else {
                    String parentId = src.getRelationship().getParentSource();
                    TableMetadata parentMeta = metaById.get(parentId);
                    if (src.getRelationship().getJoin() == null || src.getRelationship().getJoin().isEmpty()) {
                        errors.add("Source '" + src.getId() + "' relationship must define at least one join column pair.");
                    } else if (parentMeta != null) {
                        for (SourceConfig.JoinConfig jc : src.getRelationship().getJoin()) {
                            var pCol = parentMeta.findColumn(jc.getParentColumn());
                            var cCol = meta.findColumn(jc.getSourceColumn());
                            if (pCol.isEmpty()) {
                                errors.add("Source '" + src.getId() + "' join parentColumn '" + jc.getParentColumn()
                                        + "' not found on parent '" + parentId + "'.");
                            }
                            if (cCol.isEmpty()) {
                                errors.add("Source '" + src.getId() + "' join sourceColumn '" + jc.getSourceColumn()
                                        + "' not found on table '" + meta.getTableName() + "'.");
                            }
                            if (pCol.isPresent() && cCol.isPresent()
                                    && !RelationshipSuggestionService.areTypesCompatible(pCol.get().getJdbcType(), cCol.get().getJdbcType())) {
                                errors.add("Source '" + src.getId() + "' join type mismatch: "
                                        + pCol.get().getName() + " (" + pCol.get().getDataType() + ") vs "
                                        + cCol.get().getName() + " (" + cCol.get().getDataType() + ").");
                            }
                        }
                    }
                }
            }

            if (src.getFilter() != null) {
                try {
                    filterCompiler.compile(src.getFilter(), meta, Map.of(), Map.of(), null);
                } catch (Exception ex) {
                    errors.add("Source '" + src.getId() + "' filter invalid: " + ex.getMessage());
                }
            }

            if (src.getTimeline() != null && src.getTimeline().isEnabled()) {
                if (!isBlank(src.getTimeline().getTimestampColumn()) && meta.findColumn(src.getTimeline().getTimestampColumn()).isEmpty()) {
                    errors.add("Source '" + src.getId() + "' timeline timestampColumn '" + src.getTimeline().getTimestampColumn() + "' not found.");
                }
                if (!isBlank(src.getTimeline().getStatusColumn()) && meta.findColumn(src.getTimeline().getStatusColumn()).isEmpty()) {
                    errors.add("Source '" + src.getId() + "' timeline statusColumn '" + src.getTimeline().getStatusColumn() + "' not found.");
                }
            }

            if (src.getGrid() != null && src.getGrid().isEnabled()) {
                if (src.getGrid().getPageSize() != null && (src.getGrid().getPageSize() < 1 || src.getGrid().getPageSize() > MAX_PAGE_SIZE)) {
                    errors.add("Source '" + src.getId() + "' grid pageSize must be between 1 and " + MAX_PAGE_SIZE + ".");
                }
                if (src.getGrid().getDefaultSort() != null && !isBlank(src.getGrid().getDefaultSort().getColumn())) {
                    if (meta.findColumn(src.getGrid().getDefaultSort().getColumn()).isEmpty()) {
                        errors.add("Source '" + src.getId() + "' grid defaultSort column '" + src.getGrid().getDefaultSort().getColumn() + "' not found.");
                    }
                }
            }

            if (src.getColumns() != null) {
                for (SourceConfig.ColumnConfig col : src.getColumns()) {
                    if (isBlank(col.getName()) || meta.findColumn(col.getName()).isEmpty()) {
                        errors.add("Source '" + src.getId() + "' configured column '" + col.getName() + "' not found.");
                    }
                }
            }
        }

        return errors;
    }

    private void validateGraphReachabilityAndCycles(Map<String, SourceConfig> sourceById, String rootId, List<String> errors) {
        Map<String, List<String>> childrenByParent = new HashMap<>();
        for (SourceConfig src : sourceById.values()) {
            if (Objects.equals(src.getId(), rootId)) continue;
            if (src.getRelationship() != null && !isBlank(src.getRelationship().getParentSource())) {
                String parent = src.getRelationship().getParentSource();
                if (!sourceById.containsKey(parent)) {
                    errors.add("Source '" + src.getId() + "' references unknown parentSource '" + parent + "'.");
                } else {
                    childrenByParent.computeIfAbsent(parent, k -> new ArrayList<>()).add(src.getId());
                }
            }
        }

        Set<String> visited = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootId);
        visited.add(rootId);

        while (!queue.isEmpty()) {
            String curr = queue.poll();
            for (String child : childrenByParent.getOrDefault(curr, List.of())) {
                if (!visited.add(child)) {
                    errors.add("Cycle detected in source relationships involving '" + child + "'.");
                } else {
                    queue.add(child);
                }
            }
        }

        for (String id : sourceById.keySet()) {
            if (!visited.contains(id)) {
                errors.add("Source '" + id + "' is not reachable from rootSource '" + rootId + "'.");
            }
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
