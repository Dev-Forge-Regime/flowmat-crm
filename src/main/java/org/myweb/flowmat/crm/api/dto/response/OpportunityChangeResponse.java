package org.myweb.flowmat.crm.api.dto.response;

import java.time.OffsetDateTime;

/**
 * One field of a deal that one save changed.
 *
 * @param field stage, amount (whole won), closeOn (a date) or owner (a user id)
 * @param from  as the API writes the field; null when it had none
 */
public record OpportunityChangeResponse(String field, String from, String to, String changedBy, OffsetDateTime changedAt) {
}
