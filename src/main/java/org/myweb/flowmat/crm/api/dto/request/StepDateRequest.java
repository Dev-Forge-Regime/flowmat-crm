package org.myweb.flowmat.crm.api.dto.request;

import java.time.LocalDate;

/** The new day of a next step; null leaves it without one. */
public record StepDateRequest(LocalDate nextStepOn) {
}
