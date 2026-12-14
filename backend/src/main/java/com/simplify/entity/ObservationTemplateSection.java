package com.simplify.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

/** One domain section of an observation instrument (Learning Environment, Instructional Delivery, Monitoring & Responding). */
@Entity
@Table(name = "ObservationTemplateSections")
public class ObservationTemplateSection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "SectionId")
    private Integer sectionId;

    @Column(name = "TemplateId", nullable = false)
    private Integer templateId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "TemplateId", insertable = false, updatable = false)
    @JsonIgnore
    private ObservationTemplate template;

    @Column(name = "SectionKey", nullable = false, length = 60)
    private String sectionKey;

    @Column(name = "DomainCode", nullable = false, length = 10)
    private String domainCode;

    @Column(name = "Name", nullable = false, length = 150)
    private String name;

    @Column(name = "Alignment", length = 200)
    private String alignment;

    @Column(name = "GuidingQuestion", length = 1000)
    private String guidingQuestion;

    @Column(name = "SortOrder", nullable = false)
    private Integer sortOrder;

    @Column(name = "IsArchived", nullable = false)
    private Boolean isArchived = false;

    @OneToMany(mappedBy = "section", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private List<ObservationTemplateQuestion> questions = new ArrayList<>();

    public Integer getSectionId() { return sectionId; }
    public void setSectionId(Integer sectionId) { this.sectionId = sectionId; }
    public Integer getTemplateId() { return templateId; }
    public void setTemplateId(Integer templateId) { this.templateId = templateId; }
    public ObservationTemplate getTemplate() { return template; }
    public void setTemplate(ObservationTemplate template) { this.template = template; }
    public String getSectionKey() { return sectionKey; }
    public void setSectionKey(String sectionKey) { this.sectionKey = sectionKey; }
    public String getDomainCode() { return domainCode; }
    public void setDomainCode(String domainCode) { this.domainCode = domainCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAlignment() { return alignment; }
    public void setAlignment(String alignment) { this.alignment = alignment; }
    public String getGuidingQuestion() { return guidingQuestion; }
    public void setGuidingQuestion(String guidingQuestion) { this.guidingQuestion = guidingQuestion; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public Boolean getIsArchived() { return isArchived; }
    public void setIsArchived(Boolean isArchived) { this.isArchived = isArchived; }
    public List<ObservationTemplateQuestion> getQuestions() { return questions; }
    public void setQuestions(List<ObservationTemplateQuestion> questions) { this.questions = questions; }
}
