package org.myweb.flowmat.crm.api.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A deal with a customer (ADR-060 decision 4), sent whole.
 *
 * @param stage           lead, qualified, proposal, won or lost; lead for a new one when left out
 * @param expectedAmount  whole won, 0 or more; null when not known
 * @param lostReason      required when the stage is lost
 * @param expectedVersion the version the form loaded; null for a new opportunity
 */
public record OpportunityRequest(String projectId, String partnerId, String title, String stage, BigDecimal expectedAmount,
                                 LocalDate expectedCloseOn, String lostReason, String note, Long expectedVersion) {
}
