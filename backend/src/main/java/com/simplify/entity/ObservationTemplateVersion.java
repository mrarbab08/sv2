package com.simplify.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** Published snapshot of an observation template. Submitting an observation never rewrites history. */
@Entity
@Table(name = "ObservationTemplateVersions")
public class ObservationTemplateVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "VersionId")
    private Integer versionId;

    @Column(name = "TemplateId", nullable = false)
    private Integer templateId;

    @Column(name = "Version", nullable = false)
    private Integer version;

    @Column(name = "SnapshotJson", nullable = false, columnDefinition = "NVARCHAR(MAX)")
    private String snapshotJson;

    @Column(name = "Note", length = 500)
    private String note;

    @Column(name = "PublishedAt", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant publishedAt;

    @Column(name = "PublishedBy", length = 100)
    private String publishedBy;

    public Integer getVersionId() { return versionId; }
    public void setVersionId(Integer versionId) { this.versionId = versionId; }
    public Integer getTemplateId() { return templateId; }
    public void setTemplateId(Integer templateId) { this.templateId = templateId; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public String getSnapshotJson() { return snapshotJson; }
    public void setSnapshotJson(String snapshotJson) { this.snapshotJson = snapshotJson; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public String getPublishedBy() { return publishedBy; }
    public void setPublishedBy(String publishedBy) { this.publishedBy = publishedBy; }
}
