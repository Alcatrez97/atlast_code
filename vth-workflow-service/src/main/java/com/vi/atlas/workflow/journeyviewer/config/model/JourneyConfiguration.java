package com.vi.atlas.workflow.journeyviewer.config.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class JourneyConfiguration {
    private Integer schemaVersion = 1;
    private String journeyCode;
    private String journeyName;
    private String description;
    private String rootSource;
    private SearchConfig search;
    private DisplayConfig display;
    private List<SourceConfig> sources = new ArrayList<>();

    public Integer getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(Integer schemaVersion) { this.schemaVersion = schemaVersion; }

    public String getJourneyCode() { return journeyCode; }
    public void setJourneyCode(String journeyCode) { this.journeyCode = journeyCode; }

    public String getJourneyName() { return journeyName; }
    public void setJourneyName(String journeyName) { this.journeyName = journeyName; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getRootSource() { return rootSource; }
    public void setRootSource(String rootSource) { this.rootSource = rootSource; }

    public SearchConfig getSearch() { return search; }
    public void setSearch(SearchConfig search) { this.search = search; }

    public DisplayConfig getDisplay() { return display; }
    public void setDisplay(DisplayConfig display) { this.display = display; }

    public List<SourceConfig> getSources() { return sources; }
    public void setSources(List<SourceConfig> sources) { this.sources = sources != null ? sources : new ArrayList<>(); }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DisplayConfig {
        private boolean showUnifiedTimeline = true;
        private boolean showSourceGrids = true;
        private String defaultView = "TIMELINE";

        public boolean isShowUnifiedTimeline() { return showUnifiedTimeline; }
        public void setShowUnifiedTimeline(boolean showUnifiedTimeline) { this.showUnifiedTimeline = showUnifiedTimeline; }

        public boolean isShowSourceGrids() { return showSourceGrids; }
        public void setShowSourceGrids(boolean showSourceGrids) { this.showSourceGrids = showSourceGrids; }

        public String getDefaultView() { return defaultView; }
        public void setDefaultView(String defaultView) { this.defaultView = defaultView; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchConfig {
        private String defaultField;
        private Integer maxResults = 100;
        private List<SearchFieldConfig> fields = new ArrayList<>();

        public String getDefaultField() { return defaultField; }
        public void setDefaultField(String defaultField) { this.defaultField = defaultField; }

        public Integer getMaxResults() { return maxResults; }
        public void setMaxResults(Integer maxResults) { this.maxResults = maxResults; }

        public List<SearchFieldConfig> getFields() { return fields; }
        public void setFields(List<SearchFieldConfig> fields) { this.fields = fields != null ? fields : new ArrayList<>(); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchFieldConfig {
        private String column;
        private String label;
        private String dataType;
        private List<String> operators = List.of("EQUALS");
        private boolean isDefault;

        public String getColumn() { return column; }
        public void setColumn(String column) { this.column = column; }

        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }

        public String getDataType() { return dataType; }
        public void setDataType(String dataType) { this.dataType = dataType; }

        public List<String> getOperators() { return operators; }
        public void setOperators(List<String> operators) { this.operators = operators != null ? operators : new ArrayList<>(); }

        @com.fasterxml.jackson.annotation.JsonProperty("default")
        public boolean isDefault() { return isDefault; }
        @com.fasterxml.jackson.annotation.JsonProperty("default")
        public void setDefault(boolean aDefault) { isDefault = aDefault; }
    }
}
