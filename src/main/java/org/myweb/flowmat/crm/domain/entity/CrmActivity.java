package org.myweb.flowmat.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** Something that happened with a partner, and maybe what to do next (FlowMat ADR-060 decision 3, V152). Never changed but for its next step being done, moved to another day, or made to repeat. */
@Getter
@Setter
@Entity
@Table(name = "crm_activity")
public class CrmActivity {
    @Id
    private String activityId;
    private String projectId;
    private String partnerId;
    private String contactId;
    private String opportunityId;
    /** call, meeting, email, visit or note. */
    @Column(length = 20)
    private String kind;
    private LocalDate happenedOn;
    @Column(length = 500)
    private String summary;
    @Column(length = 200)
    private String nextStep;
    private LocalDate nextStepOn;
    private OffsetDateTime nextStepDoneAt;
    /** week, two_weeks, month or three_months; null when the next step does not come again (V8). */
    @Column(length = 12)
    private String repeatEvery;
    /** The day the repeating began, and how many turns after it this step is. */
    private LocalDate repeatFrom;
    private Integer repeatTurn;
    private String createdBy;
    private OffsetDateTime createdAt;
}
