package com.simplify.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

/** One rubric question inside a section. RubricJson holds the four level descriptors. */
@Entity
@Table(name = "ObservationTemplateQuestions")
public class ObservationTemplateQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "QuestionId")
    private Integer questionId;

    @Column(name = "SectionId", nullable = false)
    private Integer sectionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "SectionId", insertable = false, updatable = false)
    @JsonIgnore
    private ObservationTemplateSection section;

    @Column(name = "QuestionKey", nullable = false, length = 80)
    private String questionKey;

    @Column(name = "Name", nullable = false, length = 150)
    private String name;

    @Column(name = "Prompt", nullable = false, length = 1000)
    private String prompt;

    @Column(name = "HelpText", length = 1000)
    private String helpText;

    @Column(name = "IsRequired", nullable = false)
    private Boolean isRequired = true;

    @Column(name = "IsActive", nullable = false)
    private Boolean isActive = true;

    @Column(name = "SortOrder", nullable = false)
    private Integer sortOrder;

    @Column(name = "RubricJson", columnDefinition = "NVARCHAR(MAX)")
    private String rubricJson;

    public Integer getQuestionId() { return questionId; }
    public void setQuestionId(Integer questionId) { this.questionId = questionId; }
    public Integer getSectionId() { return sectionId; }
    public void setSectionId(Integer sectionId) { this.sectionId = sectionId; }
    public ObservationTemplateSection getSection() { return section; }
    public void setSection(ObservationTemplateSection section) { this.section = section; }
    public String getQuestionKey() { return questionKey; }
    public void setQuestionKey(String questionKey) { this.questionKey = questionKey; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPrompt() { return prompt; }
    public void setPrompt(String prompt) { this.prompt = prompt; }
    public String getHelpText() { return helpText; }
    public void setHelpText(String helpText) { this.helpText = helpText; }
    public Boolean getIsRequired() { return isRequired; }
    public void setIsRequired(Boolean isRequired) { this.isRequired = isRequired; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public String getRubricJson() { return rubricJson; }
    public void setRubricJson(String rubricJson) { this.rubricJson = rubricJson; }
}
