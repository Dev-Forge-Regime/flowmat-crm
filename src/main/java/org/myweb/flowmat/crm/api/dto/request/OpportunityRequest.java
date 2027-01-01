package org.myweb.flowmat.crm.api.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A deal with a customer (FlowMat ADR-060 decision 4), sent whole.
 *
 * @param stage           lead, qualified, proposal, won or lost; lead for a new one when left out
 * @param expectedAmount  whole won, 0 or more; null when not known. With lines it is their total, so it is left out or sent as that
 * @param probability     how likely it is to be won, a whole percent from 0 to 100; null when not judged
 * @param lines           the items it is for (decision 8), at most 200; null keeps the lines it has, empty takes them all off
 * @param lostReason      required when the stage is lost
 * @param ownerId         who works on it, a member of the project; null keeps whom it has, and is the sender for a new one
 * @param lostCategory    price, delivery, spec, competitor, customer or other, for a lost deal; null keeps the one it has
 * @param expectedVersion the version the form loaded; null for a new opportunity
 * @param requestId       only when adding: the screen's id for this request; sent again, it answers what it already made
 */
public record OpportunityRequest(String projectId, String partnerId, String title, String stage, BigDecimal expectedAmount,
                                 Integer probability, LocalDate expectedCloseOn, String lostReason, String note,
                                 List<OpportunityLineRequest> lines, String ownerId, String lostCategory, Long expectedVersion, String requestId) {
}
