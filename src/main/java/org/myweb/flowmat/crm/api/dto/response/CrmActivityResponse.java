package org.myweb.flowmat.crm.api.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** An activity with the names it points at; nextStepDone once its next step is marked done. ownerId is whose next step it is:
 * whoever has the deal now, or without a deal whoever wrote it down. */
public record CrmActivityResponse(String activityId, String projectId, String partnerId, String partnerName, String contactId,
                                  String contactName, String opportunityId, String opportunityNumber, String kind,
                                  LocalDate happenedOn, String summary, String nextStep, LocalDate nextStepOn, boolean nextStepDone,
                                  OffsetDateTime nextStepDoneAt, String createdBy, OffsetDateTime createdAt, String ownerId) {
}
