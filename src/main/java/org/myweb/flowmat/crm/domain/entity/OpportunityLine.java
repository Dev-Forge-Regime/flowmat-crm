package org.myweb.flowmat.crm.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** One item a deal is for, how much of it and at what price each (FlowMat ADR-060 decision 8, V169); the item is kept by id. */
@Getter
@Setter
@Entity
@Table(name = "opportunity_line")
public class OpportunityLine {
    @Id
    private String lineId;
    private String opportunityId;
    private int lineNo;
    private String itemId;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
}
