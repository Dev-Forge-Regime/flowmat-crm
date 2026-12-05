package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * A deal with a customer (ADR-060). orderNumber and orderStatus are the linked quote's as it is now (quote, confirmed or
 * cancelled); all three are null before a quote is linked.
 */
public record OpportunityResponse(String opportunityId, String projectId, String opportunityNumber, String partnerId,
                                  String partnerName, String title, String stage, BigDecimal expectedAmount, LocalDate expectedCloseOn,
                                  String ownerId, String lostReason, String note, String salesOrderId, String orderNumber,
                                  String orderStatus, long version, String createdBy, OffsetDateTime createdAt, String updatedBy,
                                  OffsetDateTime updatedAt) {
}
