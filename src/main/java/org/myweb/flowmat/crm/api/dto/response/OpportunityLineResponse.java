package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;

/** One item a deal is for; the code, name and unit are the item's as it is now. lineValue is quantity × unit price. */
public record OpportunityLineResponse(int lineNo, String itemId, String itemCode, String itemName, String unitCode, BigDecimal quantity,
                                      BigDecimal unitPrice, BigDecimal lineValue) {
}
