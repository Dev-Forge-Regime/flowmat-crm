package org.myweb.flowmat.crm.api.dto.response;

import java.time.OffsetDateTime;

/** @param mergedInto the contact this one was merged into, and which took its place; null otherwise */
public record CrmContactResponse(String contactId, String projectId, String partnerId, String partnerName, String contactName,
                                 String jobTitle, String phone, String email, String note, boolean active, long version,
                                 String createdBy, OffsetDateTime createdAt, String updatedBy, OffsetDateTime updatedAt,
                                 String mergedInto) {
}
