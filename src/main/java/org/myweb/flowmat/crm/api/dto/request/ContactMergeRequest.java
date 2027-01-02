package org.myweb.flowmat.crm.api.dto.request;

import java.util.Map;

/**
 * Makes one contact of two at the same partner.
 *
 * @param choices   for each of contactName, jobTitle, phone, email and note that both have and that differs: {@code kept} or
 *                  {@code merged}, whose it will be. What only one of them has is taken without asking
 * @param requestId the screen's id for this request; sent again, it changes nothing more
 */
public record ContactMergeRequest(String keptId, Long keptVersion, String mergedId, Long mergedVersion, Map<String, String> choices, String requestId) {
}
