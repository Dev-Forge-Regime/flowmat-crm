package org.myweb.flowmat.crm.api.dto.request;

import java.math.BigDecimal;

/** One item a deal is for: an item of the project, more than 0 of it, at 0 or more each, to four decimals like a quote line. */
public record OpportunityLineRequest(String itemId, BigDecimal quantity, BigDecimal unitPrice) {
}
