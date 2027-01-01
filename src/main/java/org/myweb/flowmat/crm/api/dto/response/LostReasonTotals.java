package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;

/** Deals lost for one kind of reason in the last twelve months; category is null for those lost without one. */
public record LostReasonTotals(String category, long count, BigDecimal amount) {
}
