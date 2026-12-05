package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.ProjectAccess;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * Project access from FlowMat's API, by FlowMat's own rules: {@code GET /users/me} for who is signed in;
 * {@code GET /projects/{id}/edition} for reading, which FlowMat refuses to a non-member and whose ERP flag says whether the
 * project's edition includes CRM (FlowMat ADR-059); {@code GET /project-members?projectId=} for the caller's role. Answers are
 * kept for the rest of the request.
 */
@Component
@RequiredArgsConstructor
public class HttpProjectAccess implements ProjectAccess {
    static final Set<String> WRITE_ROLES = Set.of("owner", "editor");

    private final FlowMatClient flowMat;

    @Override
    public String requireCurrentUserId() {
        Object known = CallerToken.remembered("crm.userId").orElse(null);
        if (known instanceof String userId) {
            return userId;
        }
        String userId = flowMat.get("/users/me").path("userId").asText(null);
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        CallerToken.remember("crm.userId", userId);
        return userId;
    }

    @Override
    public void requireProjectReadAccess(String projectId) {
        String key = "crm.read." + projectId;
        if (CallerToken.remembered(key).isPresent()) {
            return;
        }
        JsonNode edition = flowMat.get("/projects/{projectId}/edition", projectId);
        if (!edition.path("erp").asBoolean(true)) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                "This project's edition leaves out ERP; the project owner can turn it on in the project settings.");
        }
        CallerToken.remember(key, Boolean.TRUE);
    }

    @Override
    public void requireProjectWriteAccess(String projectId) {
        requireProjectReadAccess(projectId);
        String userId = requireCurrentUserId();
        for (JsonNode member : flowMat.get("/project-members?projectId={projectId}", projectId)) {
            if (userId.equals(member.path("userId").asText()) && WRITE_ROLES.contains(member.path("projectRole").asText("")
                .toLowerCase(Locale.ROOT))) {
                return;
            }
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "Project write access is required.");
    }
}
