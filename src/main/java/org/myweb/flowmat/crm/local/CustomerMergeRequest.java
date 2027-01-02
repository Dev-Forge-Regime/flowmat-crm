package org.myweb.flowmat.crm.local;

import java.util.Map;

/**
 * Makes one customer of two of a project.
 *
 * @param choices   for each of customerName, businessNumber, phone and email that both have and that differs: {@code kept} or
 *                  {@code merged}, whose it will be. What only one of them has is taken without asking
 * @param requestId the screen's id for this request; sent again, it changes nothing more
 */
public record CustomerMergeRequest(String keptId, Long keptVersion, String mergedId, Long mergedVersion, Map<String, String> choices, String requestId) {
}
