package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** Unpublished edits for one observation template. Publishing replaces the template and clears this row. */
@Entity
@Table(name = "ObservationTemplateDrafts")
public class ObservationTemplateDraft {

    @Id
    @Column(name = "TemplateId")
    private Integer templateId;

    @Column(name = "DraftJson", nullable = false, columnDefinition = "NVARCHAR(MAX)")
    private String draftJson;

    @Column(name = "UpdatedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant updatedAt;

    @Column(name = "UpdatedBy", length = 100)
    private String updatedBy;

    public Integer getTemplateId() { return templateId; }
    public void setTemplateId(Integer templateId) { this.templateId = templateId; }
    public String getDraftJson() { return draftJson; }
    public void setDraftJson(String draftJson) { this.draftJson = draftJson; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
}
