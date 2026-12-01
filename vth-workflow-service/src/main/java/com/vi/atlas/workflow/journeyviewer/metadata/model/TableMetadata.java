package com.vi.atlas.workflow.journeyviewer.metadata.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class TableMetadata {
    private String connection;
    private String schema;
    private String tableName;
    private String tableType; // TABLE or VIEW
    private List<ColumnMetadata> columns = new ArrayList<>();
    private List<String> primaryKeyColumns = new ArrayList<>();
    private List<List<String>> uniqueKeySets = new ArrayList<>();
    private List<ForeignKeyMetadata> foreignKeys = new ArrayList<>();

    public Optional<ColumnMetadata> findColumn(String columnName) {
        if (columnName == null) return Optional.empty();
        return columns.stream()
                .filter(c -> c.getName().equalsIgnoreCase(columnName.trim()))
                .findFirst();
    }

    public String getConnection() { return connection; }
    public void setConnection(String connection) { this.connection = connection; }

    public String getSchema() { return schema; }
    public void setSchema(String schema) { this.schema = schema; }

    public String getTableName() { return tableName; }
    public void setTableName(String tableName) { this.tableName = tableName; }

    public String getTableType() { return tableType; }
    public void setTableType(String tableType) { this.tableType = tableType; }

    public List<ColumnMetadata> getColumns() { return columns; }
    public void setColumns(List<ColumnMetadata> columns) { this.columns = columns; }

    public List<String> getPrimaryKeyColumns() { return primaryKeyColumns; }
    public void setPrimaryKeyColumns(List<String> primaryKeyColumns) { this.primaryKeyColumns = primaryKeyColumns; }

    public List<List<String>> getUniqueKeySets() { return uniqueKeySets; }
    public void setUniqueKeySets(List<List<String>> uniqueKeySets) { this.uniqueKeySets = uniqueKeySets; }

    public List<ForeignKeyMetadata> getForeignKeys() { return foreignKeys; }
    public void setForeignKeys(List<ForeignKeyMetadata> foreignKeys) { this.foreignKeys = foreignKeys; }

    public static class ColumnMetadata {
        private String name;
        private String dataType;
        private int jdbcType;
        private int size;
        private int scale;
        private boolean nullable;
        private boolean primaryKey;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDataType() { return dataType; }
        public void setDataType(String dataType) { this.dataType = dataType; }

        public int getJdbcType() { return jdbcType; }
        public void setJdbcType(int jdbcType) { this.jdbcType = jdbcType; }

        public int getSize() { return size; }
        public void setSize(int size) { this.size = size; }

        public int getScale() { return scale; }
        public void setScale(int scale) { this.scale = scale; }

        public boolean isNullable() { return nullable; }
        public void setNullable(boolean nullable) { this.nullable = nullable; }

        public boolean isPrimaryKey() { return primaryKey; }
        public void setPrimaryKey(boolean primaryKey) { this.primaryKey = primaryKey; }
    }

    public static class ForeignKeyMetadata {
        private String constraintName;
        private String fkColumn;
        private String pkSchema;
        private String pkTable;
        private String pkColumn;

        public String getConstraintName() { return constraintName; }
        public void setConstraintName(String constraintName) { this.constraintName = constraintName; }

        public String getFkColumn() { return fkColumn; }
        public void setFkColumn(String fkColumn) { this.fkColumn = fkColumn; }

        public String getPkSchema() { return pkSchema; }
        public void setPkSchema(String pkSchema) { this.pkSchema = pkSchema; }

        public String getPkTable() { return pkTable; }
        public void setPkTable(String pkTable) { this.pkTable = pkTable; }

        public String getPkColumn() { return pkColumn; }
        public void setPkColumn(String pkColumn) { this.pkColumn = pkColumn; }
    }
}
