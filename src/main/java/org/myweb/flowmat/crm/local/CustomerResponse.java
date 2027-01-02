package org.myweb.flowmat.crm.local;

import java.time.OffsetDateTime;

/** A customer kept here; the business number is shown as 123-45-67890. mergedInto is the customer that took its place, if one did. */
public record CustomerResponse(String customerId, String projectId, String customerName, String businessNumber, String phone, String email,
                               boolean active, long version, String createdBy, OffsetDateTime createdAt, String updatedBy,
                               OffsetDateTime updatedAt, String mergedInto) {
}
