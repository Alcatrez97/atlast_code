package com.vi.atlas.workflow.journeyviewer.config.entity;

import com.vi.atlas.workflow.entity.converter.YNBooleanConverter;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Stores one hierarchical JSON configuration document per Journey Viewer journey.
 */
@Entity
@Table(name = "jv_journey_config", uniqueConstraints = {
    @UniqueConstraint(name = "uk_jv_journey_config_code", columnNames = "journey_code")
})
public class JourneyConfigEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "journey_code", nullable = false, length = 60)
    private String journeyCode;

    @Column(name = "journey_name", nullable = false, length = 150)
    private String journeyName;

    @Lob
    @Column(name = "config_json", nullable = false, columnDefinition = "CLOB")
    private String configJson;

    @Column(name = "config_version", nullable = false)
    private Long configVersion = 1L;

    @Convert(converter = YNBooleanConverter.class)
    @Column(name = "is_active", nullable = false, length = 1)
    private Boolean isActive = true;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (this.configVersion == null) this.configVersion = 1L;
        if (this.isActive == null) this.isActive = true;
        if (this.updatedAt == null) this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getJourneyCode() { return journeyCode; }
    public void setJourneyCode(String journeyCode) { this.journeyCode = journeyCode; }

    public String getJourneyName() { return journeyName; }
    public void setJourneyName(String journeyName) { this.journeyName = journeyName; }

    public String getConfigJson() { return configJson; }
    public void setConfigJson(String configJson) { this.configJson = configJson; }

    public Long getConfigVersion() { return configVersion; }
    public void setConfigVersion(Long configVersion) { this.configVersion = configVersion; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
