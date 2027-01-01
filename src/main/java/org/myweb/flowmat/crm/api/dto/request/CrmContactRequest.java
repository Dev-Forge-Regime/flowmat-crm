package org.myweb.flowmat.crm.api.dto.request;

/**
 * A person at a partner (FlowMat ADR-060 decision 2).
 *
 * @param active          false switches the contact off; null keeps it as it is (on for a new one)
 * @param expectedVersion the version the form loaded; null for a new contact
 * @param requestId       only when adding: the screen's id for this request; sent again, it answers what it already made
 */
public record CrmContactRequest(String projectId, String partnerId, String contactName, String jobTitle, String phone, String email,
                                String note, Boolean active, Long expectedVersion, String requestId) {
}
