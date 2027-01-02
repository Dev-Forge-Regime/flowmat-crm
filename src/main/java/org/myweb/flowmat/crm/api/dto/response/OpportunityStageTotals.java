package org.myweb.flowmat.crm.api.dto.response;

import java.math.BigDecimal;

/**
 * What a project's opportunities at one stage add up to (FlowMat ADR-060 decision 8).
 *
 * @param amount   of the expected amounts
 * @param weighted of the amounts by their probability, each rounded down to whole won
 * @param unjudged how many have no weighted amount, as their amount or probability is not known
 */
public record OpportunityStageTotals(String stage, long count, BigDecimal amount, BigDecimal weighted, long unjudged) {
}
