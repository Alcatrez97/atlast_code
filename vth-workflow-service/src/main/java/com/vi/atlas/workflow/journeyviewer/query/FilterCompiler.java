package com.vi.atlas.workflow.journeyviewer.query;

import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Compiles structured {@code BUILDER} filter trees and validated {@code SQL_PREDICATE}
 * expressions into parameterized SQL predicates + bind maps.
 */
@Component
public class FilterCompiler {

    public record CompiledFilter(String predicateSql, Map<String, Object> bindValues) {
        public boolean isEmpty() {
            return predicateSql == null || predicateSql.isBlank();
        }
    }

    private final SqlPredicateValidator sqlPredicateValidator;

    @Autowired
    public FilterCompiler(SqlPredicateValidator sqlPredicateValidator) {
        this.sqlPredicateValidator = sqlPredicateValidator;
    }

    public CompiledFilter compile(SourceConfig.FilterConfig filter,
                                  TableMetadata sourceMeta,
                                  Map<String, Object> rootRow,
                                  Map<String, Object> parentRow,
                                  Object searchValue) {
        if (filter == null) {
            return new CompiledFilter("", Map.of());
        }

        String mode = filter.getMode() != null ? filter.getMode().trim().toUpperCase(Locale.ROOT) : "BUILDER";
        if ("SQL_PREDICATE".equals(mode)) {
            return compileSqlPredicate(filter, sourceMeta, rootRow, parentRow, searchValue);
        }
        if ("BUILDER".equals(mode)) {
            if (filter.getWhere() == null) {
                return new CompiledFilter("", Map.of());
            }
            Map<String, Object> binds = new LinkedHashMap<>();
            AtomicInteger seq = new AtomicInteger(0);
            String sql = compileBuilderNode(filter.getWhere(), sourceMeta, rootRow, parentRow, searchValue, binds, seq);
            return new CompiledFilter(sql, binds);
        }
        throw new IllegalArgumentException("Unsupported filter mode: " + filter.getMode());
    }

    private CompiledFilter compileSqlPredicate(SourceConfig.FilterConfig filter,
                                               TableMetadata sourceMeta,
                                               Map<String, Object> rootRow,
                                               Map<String, Object> parentRow,
                                               Object searchValue) {
        List<String> referenced = sqlPredicateValidator.validate(filter.getPredicate(), filter.getParameters(), sourceMeta);
        Map<String, Object> binds = new LinkedHashMap<>();
        if (filter.getParameters() != null) {
            for (String paramName : referenced) {
                SourceConfig.FilterParameterConfig paramCfg = filter.getParameters().get(paramName);
                binds.put(paramName, resolveParameterValue(paramCfg, rootRow, parentRow, searchValue));
            }
        }
        return new CompiledFilter("(" + filter.getPredicate().trim() + ")", binds);
    }

    private String compileBuilderNode(SourceConfig.FilterNode node,
                                      TableMetadata sourceMeta,
                                      Map<String, Object> rootRow,
                                      Map<String, Object> parentRow,
                                      Object searchValue,
                                      Map<String, Object> binds,
                                      AtomicInteger seq) {
        if (node.getAnd() != null && !node.getAnd().isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (SourceConfig.FilterNode child : node.getAnd()) {
                String p = compileBuilderNode(child, sourceMeta, rootRow, parentRow, searchValue, binds, seq);
                if (!p.isBlank()) parts.add(p);
            }
            return parts.isEmpty() ? "" : "(" + String.join(" AND ", parts) + ")";
        }
        if (node.getOr() != null && !node.getOr().isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (SourceConfig.FilterNode child : node.getOr()) {
                String p = compileBuilderNode(child, sourceMeta, rootRow, parentRow, searchValue, binds, seq);
                if (!p.isBlank()) parts.add(p);
            }
            return parts.isEmpty() ? "" : "(" + String.join(" OR ", parts) + ")";
        }
        if (node.getNot() != null) {
            String inner = compileBuilderNode(node.getNot(), sourceMeta, rootRow, parentRow, searchValue, binds, seq);
            return inner.isBlank() ? "" : "(NOT " + inner + ")";
        }

        if (node.getField() == null || node.getOperator() == null) {
            throw new IllegalArgumentException("Filter condition requires both 'field' and 'operator'.");
        }
        String col = "s." + IdentifierValidator.requireValidColumn(sourceMeta, node.getField());
        String op = node.getOperator().trim().toUpperCase(Locale.ROOT);

        return switch (op) {
            case "IS_NULL" -> col + " IS NULL";
            case "IS_NOT_NULL" -> col + " IS NOT NULL";
            case "EQUALS" -> col + " = :" + bind(binds, seq, coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue)));
            case "NOT_EQUALS" -> col + " <> :" + bind(binds, seq, coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue)));
            case "GREATER_THAN" -> col + " > :" + bind(binds, seq, coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue)));
            case "GREATER_OR_EQUAL" -> col + " >= :" + bind(binds, seq, coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue)));
            case "LESS_THAN" -> col + " < :" + bind(binds, seq, coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue)));
            case "LESS_OR_EQUAL" -> col + " <= :" + bind(binds, seq, coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue)));
            case "LIKE" -> col + " LIKE :" + bind(binds, seq, resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue));
            case "STARTS_WITH" -> {
                Object val = resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue);
                String escaped = escapeLike(val != null ? String.valueOf(val) : "") + "%";
                yield col + " LIKE :" + bind(binds, seq, escaped) + " ESCAPE '\\'";
            }
            case "ENDS_WITH" -> {
                Object val = resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue);
                String escaped = "%" + escapeLike(val != null ? String.valueOf(val) : "");
                yield col + " LIKE :" + bind(binds, seq, escaped) + " ESCAPE '\\'";
            }
            case "CONTAINS" -> {
                Object val = resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue);
                String escaped = "%" + escapeLike(val != null ? String.valueOf(val) : "") + "%";
                yield col + " LIKE :" + bind(binds, seq, escaped) + " ESCAPE '\\'";
            }
            case "IN", "NOT_IN" -> {
                Object val = resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue);
                if (!(val instanceof Collection<?> list) || list.isEmpty()) {
                    throw new IllegalArgumentException("Operator " + op + " requires a non-empty list value.");
                }
                if (list.size() > 500) {
                    throw new IllegalArgumentException("Operator " + op + " exceeds maximum list size of 500.");
                }
                String param = bind(binds, seq, new ArrayList<>(list));
                yield col + ("IN".equals(op) ? " IN (:" : " NOT IN (:") + param + ")";
            }
            case "BETWEEN" -> {
                Object v1 = coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValue(), rootRow, parentRow, searchValue));
                Object v2 = coerceValueForColumn(sourceMeta, node.getField(), resolveParameterValue(node.getValueTo(), rootRow, parentRow, searchValue));
                String p1 = bind(binds, seq, v1);
                String p2 = bind(binds, seq, v2);
                yield col + " BETWEEN :" + p1 + " AND :" + p2;
            }
            default -> throw new IllegalArgumentException("Unsupported filter operator: " + op);
        };
    }

    private Object resolveParameterValue(SourceConfig.FilterParameterConfig cfg,
                                         Map<String, Object> rootRow,
                                         Map<String, Object> parentRow,
                                         Object searchValue) {
        if (cfg == null) {
            return null;
        }
        String kind = cfg.getKind() != null ? cfg.getKind().trim().toUpperCase(Locale.ROOT) : "CONSTANT";
        return switch (kind) {
            case "CONSTANT" -> cfg.getValue();
            case "ROOT_COLUMN" -> getCaseInsensitive(rootRow, cfg.getColumn());
            case "PARENT_COLUMN" -> getCaseInsensitive(parentRow, cfg.getColumn());
            case "SEARCH_VALUE" -> searchValue;
            default -> throw new IllegalArgumentException("Unsupported filter parameter kind: " + cfg.getKind());
        };
    }

    private Object getCaseInsensitive(Map<String, Object> row, String col) {
        if (row == null || col == null) return null;
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (e.getKey().equalsIgnoreCase(col)) {
                return e.getValue();
            }
        }
        return null;
    }

    private String bind(Map<String, Object> binds, AtomicInteger seq, Object value) {
        String name = "jv_f_" + seq.getAndIncrement();
        binds.put(name, value);
        return name;
    }

    public static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                  .replace("%", "\\%")
                  .replace("_", "\\_");
    }

    public static Object coerceValueForColumn(TableMetadata meta, String columnName, Object value) {
        if (value == null || meta == null || columnName == null) {
            return value;
        }
        if (!(value instanceof String str)) {
            return value;
        }
        var colOpt = meta.findColumn(columnName);
        if (colOpt.isEmpty()) {
            return value;
        }
        int jdbcType = colOpt.get().getJdbcType();
        String trimmed = str.trim();
        return switch (jdbcType) {
            case java.sql.Types.BIGINT, java.sql.Types.INTEGER, java.sql.Types.SMALLINT, java.sql.Types.TINYINT -> {
                if (trimmed.isEmpty()) {
                    throw new IllegalArgumentException("Numeric column '" + columnName + "' requires a non-empty integer value.");
                }
                try {
                    yield Long.parseLong(trimmed);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid integer value '" + trimmed + "' for column '" + columnName + "'.");
                }
            }
            case java.sql.Types.NUMERIC, java.sql.Types.DECIMAL, java.sql.Types.DOUBLE, java.sql.Types.FLOAT, java.sql.Types.REAL -> {
                if (trimmed.isEmpty()) {
                    throw new IllegalArgumentException("Numeric column '" + columnName + "' requires a non-empty decimal value.");
                }
                try {
                    yield new java.math.BigDecimal(trimmed);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid numeric value '" + trimmed + "' for column '" + columnName + "'.");
                }
            }
            case java.sql.Types.BOOLEAN, java.sql.Types.BIT -> Boolean.parseBoolean(trimmed);
            default -> value;
        };
    }
}
