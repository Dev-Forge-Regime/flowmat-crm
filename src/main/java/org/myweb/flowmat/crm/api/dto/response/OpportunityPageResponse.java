package org.myweb.flowmat.crm.api.dto.response;

import java.util.List;

/**
 * One page of opportunities, newest first (FlowMat ADR-103).
 *
 * @param nextCursor asks for the next page; null at the end
 */
public record OpportunityPageResponse(List<OpportunityResponse> items, String nextCursor) {
}
