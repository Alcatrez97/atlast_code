package com.vi.atlas.workflow.journeyviewer.config.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class SourceConfig {
    private String id;
    private String label;
    private TableConfig table;
    private List<String> recordKey = new ArrayList<>();
    private RelationshipConfig relationship;
    private FilterConfig filter;
    private TimelineConfig timeline;
    private GridConfig grid;
    private List<ColumnConfig> columns = new ArrayList<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public TableConfig getTable() { return table; }
    public void setTable(TableConfig table) { this.table = table; }

    public List<String> getRecordKey() { return recordKey; }
    public void setRecordKey(List<String> recordKey) { this.recordKey = recordKey != null ? recordKey : new ArrayList<>(); }

    public RelationshipConfig getRelationship() { return relationship; }
    public void setRelationship(RelationshipConfig relationship) { this.relationship = relationship; }

    public FilterConfig getFilter() { return filter; }
    public void setFilter(FilterConfig filter) { this.filter = filter; }

    public TimelineConfig getTimeline() { return timeline; }
    public void setTimeline(TimelineConfig timeline) { this.timeline = timeline; }

    public GridConfig getGrid() { return grid; }
    public void setGrid(GridConfig grid) { this.grid = grid; }

    public List<ColumnConfig> getColumns() { return columns; }
    public void setColumns(List<ColumnConfig> columns) { this.columns = columns != null ? columns : new ArrayList<>(); }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TableConfig {
        private String connection = "DEFAULT";
        private String schema;
        private String name;

        public String getConnection() { return connection; }
        public void setConnection(String connection) { this.connection = connection; }

        public String getSchema() { return schema; }
        public void setSchema(String schema) { this.schema = schema; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RelationshipConfig {
        private String parentSource;
        private String cardinality = "ONE_TO_MANY";
        private List<JoinConfig> join = new ArrayList<>();

        public String getParentSource() { return parentSource; }
        public void setParentSource(String parentSource) { this.parentSource = parentSource; }

        public String getCardinality() { return cardinality; }
        public void setCardinality(String cardinality) { this.cardinality = cardinality; }

        public List<JoinConfig> getJoin() { return join; }
        public void setJoin(List<JoinConfig> join) { this.join = join != null ? join : new ArrayList<>(); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class JoinConfig {
        private String parentColumn;
        private String sourceColumn;

        public String getParentColumn() { return parentColumn; }
        public void setParentColumn(String parentColumn) { this.parentColumn = parentColumn; }

        public String getSourceColumn() { return sourceColumn; }
        public void setSourceColumn(String sourceColumn) { this.sourceColumn = sourceColumn; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FilterConfig {
        private String mode = "BUILDER"; // BUILDER or SQL_PREDICATE
        private FilterNode where;
        private String predicate;
        private Map<String, FilterParameterConfig> parameters = new LinkedHashMap<>();

        public String getMode() { return mode; }
        public void setMode(String mode) { this.mode = mode; }

        public FilterNode getWhere() { return where; }
        public void setWhere(FilterNode where) { this.where = where; }

        public String getPredicate() { return predicate; }
        public void setPredicate(String predicate) { this.predicate = predicate; }

        public Map<String, FilterParameterConfig> getParameters() { return parameters; }
        public void setParameters(Map<String, FilterParameterConfig> parameters) {
            this.parameters = parameters != null ? parameters : new LinkedHashMap<>();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FilterNode {
        private List<FilterNode> and;
        private List<FilterNode> or;
        private FilterNode not;
        private String field;
        private String operator;
        private FilterParameterConfig value;
        private FilterParameterConfig valueTo; // for BETWEEN

        public List<FilterNode> getAnd() { return and; }
        public void setAnd(List<FilterNode> and) { this.and = and; }

        public List<FilterNode> getOr() { return or; }
        public void setOr(List<FilterNode> or) { this.or = or; }

        public FilterNode getNot() { return not; }
        public void setNot(FilterNode not) { this.not = not; }

        public String getField() { return field; }
        public void setField(String field) { this.field = field; }

        public String getOperator() { return operator; }
        public void setOperator(String operator) { this.operator = operator; }

        public FilterParameterConfig getValue() { return value; }
        public void setValue(FilterParameterConfig value) { this.value = value; }

        public FilterParameterConfig getValueTo() { return valueTo; }
        public void setValueTo(FilterParameterConfig valueTo) { this.valueTo = valueTo; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FilterParameterConfig {
        private String kind = "CONSTANT"; // CONSTANT, ROOT_COLUMN, PARENT_COLUMN, SEARCH_VALUE
        private String dataType;
        private Object value;
        private String source;
        private String column;

        public String getKind() { return kind; }
        public void setKind(String kind) { this.kind = kind; }

        public String getDataType() { return dataType; }
        public void setDataType(String dataType) { this.dataType = dataType; }

        public Object getValue() { return value; }
        public void setValue(Object value) { this.value = value; }

        public String getSource() { return source; }
        public void setSource(String source) { this.source = source; }

        public String getColumn() { return column; }
        public void setColumn(String column) { this.column = column; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TimelineConfig {
        private boolean enabled = true;
        private String title;
        private String timestampColumn;
        private String statusColumn;
        private String descriptionTemplate;
        private Integer sortPriority = 100;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }

        public String getTimestampColumn() { return timestampColumn; }
        public void setTimestampColumn(String timestampColumn) { this.timestampColumn = timestampColumn; }

        public String getStatusColumn() { return statusColumn; }
        public void setStatusColumn(String statusColumn) { this.statusColumn = statusColumn; }

        public String getDescriptionTemplate() { return descriptionTemplate; }
        public void setDescriptionTemplate(String descriptionTemplate) { this.descriptionTemplate = descriptionTemplate; }

        public Integer getSortPriority() { return sortPriority; }
        public void setSortPriority(Integer sortPriority) { this.sortPriority = sortPriority; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GridConfig {
        private boolean enabled = true;
        private String title;
        private Integer pageSize = 50;
        private SortConfig defaultSort;
        private boolean allowExport = false;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }

        public Integer getPageSize() { return pageSize; }
        public void setPageSize(Integer pageSize) { this.pageSize = pageSize; }

        public SortConfig getDefaultSort() { return defaultSort; }
        public void setDefaultSort(SortConfig defaultSort) { this.defaultSort = defaultSort; }

        public boolean isAllowExport() { return allowExport; }
        public void setAllowExport(boolean allowExport) { this.allowExport = allowExport; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SortConfig {
        private String column;
        private String direction = "DESC";

        public String getColumn() { return column; }
        public void setColumn(String column) { this.column = column; }

        public String getDirection() { return direction; }
        public void setDirection(String direction) { this.direction = direction; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ColumnConfig {
        private String name;
        private String label;
        private String dataType;
        private String renderType = "TEXT";
        private boolean showInGrid = true;
        private boolean showInTimeline = false;
        private boolean showInDetail = true;
        private Integer displayOrder = 0;
        private boolean sensitive = false;
        private boolean loadOnExpand = false;
        private String masking;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }

        public String getDataType() { return dataType; }
        public void setDataType(String dataType) { this.dataType = dataType; }

        public String getRenderType() { return renderType; }
        public void setRenderType(String renderType) { this.renderType = renderType; }

        public boolean isShowInGrid() { return showInGrid; }
        public void setShowInGrid(boolean showInGrid) { this.showInGrid = showInGrid; }

        public boolean isShowInTimeline() { return showInTimeline; }
        public void setShowInTimeline(boolean showInTimeline) { this.showInTimeline = showInTimeline; }

        public boolean isShowInDetail() { return showInDetail; }
        public void setShowInDetail(boolean showInDetail) { this.showInDetail = showInDetail; }

        public Integer getDisplayOrder() { return displayOrder; }
        public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }

        public boolean isSensitive() { return sensitive; }
        public void setSensitive(boolean sensitive) { this.sensitive = sensitive; }

        public boolean isLoadOnExpand() { return loadOnExpand; }
        public void setLoadOnExpand(boolean loadOnExpand) { this.loadOnExpand = loadOnExpand; }

        public String getMasking() { return masking; }
        public void setMasking(String masking) { this.masking = masking; }
    }
}
