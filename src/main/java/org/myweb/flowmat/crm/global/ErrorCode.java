package org.myweb.flowmat.crm.global;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** The errors the API answers with; the statuses and default messages are FlowMat's. */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Invalid request."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication is required."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission."),
    CONFLICT(HttpStatus.CONFLICT, "This record was changed by someone else. Reload and try again."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error."),
    /** FlowMat, which this service asks about projects, partners and quotes, did not answer as expected. */
    BAD_GATEWAY(HttpStatus.BAD_GATEWAY, "FlowMat did not answer as expected. Try again shortly.");

    private final HttpStatus status;
    private final String message;
}
