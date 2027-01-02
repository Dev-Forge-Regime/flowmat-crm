package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * A deal with a customer (FlowMat ADR-060). orderNumber and orderStatus are the linked quote's as it is now (quote, confirmed or
 * cancelled); all three are null before a quote is linked. weightedAmount is the expected amount × the probability, rounded down
 * to whole won, null when either is not known (decision 8). The lines are the items it is for, which a quote written from it copies.
 * lastActivityOn is the day of the latest activity on it, null when there is none; and lostCategory the kind of reason it was lost
 * for, null when not said; stageSince is when it last came to the stage it is at, by the changes kept of it, and null when none says so,
 * as for a deal made at that stage or moved before changes were kept. FlowMat's own answer has none of the three.
 */
public record OpportunityResponse(String opportunityId, String projectId, String opportunityNumber, String partnerId,
                                  String partnerName, String title, String stage, BigDecimal expectedAmount, Integer probability,
                                  BigDecimal weightedAmount, LocalDate expectedCloseOn, String ownerId, String lostReason, String note,
                                  String salesOrderId, String orderNumber, String orderStatus, List<OpportunityLineResponse> lines,
                                  LocalDate lastActivityOn, String lostCategory, OffsetDateTime stageSince,
                                  long version, String createdBy, OffsetDateTime createdAt, String updatedBy, OffsetDateTime updatedAt) {
}
