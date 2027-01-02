package org.myweb.flowmat.crm.api.dto.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;

/**
 * Something that happened with a partner (FlowMat ADR-060 decision 3).
 *
 * @param kind       call, meeting, email, visit or note
 * @param nextStep   what to do next, if anything; nextStepOn is its date
 * @param repeatEvery week, two_weeks, month or three_months for a next step that comes again once it is done; it needs a date
 * @param requestId  the screen's id for this request; sent again, it answers what it already made
 */
public record CrmActivityRequest(String projectId, String partnerId, String contactId, String opportunityId, String kind,
                                 LocalDate happenedOn, String summary, String nextStep, LocalDate nextStepOn,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) String repeatEvery, String requestId) {
}
