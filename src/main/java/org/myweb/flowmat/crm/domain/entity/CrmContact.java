package org.myweb.flowmat.crm.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** A person at a partner (FlowMat ADR-060 decision 2, V152). Switched off, never removed. */
@Getter
@Setter
@Entity
@Table(name = "crm_contact")
public class CrmContact {
    @Id
    private String contactId;
    private String projectId;
    private String partnerId;
    @Column(length = 50)
    private String contactName;
    @Column(length = 50)
    private String jobTitle;
    @Column(length = 30)
    private String phone;
    @Column(length = 100)
    private String email;
    @Column(length = 500)
    private String note;
    private boolean active;
    private long version;
    private String createdBy;
    private OffsetDateTime createdAt;
    private String updatedBy;
    private OffsetDateTime updatedAt;
}
