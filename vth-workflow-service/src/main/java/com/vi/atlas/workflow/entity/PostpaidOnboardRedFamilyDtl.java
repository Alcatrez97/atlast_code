package com.vi.atlas.workflow.entity;

import com.vi.atlas.workflow.entity.converter.YNBooleanConverter;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Red Family group member detail record linked to {@link CustomerForm} via {@code caf_id}.
 */
@Entity
@Table(name = "postpaid_onboard_red_family_dtl", indexes = {
    @Index(name = "idx_red_fam_dtl_caf", columnList = "caf_id"),
    @Index(name = "idx_red_fam_dtl_group", columnList = "group_id"),
    @Index(name = "idx_red_fam_dtl_active", columnList = "caf_id, is_active, is_deleted")
})
public class PostpaidOnboardRedFamilyDtl {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seq_red_family_dtl")
    @SequenceGenerator(
            name = "seq_red_family_dtl",
            sequenceName = "seq_postpaid_onboard_red_family_dtl",
            allocationSize = 1
    )
    @Column(name = "red_family_dtl_id")
    private Long redFamilyDtlId;

    @Column(name = "msisdn", length = 30)
    private String msisdn;

    @Column(name = "caf_id", nullable = false)
    private Long cafId;

    @Column(name = "group_id", length = 100)
    private String groupId;

    @Column(name = "circle_id")
    private Integer circleId;

    @Convert(converter = YNBooleanConverter.class)
    @Column(name = "is_active", nullable = false, length = 1)
    private Boolean isActive = true;

    @Convert(converter = YNBooleanConverter.class)
    @Column(name = "is_deleted", nullable = false, length = 1)
    private Boolean isDeleted = false;

    @Column(name = "deleted_date")
    private LocalDateTime deletedDate;

    @Column(name = "created_date", nullable = false, updatable = false)
    private LocalDateTime createdDate;

    @Column(name = "updated_date", nullable = false)
    private LocalDateTime updatedDate;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    public PostpaidOnboardRedFamilyDtl() {}

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.isActive == null) this.isActive = true;
        if (this.isDeleted == null) this.isDeleted = false;
        if (this.createdDate == null) this.createdDate = now;
        if (this.updatedDate == null) this.updatedDate = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedDate = LocalDateTime.now();
    }

    /** Marks this Red Family detail row as soft-deleted and inactive. */
    public void softDelete(String actor) {
        LocalDateTime now = LocalDateTime.now();
        this.isActive = false;
        this.isDeleted = true;
        this.deletedDate = now;
        this.updatedDate = now;
        this.updatedBy = actor;
    }

    public Long getRedFamilyDtlId() { return redFamilyDtlId; }
    public void setRedFamilyDtlId(Long redFamilyDtlId) { this.redFamilyDtlId = redFamilyDtlId; }

    public String getMsisdn() { return msisdn; }
    public void setMsisdn(String msisdn) { this.msisdn = msisdn; }

    public Long getCafId() { return cafId; }
    public void setCafId(Long cafId) { this.cafId = cafId; }

    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }

    public Integer getCircleId() { return circleId; }
    public void setCircleId(Integer circleId) { this.circleId = circleId; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public Boolean getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Boolean isDeleted) { this.isDeleted = isDeleted; }

    public LocalDateTime getDeletedDate() { return deletedDate; }
    public void setDeletedDate(LocalDateTime deletedDate) { this.deletedDate = deletedDate; }

    public LocalDateTime getCreatedDate() { return createdDate; }
    public void setCreatedDate(LocalDateTime createdDate) { this.createdDate = createdDate; }

    public LocalDateTime getUpdatedDate() { return updatedDate; }
    public void setUpdatedDate(LocalDateTime updatedDate) { this.updatedDate = updatedDate; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
}
