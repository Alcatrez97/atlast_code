package com.vi.atlas.workflow.journeyviewer.metadata.model;

import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import java.util.ArrayList;
import java.util.List;

public class RelationshipSuggestion {
    private String parentSource;
    private String childSource;
    private String cardinality;
    private List<SourceConfig.JoinConfig> join = new ArrayList<>();
    private String evidenceType; // FK_CONSTRAINT, UNIQUE_KEY_MATCH, NAME_TYPE_MATCH
    private String confidence;   // HIGH, MEDIUM
    private String reason;

    public String getParentSource() { return parentSource; }
    public void setParentSource(String parentSource) { this.parentSource = parentSource; }

    public String getChildSource() { return childSource; }
    public void setChildSource(String childSource) { this.childSource = childSource; }

    public String getCardinality() { return cardinality; }
    public void setCardinality(String cardinality) { this.cardinality = cardinality; }

    public List<SourceConfig.JoinConfig> getJoin() { return join; }
    public void setJoin(List<SourceConfig.JoinConfig> join) { this.join = join; }

    public String getEvidenceType() { return evidenceType; }
    public void setEvidenceType(String evidenceType) { this.evidenceType = evidenceType; }

    public String getConfidence() { return confidence; }
    public void setConfidence(String confidence) { this.confidence = confidence; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
