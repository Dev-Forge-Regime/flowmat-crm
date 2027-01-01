package org.myweb.flowmat.crm.api.dto.request;

import java.time.LocalDate;

/**
 * Something that happened with a partner (FlowMat ADR-060 decision 3).
 *
 * @param kind       call, meeting, email, visit or note
 * @param nextStep   what to do next, if anything; nextStepOn is its date
 */
public record CrmActivityRequest(String projectId, String partnerId, String contactId, String opportunityId, String kind,
                                 LocalDate happenedOn, String summary, String nextStep, LocalDate nextStepOn) {
}
