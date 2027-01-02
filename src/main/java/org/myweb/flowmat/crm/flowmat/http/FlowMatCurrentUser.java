package org.myweb.flowmat.crm.flowmat.http;

import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.springframework.stereotype.Component;

/** Who the caller is, from FlowMat's {@code GET /users/me}; kept for the rest of the request. */
@Component
@RequiredArgsConstructor
public class FlowMatCurrentUser implements CurrentUser {
    private final FlowMatClient flowMat;

    @Override
    public String requireId() {
        if (CallerToken.remembered("crm.userId").orElse(null) instanceof String userId) {
            return userId;
        }
        String userId = flowMat.get("/users/me").path("userId").asText(null);
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        CallerToken.remember("crm.userId", userId);
        return userId;
    }
}
