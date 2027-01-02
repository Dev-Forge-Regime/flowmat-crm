package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * What is expected and what was won, by month (docs/benchmark.md, build order 5).
 *
 * @param today   the day it was reckoned for, yyyy-mm-dd
 * @param months  from two months ago to two months ahead, and later ones with an open deal; earliest first
 * @param late    open deals whose expected close has passed; they are in no month
 * @param undated open deals with no expected close
 */
public record ForecastResponse(String today, List<Month> months, Open late, Open undated) {

    /** Open deals added up; weighted is each amount by its probability in whole won, and unjudged how many have none. */
    public record Open(long count, BigDecimal amount, BigDecimal weighted, long unjudged) {
        public static final Open NONE = new Open(0, BigDecimal.ZERO, BigDecimal.ZERO, 0);
    }

    /** @param month yyyy-mm; open deals by their expected close, won ones by the day they were won */
    public record Month(String month, Open open, long wonCount, BigDecimal wonAmount) {
    }
}
