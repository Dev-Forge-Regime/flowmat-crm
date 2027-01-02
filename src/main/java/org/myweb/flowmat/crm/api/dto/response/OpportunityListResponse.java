package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Part of a sorted list of deals, and what all that match come to. Items and quotes are left out: a list is read often, and each quote is asked of FlowMat. */
public record OpportunityListResponse(List<Row> items, long count, BigDecimal amount) {

    public record Row(String opportunityId, String opportunityNumber, String partnerId, String partnerName, String title, String stage,
                      BigDecimal expectedAmount, Integer probability, LocalDate expectedCloseOn, String ownerId, LocalDate lastActivityOn, long version) {
    }
}
