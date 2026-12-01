package com.vi.atlas.workflow.journeyviewer.query;

import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Compiles validated SQL queries with explicit column projections and named bind parameters.
 * Never executes {@code SELECT *} and never concatenates runtime/config values into SQL.
 */
@Component
public class DynamicQueryCompiler {

    public record CompiledQuery(String sql, Map<String, Object> bindValues, List<String> selectedColumns) {}

    private final FilterCompiler filterCompiler;

    @Autowired
    public DynamicQueryCompiler(FilterCompiler filterCompiler) {
        this.filterCompiler = filterCompiler;
    }

    public CompiledQuery compileRootSearch(SourceConfig root,
                                           TableMetadata meta,
                                           String searchColumn,
                                           String operator,
                                           Object searchValue,
                                           int maxResults) {
        List<String> cols = selectSummaryColumns(root, meta);
        String projection = buildProjection(cols);
        String table = IdentifierValidator.qualifyTable(meta);

        Map<String, Object> binds = new LinkedHashMap<>();
        String validatedSearchCol = IdentifierValidator.requireValidColumn(meta, searchColumn);
        String op = operator != null ? operator.trim().toUpperCase(Locale.ROOT) : "EQUALS";

        String searchPredicate = switch (op) {
            case "EQUALS" -> {
                binds.put("jv_search", FilterCompiler.coerceValueForColumn(meta, validatedSearchCol, searchValue));
                yield "s." + validatedSearchCol + " = :jv_search";
            }
            case "NOT_EQUALS" -> {
                binds.put("jv_search", FilterCompiler.coerceValueForColumn(meta, validatedSearchCol, searchValue));
                yield "s." + validatedSearchCol + " <> :jv_search";
            }
            case "STARTS_WITH" -> {
                binds.put("jv_search", FilterCompiler.escapeLike(String.valueOf(searchValue)) + "%");
                yield "s." + validatedSearchCol + " LIKE :jv_search ESCAPE '\\'";
            }
            case "CONTAINS" -> {
                binds.put("jv_search", "%" + FilterCompiler.escapeLike(String.valueOf(searchValue)) + "%");
                yield "s." + validatedSearchCol + " LIKE :jv_search ESCAPE '\\'";
            }
            case "GREATER_THAN" -> {
                binds.put("jv_search", FilterCompiler.coerceValueForColumn(meta, validatedSearchCol, searchValue));
                yield "s." + validatedSearchCol + " > :jv_search";
            }
            case "LESS_THAN" -> {
                binds.put("jv_search", FilterCompiler.coerceValueForColumn(meta, validatedSearchCol, searchValue));
                yield "s." + validatedSearchCol + " < :jv_search";
            }
            default -> throw new IllegalArgumentException("Unsupported search operator: " + operator);
        };

        FilterCompiler.CompiledFilter compiledFilter = filterCompiler.compile(root.getFilter(), meta, Map.of(), Map.of(), searchValue);
        binds.putAll(compiledFilter.bindValues());

        StringBuilder sql = new StringBuilder("SELECT ").append(projection)
                .append(" FROM ").append(table).append(" s WHERE ").append(searchPredicate);
        if (!compiledFilter.isEmpty()) {
            sql.append(" AND ").append(compiledFilter.predicateSql());
        }
        sql.append(buildOrderBy(root, meta, null, null));
        return new CompiledQuery(sql.toString(), binds, cols);
    }

    public CompiledQuery compileBatchChildFetch(SourceConfig child,
                                                TableMetadata meta,
                                                List<Map<String, Object>> parentRowsBatch,
                                                Map<String, Object> rootRow) {
        List<String> cols = selectSummaryColumns(child, meta);
        String projection = buildProjection(cols);
        String table = IdentifierValidator.qualifyTable(meta);

        List<SourceConfig.JoinConfig> joins = child.getRelationship().getJoin();
        Map<String, Object> binds = new LinkedHashMap<>();

        String joinPredicate;
        if (joins.size() == 1) {
            SourceConfig.JoinConfig jc = joins.get(0);
            String childCol = IdentifierValidator.requireValidColumn(meta, jc.getSourceColumn());
            List<Object> parentKeys = new ArrayList<>();
            for (Map<String, Object> pr : parentRowsBatch) {
                Object val = getCaseInsensitive(pr, jc.getParentColumn());
                if (val != null && !parentKeys.contains(val)) {
                    parentKeys.add(val);
                }
            }
            if (parentKeys.isEmpty()) {
                return new CompiledQuery(null, Map.of(), cols);
            }
            binds.put("jv_join_keys", parentKeys);
            joinPredicate = "s." + childCol + " IN (:jv_join_keys)";
        } else {
            // Composite equality join over bounded batch
            List<String> tuplePredicates = new ArrayList<>();
            int idx = 0;
            for (Map<String, Object> pr : parentRowsBatch) {
                List<String> eqParts = new ArrayList<>();
                boolean allNonNull = true;
                for (SourceConfig.JoinConfig jc : joins) {
                    Object val = getCaseInsensitive(pr, jc.getParentColumn());
                    if (val == null) {
                        allNonNull = false;
                        break;
                    }
                    String childCol = IdentifierValidator.requireValidColumn(meta, jc.getSourceColumn());
                    String paramName = "jv_jk_" + idx++;
                    binds.put(paramName, val);
                    eqParts.add("s." + childCol + " = :" + paramName);
                }
                if (allNonNull) {
                    tuplePredicates.add("(" + String.join(" AND ", eqParts) + ")");
                }
            }
            if (tuplePredicates.isEmpty()) {
                return new CompiledQuery(null, Map.of(), cols);
            }
            joinPredicate = "(" + String.join(" OR ", tuplePredicates) + ")";
        }

        Map<String, Object> sampleParent = parentRowsBatch.isEmpty() ? Map.of() : parentRowsBatch.get(0);
        FilterCompiler.CompiledFilter compiledFilter = filterCompiler.compile(child.getFilter(), meta, rootRow, sampleParent, null);
        binds.putAll(compiledFilter.bindValues());

        StringBuilder sql = new StringBuilder("SELECT ").append(projection)
                .append(" FROM ").append(table).append(" s WHERE ").append(joinPredicate);
        if (!compiledFilter.isEmpty()) {
            sql.append(" AND ").append(compiledFilter.predicateSql());
        }
        sql.append(buildOrderBy(child, meta, null, null));
        return new CompiledQuery(sql.toString(), binds, cols);
    }

    public CompiledQuery compileRecordDetail(SourceConfig source,
                                             TableMetadata meta,
                                             Map<String, Object> recordKeyValues,
                                             boolean payloadsOnly) {
        List<String> cols = payloadsOnly ? selectPayloadColumns(source, meta) : selectDetailColumns(source, meta, false);
        if (cols.isEmpty()) {
            return new CompiledQuery(null, Map.of(), cols);
        }
        String projection = buildProjection(cols);
        String table = IdentifierValidator.qualifyTable(meta);

        Map<String, Object> binds = new LinkedHashMap<>();
        List<String> keyPredicates = new ArrayList<>();
        int idx = 0;
        for (String keyCol : source.getRecordKey()) {
            String validKeyCol = IdentifierValidator.requireValidColumn(meta, keyCol);
            Object val = getCaseInsensitive(recordKeyValues, keyCol);
            if (val == null) {
                throw new IllegalArgumentException("Missing recordKey value for '" + keyCol + "'.");
            }
            String p = "jv_rk_" + idx++;
            binds.put(p, val);
            keyPredicates.add("s." + validKeyCol + " = :" + p);
        }

        String sql = "SELECT " + projection + " FROM " + table + " s WHERE " + String.join(" AND ", keyPredicates);
        return new CompiledQuery(sql, binds, cols);
    }

    public List<String> selectSummaryColumns(SourceConfig source, TableMetadata meta) {
        Set<String> cols = new LinkedHashSet<>();
        if (source.getRecordKey() != null) {
            source.getRecordKey().forEach(k -> cols.add(IdentifierValidator.requireValidColumn(meta, k)));
        }
        if (source.getRelationship() != null && source.getRelationship().getJoin() != null) {
            source.getRelationship().getJoin().forEach(j -> cols.add(IdentifierValidator.requireValidColumn(meta, j.getSourceColumn())));
        }
        if (source.getTimeline() != null) {
            if (source.getTimeline().getTimestampColumn() != null && !source.getTimeline().getTimestampColumn().isBlank()) {
                cols.add(IdentifierValidator.requireValidColumn(meta, source.getTimeline().getTimestampColumn()));
            }
            if (source.getTimeline().getStatusColumn() != null && !source.getTimeline().getStatusColumn().isBlank()) {
                cols.add(IdentifierValidator.requireValidColumn(meta, source.getTimeline().getStatusColumn()));
            }
        }
        if (source.getColumns() != null) {
            for (SourceConfig.ColumnConfig cc : source.getColumns()) {
                if (!cc.isLoadOnExpand() && (cc.isShowInGrid() || cc.isShowInTimeline() || cc.isShowInDetail())) {
                    cols.add(IdentifierValidator.requireValidColumn(meta, cc.getName()));
                }
            }
        }
        if (cols.isEmpty()) {
            meta.getColumns().stream()
                    .filter(c -> !isLargeLob(c.getDataType()))
                    .limit(12)
                    .forEach(c -> cols.add(c.getName()));
        }
        return new ArrayList<>(cols);
    }

    public List<String> selectDetailColumns(SourceConfig source, TableMetadata meta, boolean includeLoadOnExpand) {
        Set<String> cols = new LinkedHashSet<>(selectSummaryColumns(source, meta));
        if (source.getColumns() != null) {
            for (SourceConfig.ColumnConfig cc : source.getColumns()) {
                if (cc.isShowInDetail() && (includeLoadOnExpand || !cc.isLoadOnExpand())) {
                    cols.add(IdentifierValidator.requireValidColumn(meta, cc.getName()));
                }
            }
        }
        return new ArrayList<>(cols);
    }

    public List<String> selectPayloadColumns(SourceConfig source, TableMetadata meta) {
        Set<String> cols = new LinkedHashSet<>();
        if (source.getColumns() != null) {
            for (SourceConfig.ColumnConfig cc : source.getColumns()) {
                if (cc.isLoadOnExpand() || isLargeLob(cc.getDataType()) || "JSON".equalsIgnoreCase(cc.getRenderType())) {
                    cols.add(IdentifierValidator.requireValidColumn(meta, cc.getName()));
                }
            }
        }
        return new ArrayList<>(cols);
    }

    private String buildProjection(List<String> cols) {
        return cols.stream().map(c -> "s." + c).reduce((a, b) -> a + ", " + b).orElseThrow();
    }

    private String buildOrderBy(SourceConfig source, TableMetadata meta, String sortCol, String sortDir) {
        List<String> orderClauses = new ArrayList<>();
        String col = sortCol;
        String dir = sortDir;
        if ((col == null || col.isBlank()) && source.getGrid() != null && source.getGrid().getDefaultSort() != null) {
            col = source.getGrid().getDefaultSort().getColumn();
            dir = source.getGrid().getDefaultSort().getDirection();
        }
        if (col != null && !col.isBlank()) {
            String validCol = IdentifierValidator.requireValidColumn(meta, col);
            String validDir = "ASC".equalsIgnoreCase(dir) ? "ASC" : "DESC";
            orderClauses.add("s." + validCol + " " + validDir);
        }
        if (source.getRecordKey() != null) {
            for (String rk : source.getRecordKey()) {
                String validRk = IdentifierValidator.requireValidColumn(meta, rk);
                if (col == null || !validRk.equalsIgnoreCase(col)) {
                    orderClauses.add("s." + validRk + " ASC");
                }
            }
        }
        return orderClauses.isEmpty() ? "" : " ORDER BY " + String.join(", ", orderClauses);
    }

    private boolean isLargeLob(String dataType) {
        if (dataType == null) return false;
        String u = dataType.toUpperCase(Locale.ROOT);
        return u.contains("CLOB") || u.contains("BLOB") || u.contains("LONG");
    }

    private Object getCaseInsensitive(Map<String, Object> row, String key) {
        if (row == null || key == null) return null;
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) return e.getValue();
        }
        return null;
    }
}
