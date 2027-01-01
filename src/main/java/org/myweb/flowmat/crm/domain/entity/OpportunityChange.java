package org.myweb.flowmat.crm.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** One field of a deal that one save changed (V4). Never changed itself. */
@Getter
@Setter
@Entity
@Table(name = "opportunity_change")
public class OpportunityChange {
    @Id
    private String changeId;
    private String opportunityId;
    /** stage, amount, closeOn or owner. */
    private String field;
    /** As the API writes the field; null when it had none. */
    private String oldValue;
    private String newValue;
    private String changedBy;
    private OffsetDateTime changedAt;
}
