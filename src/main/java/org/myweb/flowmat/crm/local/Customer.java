package org.myweb.flowmat.crm.local;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** A customer as short as selling needs, kept here only without an ERP (V3). Switched off, never removed. */
@Getter
@Setter
@Entity
@Table(name = "crm_customer")
public class Customer {
    /** What contacts, activities and opportunities keep as their partner id. */
    @Id
    private String customerId;
    private String projectId;
    @Column(length = 100)
    private String customerName;
    /** Ten digits that pass the check digit. */
    @Column(length = 10)
    private String businessNumber;
    @Column(length = 30)
    private String phone;
    @Column(length = 100)
    private String email;
    private boolean active;
    private long version;
    private String createdBy;
    private OffsetDateTime createdAt;
    private String updatedBy;
    private OffsetDateTime updatedAt;
}
