package com.vi.atlas.workflow.journeyviewer.query;

import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates restricted {@code SQL_PREDICATE} expressions against an allowlist of
 * boolean operators, scalar functions, declared named binds, and discovered table columns.
 */
@Component
public class SqlPredicateValidator {

    private static final Set<String> FORBIDDEN_KEYWORDS = Set.of(
            "SELECT", "FROM", "JOIN", "UNION", "INTERSECT", "MINUS", "EXCEPT",
            "INSERT", "UPDATE", "DELETE", "MERGE", "UPSERT", "REPLACE",
            "CREATE", "ALTER", "DROP", "TRUNCATE", "GRANT", "REVOKE",
            "BEGIN", "DECLARE", "EXEC", "EXECUTE", "CALL", "COMMIT", "ROLLBACK",
            "INTO", "HAVING", "GROUP", "ORDER", "LIMIT", "OFFSET", "FETCH", "EXISTS"
    );

    private static final Set<String> ALLOWED_FUNCTIONS = Set.of(
            "NVL", "COALESCE", "TRIM", "LTRIM", "RTRIM", "UPPER", "LOWER",
            "LENGTH", "SUBSTR", "TO_CHAR", "TO_DATE", "TO_TIMESTAMP"
    );

    private static final Set<String> SQL_BOOLEAN_KEYWORDS = Set.of(
            "AND", "OR", "NOT", "IS", "NULL", "IN", "BETWEEN", "LIKE", "TRUE", "FALSE"
    );

    private static final Pattern NAMED_PARAM_PATTERN = Pattern.compile(":([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern IDENTIFIER_PATTERN = Pattern.compile("\\b([A-Za-z_][A-Za-z0-9_$#]*)\\b");
    private static final Pattern FUNCTION_CALL_PATTERN = Pattern.compile("\\b([A-Za-z_][A-Za-z0-9_]*)\\s*\\(");

    public List<String> validate(String predicate,
                                 Map<String, SourceConfig.FilterParameterConfig> parameters,
                                 TableMetadata sourceMeta) {
        if (predicate == null || predicate.isBlank()) {
            throw new IllegalArgumentException("SQL_PREDICATE requires a non-blank predicate expression.");
        }
        if (predicate.contains(";") || predicate.contains("--") || predicate.contains("/*") || predicate.contains("*/")) {
            throw new IllegalArgumentException("SQL_PREDICATE must not contain semicolons or SQL comments.");
        }

        String strippedLiterals = stripStringLiterals(predicate);
        String strippedParams = NAMED_PARAM_PATTERN.matcher(strippedLiterals).replaceAll(" ");

        // Check forbidden statement/clause keywords
        Matcher wordMatcher = IDENTIFIER_PATTERN.matcher(strippedParams);
        while (wordMatcher.find()) {
            String token = wordMatcher.group(1).toUpperCase(Locale.ROOT);
            if (FORBIDDEN_KEYWORDS.contains(token)) {
                throw new IllegalArgumentException("Forbidden SQL keyword in predicate: " + token);
            }
        }

        // Check function calls against allowlist
        Matcher fnMatcher = FUNCTION_CALL_PATTERN.matcher(strippedParams);
        Set<String> usedFunctions = new HashSet<>();
        while (fnMatcher.find()) {
            String fn = fnMatcher.group(1).toUpperCase(Locale.ROOT);
            if (!ALLOWED_FUNCTIONS.contains(fn)) {
                throw new IllegalArgumentException("Function '" + fn + "' is not in the SQL predicate allowlist.");
            }
            usedFunctions.add(fn);
        }

        // Validate every referenced column identifier against source metadata
        Matcher colMatcher = IDENTIFIER_PATTERN.matcher(strippedParams);
        while (colMatcher.find()) {
            String token = colMatcher.group(1);
            String upper = token.toUpperCase(Locale.ROOT);
            if (SQL_BOOLEAN_KEYWORDS.contains(upper) || ALLOWED_FUNCTIONS.contains(upper)) {
                continue;
            }
            if (sourceMeta != null && sourceMeta.findColumn(token).isEmpty()) {
                throw new IllegalArgumentException(
                        "Unknown column/identifier '" + token + "' in SQL_PREDICATE for table '" + sourceMeta.getTableName() + "'.");
            }
        }

        // Validate named bind parameters
        Set<String> declared = parameters != null ? parameters.keySet() : Set.of();
        List<String> referencedParams = new ArrayList<>();
        Matcher paramMatcher = NAMED_PARAM_PATTERN.matcher(strippedLiterals);
        while (paramMatcher.find()) {
            String paramName = paramMatcher.group(1);
            if (!declared.contains(paramName)) {
                throw new IllegalArgumentException("Undeclared named parameter ':" + paramName + "' in SQL_PREDICATE.");
            }
            if (!referencedParams.contains(paramName)) {
                referencedParams.add(paramName);
            }
        }
        return referencedParams;
    }

    private String stripStringLiterals(String sql) {
        return sql.replaceAll("'([^']|'')*'", " '' ");
    }
}
