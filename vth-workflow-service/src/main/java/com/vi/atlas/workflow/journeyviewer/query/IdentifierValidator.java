package com.vi.atlas.workflow.journeyviewer.query;

import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import java.util.regex.Pattern;

public final class IdentifierValidator {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[A-Za-z_][A-Za-z0-9_$#]*$");

    private IdentifierValidator() {}

    public static String requireValidColumn(TableMetadata meta, String columnName) {
        if (columnName == null || columnName.isBlank()) {
            throw new IllegalArgumentException("Column name must not be blank.");
        }
        String trimmed = columnName.trim();
        if (!SAFE_IDENTIFIER.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Unsafe column identifier: " + columnName);
        }
        return meta.findColumn(trimmed)
                .map(TableMetadata.ColumnMetadata::getName)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Column '" + columnName + "' does not exist on table '" + meta.getTableName() + "'."));
    }

    public static String qualifyTable(TableMetadata meta) {
        String table = meta.getTableName();
        if (table == null || !SAFE_IDENTIFIER.matcher(table).matches()) {
            throw new IllegalArgumentException("Unsafe table identifier: " + table);
        }
        String schema = meta.getSchema();
        if (schema != null && !schema.isBlank()) {
            if (!SAFE_IDENTIFIER.matcher(schema).matches()) {
                throw new IllegalArgumentException("Unsafe schema identifier: " + schema);
            }
            return schema + "." + table;
        }
        return table;
    }
}
