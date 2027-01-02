package org.myweb.flowmat.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** A deal being worked on with a customer, up to a quote (FlowMat ADR-060 decisions 4-5, V152). */
@Getter
@Setter
@Entity
@Table(name = "opportunity")
public class Opportunity {
    public static final String LEAD = "lead";
    public static final String QUALIFIED = "qualified";
    public static final String PROPOSAL = "proposal";
    public static final String WON = "won";
    public static final String LOST = "lost";

    @Id
    private String opportunityId;
    private String projectId;
    @Column(length = 20)
    private String opportunityNumber;
    private String partnerId;
    @Column(length = 100)
    private String title;
    /** lead, qualified, proposal, won or lost. */
    @Column(length = 20)
    private String stage;
    private BigDecimal expectedAmount;
    /** How likely it is to be won, a whole percent from 0 to 100; null when not judged (V169). */
    private Integer probability;
    private LocalDate expectedCloseOn;
    private String ownerId;
    @Column(length = 500)
    private String lostReason;
    /** price, delivery, spec, competitor, customer or other; null when not lost, or not said (V5). */
    @Column(length = 20)
    private String lostCategory;
    /** The quote it led to; null before one is linked. */
    private String salesOrderId;
    @Column(length = 500)
    private String note;
    private long version;
    private String createdBy;
    private OffsetDateTime createdAt;
    private String updatedBy;
    private OffsetDateTime updatedAt;
}
