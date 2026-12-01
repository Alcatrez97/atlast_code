package com.vi.atlas.workflow.journeyviewer.metadata;

import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.metadata.model.RelationshipSuggestion;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.Types;
import java.util.*;

/**
 * Suggests candidate parent-child join relationships between configured sources
 * ordered by evidence strength: FK constraint -> Unique key match -> Name/type match.
 */
@Service
public class RelationshipSuggestionService {

    private static final Set<String> IGNORED_GENERIC_COLUMNS = Set.of(
            "CREATED_DATE", "CREATED_AT", "UPDATED_DATE", "UPDATED_AT",
            "CREATED_BY", "UPDATED_BY", "STATUS", "FORM_STATUS",
            "IS_ACTIVE", "IS_DELETED", "DELETED_DATE", "CIRCLE_ID",
            "ID", "DESCRIPTION", "NOTES", "REMARKS"
    );

    private final DatabaseMetadataService metadataService;

    @Autowired
    public RelationshipSuggestionService(DatabaseMetadataService metadataService) {
        this.metadataService = metadataService;
    }

    public List<RelationshipSuggestion> suggestRelationships(List<SourceConfig> sources, String rootSourceId) {
        if (sources == null || sources.size() < 2) {
            return List.of();
        }

        Map<String, TableMetadata> metaBySourceId = new LinkedHashMap<>();
        for (SourceConfig src : sources) {
            if (src.getId() == null || src.getTable() == null || src.getTable().getName() == null) continue;
            try {
                TableMetadata meta = metadataService.getTableMetadata(
                        src.getTable().getConnection(),
                        src.getTable().getSchema(),
                        src.getTable().getName()
                );
                metaBySourceId.put(src.getId(), meta);
            } catch (Exception ignored) {
                // Skip unresolvable tables during draft suggestion
            }
        }

        List<RelationshipSuggestion> suggestions = new ArrayList<>();
        Set<String> seenPairs = new HashSet<>();

        for (SourceConfig child : sources) {
            if (Objects.equals(child.getId(), rootSourceId)) continue;
            TableMetadata childMeta = metaBySourceId.get(child.getId());
            if (childMeta == null) continue;

            for (SourceConfig parent : sources) {
                if (Objects.equals(parent.getId(), child.getId())) continue;
                TableMetadata parentMeta = metaBySourceId.get(parent.getId());
                if (parentMeta == null) continue;

                // 1. Declared Foreign Key (child -> parent)
                for (TableMetadata.ForeignKeyMetadata fk : childMeta.getForeignKeys()) {
                    if (fk.getPkTable() != null && fk.getPkTable().equalsIgnoreCase(parentMeta.getTableName())) {
                        String key = parent.getId() + "->" + child.getId() + ":" + fk.getPkColumn() + "=" + fk.getFkColumn();
                        if (seenPairs.add(key)) {
                            RelationshipSuggestion s = new RelationshipSuggestion();
                            s.setParentSource(parent.getId());
                            s.setChildSource(child.getId());
                            s.setCardinality("ONE_TO_MANY");
                            SourceConfig.JoinConfig jc = new SourceConfig.JoinConfig();
                            jc.setParentColumn(fk.getPkColumn());
                            jc.setSourceColumn(fk.getFkColumn());
                            s.setJoin(List.of(jc));
                            s.setEvidenceType("FK_CONSTRAINT");
                            s.setConfidence("HIGH");
                            s.setReason("Declared foreign key constraint " + fk.getConstraintName());
                            suggestions.add(s);
                        }
                    }
                }

                // 2 & 3. Unique key match or matching identifier column name + compatible type
                for (TableMetadata.ColumnMetadata pCol : parentMeta.getColumns()) {
                    if (IGNORED_GENERIC_COLUMNS.contains(pCol.getName().toUpperCase(Locale.ROOT))) continue;

                    for (TableMetadata.ColumnMetadata cCol : childMeta.getColumns()) {
                        if (!pCol.getName().equalsIgnoreCase(cCol.getName())) continue;
                        if (!areTypesCompatible(pCol.getJdbcType(), cCol.getJdbcType())) continue;

                        String key = parent.getId() + "->" + child.getId() + ":" + pCol.getName() + "=" + cCol.getName();
                        if (!seenPairs.add(key)) continue;

                        boolean parentIsUnique = pCol.isPrimaryKey() || isSingleColumnUnique(parentMeta, pCol.getName());
                        RelationshipSuggestion s = new RelationshipSuggestion();
                        s.setParentSource(parent.getId());
                        s.setChildSource(child.getId());
                        s.setCardinality(isSingleColumnUnique(childMeta, cCol.getName()) ? "ONE_TO_ONE" : "ONE_TO_MANY");
                        SourceConfig.JoinConfig jc = new SourceConfig.JoinConfig();
                        jc.setParentColumn(pCol.getName());
                        jc.setSourceColumn(cCol.getName());
                        s.setJoin(List.of(jc));

                        if (parentIsUnique) {
                            s.setEvidenceType("UNIQUE_KEY_MATCH");
                            s.setConfidence("HIGH");
                            s.setReason("Parent column " + pCol.getName() + " is a primary/unique key with matching child column");
                        } else {
                            s.setEvidenceType("NAME_TYPE_MATCH");
                            s.setConfidence("MEDIUM");
                            s.setReason("Matching column name " + pCol.getName() + " and compatible type (" + pCol.getDataType() + ")");
                        }
                        suggestions.add(s);
                    }
                }
            }
        }

        // Prioritize rootSource parents and higher confidence
        suggestions.sort(Comparator
                .comparing((RelationshipSuggestion s) -> "HIGH".equals(s.getConfidence()) ? 0 : 1)
                .thenComparing(s -> Objects.equals(s.getParentSource(), rootSourceId) ? 0 : 1)
                .thenComparing(RelationshipSuggestion::getChildSource));
        return suggestions;
    }

    public static boolean areTypesCompatible(int jdbcTypeA, int jdbcTypeB) {
        return typeFamily(jdbcTypeA).equals(typeFamily(jdbcTypeB));
    }

    private static String typeFamily(int jdbcType) {
        return switch (jdbcType) {
            case Types.VARCHAR, Types.NVARCHAR, Types.CHAR, Types.NCHAR, Types.LONGVARCHAR, Types.CLOB, Types.NCLOB -> "STRING";
            case Types.BIGINT, Types.INTEGER, Types.SMALLINT, Types.TINYINT, Types.NUMERIC, Types.DECIMAL, Types.DOUBLE, Types.FLOAT, Types.REAL -> "NUMBER";
            case Types.DATE, Types.TIME, Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> "TEMPORAL";
            case Types.BOOLEAN, Types.BIT -> "BOOLEAN";
            default -> "OTHER_" + jdbcType;
        };
    }

    private boolean isSingleColumnUnique(TableMetadata meta, String colName) {
        if (meta.getPrimaryKeyColumns().size() == 1 && meta.getPrimaryKeyColumns().get(0).equalsIgnoreCase(colName)) {
            return true;
        }
        return meta.getUniqueKeySets().stream()
                .anyMatch(set -> set.size() == 1 && set.get(0).equalsIgnoreCase(colName));
    }
}
