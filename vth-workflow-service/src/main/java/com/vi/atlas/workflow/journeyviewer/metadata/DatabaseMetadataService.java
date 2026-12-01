package com.vi.atlas.workflow.journeyviewer.metadata;

import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Discovers schemas, tables, columns, primary keys, unique indexes, and foreign keys
 * via JDBC {@link DatabaseMetaData} with a bounded in-memory cache.
 */
@Service
public class DatabaseMetadataService {

    private static final long CACHE_TTL_MS = 60_000L;

    private final DataSource defaultDataSource;
    private final Map<String, CachedEntry> tableCache = new ConcurrentHashMap<>();

    @Autowired
    public DatabaseMetadataService(DataSource defaultDataSource) {
        this.defaultDataSource = defaultDataSource;
    }

    public DataSource resolveDataSource(String connectionCode) {
        if (connectionCode == null || connectionCode.isBlank()
                || "DEFAULT".equalsIgnoreCase(connectionCode)
                || "CPOS".equalsIgnoreCase(connectionCode)
                || "WORKFLOW_DB".equalsIgnoreCase(connectionCode)) {
            return defaultDataSource;
        }
        throw new IllegalArgumentException("Unknown logical database connection: " + connectionCode);
    }

    public List<Map<String, String>> listConnections() {
        try (Connection conn = defaultDataSource.getConnection()) {
            DatabaseMetaData md = conn.getMetaData();
            return List.of(Map.of(
                    "code", "DEFAULT",
                    "label", "Primary Datasource (" + md.getDatabaseProductName() + ")",
                    "product", md.getDatabaseProductName(),
                    "version", md.getDatabaseProductVersion()
            ));
        } catch (SQLException ex) {
            return List.of(Map.of("code", "DEFAULT", "label", "Primary Datasource"));
        }
    }

    public List<String> listSchemas(String connectionCode) {
        DataSource ds = resolveDataSource(connectionCode);
        List<String> schemas = new ArrayList<>();
        try (Connection conn = ds.getConnection()) {
            DatabaseMetaData md = conn.getMetaData();
            try (ResultSet rs = md.getSchemas()) {
                while (rs.next()) {
                    String s = rs.getString("TABLE_SCHEM");
                    if (s != null && !isSystemSchema(s)) {
                        schemas.add(s);
                    }
                }
            }
            if (schemas.isEmpty() && conn.getSchema() != null) {
                schemas.add(conn.getSchema());
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to list database schemas: " + ex.getMessage(), ex);
        }
        Collections.sort(schemas);
        return schemas;
    }

    public List<Map<String, String>> listTables(String connectionCode, String schema) {
        DataSource ds = resolveDataSource(connectionCode);
        List<Map<String, String>> tables = new ArrayList<>();
        try (Connection conn = ds.getConnection()) {
            DatabaseMetaData md = conn.getMetaData();
            String resolvedSchema = resolveSchemaName(md, conn, schema);
            try (ResultSet rs = md.getTables(null, resolvedSchema, "%", new String[]{"TABLE", "VIEW"})) {
                while (rs.next()) {
                    String tableSchem = rs.getString("TABLE_SCHEM");
                    if (tableSchem != null && isSystemSchema(tableSchem)) continue;
                    String name = rs.getString("TABLE_NAME");
                    String type = rs.getString("TABLE_TYPE");
                    Map<String, String> row = new LinkedHashMap<>();
                    row.put("schema", tableSchem != null ? tableSchem : (resolvedSchema != null ? resolvedSchema : ""));
                    row.put("name", name);
                    row.put("type", type);
                    tables.add(row);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to list tables for schema '" + schema + "': " + ex.getMessage(), ex);
        }
        tables.sort(Comparator.comparing(m -> m.get("name")));
        return tables;
    }

    public TableMetadata getTableMetadata(String connectionCode, String schema, String tableName) {
        if (tableName == null || tableName.isBlank()) {
            throw new IllegalArgumentException("Table name is required.");
        }
        String cacheKey = (connectionCode == null ? "DEFAULT" : connectionCode.toUpperCase())
                + "|" + (schema == null ? "" : schema.toUpperCase())
                + "|" + tableName.toUpperCase();

        CachedEntry cached = tableCache.get(cacheKey);
        if (cached != null && (System.currentTimeMillis() - cached.loadedAt) < CACHE_TTL_MS) {
            return cached.metadata;
        }

        DataSource ds = resolveDataSource(connectionCode);
        try (Connection conn = ds.getConnection()) {
            DatabaseMetaData md = conn.getMetaData();
            String resolvedSchema = resolveSchemaName(md, conn, schema);
            String resolvedTable = resolveTableName(md, resolvedSchema, tableName.trim());
            if (resolvedTable == null) {
                throw new IllegalArgumentException("Table or view not found: "
                        + (schema != null && !schema.isBlank() ? schema + "." : "") + tableName);
            }

            TableMetadata meta = new TableMetadata();
            meta.setConnection(connectionCode == null || connectionCode.isBlank() ? "DEFAULT" : connectionCode);
            meta.setSchema(resolvedSchema);
            meta.setTableName(resolvedTable);

            // Table type
            try (ResultSet rs = md.getTables(null, resolvedSchema, resolvedTable, new String[]{"TABLE", "VIEW"})) {
                if (rs.next()) {
                    meta.setTableType(rs.getString("TABLE_TYPE"));
                    if (meta.getSchema() == null) {
                        meta.setSchema(rs.getString("TABLE_SCHEM"));
                    }
                }
            }

            // Primary keys
            Set<String> pkSet = new LinkedHashSet<>();
            try (ResultSet rs = md.getPrimaryKeys(null, resolvedSchema, resolvedTable)) {
                Map<Integer, String> orderedPk = new TreeMap<>();
                while (rs.next()) {
                    orderedPk.put(rs.getInt("KEY_SEQ"), rs.getString("COLUMN_NAME"));
                }
                pkSet.addAll(orderedPk.values());
            }
            meta.setPrimaryKeyColumns(new ArrayList<>(pkSet));

            // Columns
            List<TableMetadata.ColumnMetadata> cols = new ArrayList<>();
            try (ResultSet rs = md.getColumns(null, resolvedSchema, resolvedTable, "%")) {
                while (rs.next()) {
                    TableMetadata.ColumnMetadata col = new TableMetadata.ColumnMetadata();
                    col.setName(rs.getString("COLUMN_NAME"));
                    col.setDataType(rs.getString("TYPE_NAME"));
                    col.setJdbcType(rs.getInt("DATA_TYPE"));
                    col.setSize(rs.getInt("COLUMN_SIZE"));
                    col.setScale(rs.getInt("DECIMAL_DIGITS"));
                    col.setNullable(rs.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls);
                    col.setPrimaryKey(pkSet.stream().anyMatch(pk -> pk.equalsIgnoreCase(col.getName())));
                    cols.add(col);
                }
            }
            meta.setColumns(cols);

            // Unique indexes
            Map<String, Map<Integer, String>> uniqueIdxCols = new LinkedHashMap<>();
            try (ResultSet rs = md.getIndexInfo(null, resolvedSchema, resolvedTable, true, true)) {
                while (rs.next()) {
                    String idxName = rs.getString("INDEX_NAME");
                    String colName = rs.getString("COLUMN_NAME");
                    if (idxName != null && colName != null) {
                        uniqueIdxCols
                                .computeIfAbsent(idxName, k -> new TreeMap<>())
                                .put((int) rs.getShort("ORDINAL_POSITION"), colName);
                    }
                }
            } catch (SQLException ignored) {
                // Some views/drivers do not support getIndexInfo
            }
            List<List<String>> uniqueSets = new ArrayList<>();
            uniqueIdxCols.values().forEach(m -> uniqueSets.add(new ArrayList<>(m.values())));
            meta.setUniqueKeySets(uniqueSets);

            // Foreign keys
            List<TableMetadata.ForeignKeyMetadata> fks = new ArrayList<>();
            try (ResultSet rs = md.getImportedKeys(null, resolvedSchema, resolvedTable)) {
                while (rs.next()) {
                    TableMetadata.ForeignKeyMetadata fk = new TableMetadata.ForeignKeyMetadata();
                    fk.setConstraintName(rs.getString("FK_NAME"));
                    fk.setFkColumn(rs.getString("FKCOLUMN_NAME"));
                    fk.setPkSchema(rs.getString("PKTABLE_SCHEM"));
                    fk.setPkTable(rs.getString("PKTABLE_NAME"));
                    fk.setPkColumn(rs.getString("PKCOLUMN_NAME"));
                    fks.add(fk);
                }
            } catch (SQLException ignored) {
            }
            meta.setForeignKeys(fks);

            tableCache.put(cacheKey, new CachedEntry(meta, System.currentTimeMillis()));
            return meta;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to inspect table metadata for " + tableName + ": " + ex.getMessage(), ex);
        }
    }

    public void evictCache() {
        tableCache.clear();
    }

    private String resolveSchemaName(DatabaseMetaData md, Connection conn, String schema) throws SQLException {
        if (schema == null || schema.isBlank()) {
            return conn.getSchema();
        }
        try (ResultSet rs = md.getSchemas()) {
            while (rs.next()) {
                String s = rs.getString("TABLE_SCHEM");
                if (s != null && s.equalsIgnoreCase(schema.trim())) {
                    return s;
                }
            }
        }
        return schema.trim();
    }

    private String resolveTableName(DatabaseMetaData md, String schema, String tableName) throws SQLException {
        try (ResultSet rs = md.getTables(null, schema, "%", new String[]{"TABLE", "VIEW"})) {
            while (rs.next()) {
                String candidate = rs.getString("TABLE_NAME");
                if (candidate != null && candidate.equalsIgnoreCase(tableName)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private boolean isSystemSchema(String schema) {
        String upper = schema.toUpperCase(Locale.ROOT);
        return upper.equals("INFORMATION_SCHEMA")
                || upper.equals("PG_CATALOG")
                || upper.startsWith("SYS")
                || upper.equals("APEX_040000")
                || upper.equals("XDB")
                || upper.equals("MDSYS")
                || upper.equals("CTXSYS");
    }

    private record CachedEntry(TableMetadata metadata, long loadedAt) {}
}
