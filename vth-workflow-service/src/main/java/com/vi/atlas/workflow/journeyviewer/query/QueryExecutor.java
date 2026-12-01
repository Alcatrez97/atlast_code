package com.vi.atlas.workflow.journeyviewer.query;

import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Clob;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Executes compiled parameterized queries with bounded row limits and timeouts.
 */
@Component
public class QueryExecutor {

    private static final int DEFAULT_QUERY_TIMEOUT_SECONDS = 15;

    private final DatabaseMetadataService metadataService;

    @Autowired
    public QueryExecutor(DatabaseMetadataService metadataService) {
        this.metadataService = metadataService;
    }

    public List<Map<String, Object>> execute(String connectionCode, DynamicQueryCompiler.CompiledQuery compiled, int maxRows) {
        if (compiled == null || compiled.sql() == null || compiled.sql().isBlank()) {
            return List.of();
        }
        DataSource ds = metadataService.resolveDataSource(connectionCode);
        NamedParameterJdbcTemplate jdbc = new NamedParameterJdbcTemplate(ds);
        jdbc.getJdbcTemplate().setQueryTimeout(DEFAULT_QUERY_TIMEOUT_SECONDS);
        jdbc.getJdbcTemplate().setMaxRows(Math.max(1, maxRows));

        List<Map<String, Object>> raw = jdbc.queryForList(compiled.sql(), compiled.bindValues());
        List<Map<String, Object>> normalized = new ArrayList<>(raw.size());
        for (Map<String, Object> row : raw) {
            Map<String, Object> clean = new LinkedHashMap<>();
            row.forEach((k, v) -> clean.put(k, normalizeJdbcValue(v)));
            normalized.add(clean);
        }
        return normalized;
    }

    private Object normalizeJdbcValue(Object v) {
        if (v == null) return null;
        if (v instanceof Clob clob) {
            try {
                long len = clob.length();
                if (len == 0) return "";
                int readLen = (int) Math.min(len, 1_048_576L); // 1 MB safety cap
                String text = clob.getSubString(1, readLen);
                return len > readLen ? text + "\n...[TRUNCATED]" : text;
            } catch (SQLException ex) {
                return "[CLOB_READ_ERROR]";
            }
        }
        if (v instanceof Timestamp ts) {
            return ts.toInstant().toString();
        }
        if (v instanceof OffsetDateTime odt) {
            return odt.toInstant().toString();
        }
        if (v instanceof Instant inst) {
            return inst.toString();
        }
        return v;
    }
}
