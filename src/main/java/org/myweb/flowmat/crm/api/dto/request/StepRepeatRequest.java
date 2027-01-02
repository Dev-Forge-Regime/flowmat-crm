package org.myweb.flowmat.crm.api.dto.request;

/** How often a next step comes again: week, two_weeks, month or three_months; null ends the repeating and keeps the step. */
public record StepRepeatRequest(String repeatEvery) {
}
