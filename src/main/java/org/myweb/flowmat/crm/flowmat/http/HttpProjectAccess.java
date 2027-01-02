package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.MemberView;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.access.ProjectView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.springframework.stereotype.Component;

/**
 * Project access from FlowMat's API, by FlowMat's own rules: {@code GET /projects} for the list;
 * {@code GET /projects/{id}/edition} for reading, which FlowMat refuses to a non-member and whose ERP flag says whether the
 * project's edition includes CRM (FlowMat ADR-059); {@code GET /project-members?projectId=} for the caller's role. Answers are
 * kept for the rest of the request.
 */
@Component
@RequiredArgsConstructor
public class HttpProjectAccess implements ProjectAccess {
    static final Set<String> WRITE_ROLES = Set.of("owner", "editor");

    private final FlowMatClient flowMat;
    private final CurrentUser user;
    private final CrmMaster master;

    @Override
    public List<ProjectView> projects() {
        List<ProjectView> found = new ArrayList<>();
        for (JsonNode one : flowMat.get("/projects")) {
            found.add(new ProjectView(one.path("projectId").asText(), one.path("projectName").asText()));
        }
        return found;
    }

    @Override
    public List<MemberView> members(String projectId) {
        requireProjectReadAccess(projectId);
        String key = "crm.members." + projectId;
        if (CallerToken.remembered(key).orElse(null) instanceof Members known) {
            return known.list();
        }
        List<MemberView> found = new ArrayList<>();
        for (JsonNode one : flowMat.get("/project-members?projectId={projectId}", projectId)) {
            if ("active".equalsIgnoreCase(one.path("memberStatus").asText("active"))) {
                found.add(new MemberView(one.path("userId").asText(), one.path("userName").asText(null), one.path("projectRole").asText("").toLowerCase(Locale.ROOT)));
            }
        }
        CallerToken.remember(key, new Members(List.copyOf(found)));
        return found;
    }

    private record Members(List<MemberView> list) {
    }

    @Override
    public void requireProjectReadAccess(String projectId) {
        String key = "crm.read." + projectId;
        if (CallerToken.remembered(key).isPresent()) {
            return;
        }
        JsonNode edition = flowMat.get("/projects/{projectId}/edition", projectId);
        // Without an ERP this service stands alone, whatever modules of FlowMat the project has on.
        if (!master.local() && !edition.path("erp").asBoolean(true)) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                "This project's edition leaves out ERP; the project owner can turn it on in the project settings.");
        }
        CallerToken.remember(key, Boolean.TRUE);
    }

    @Override
    public void requireProjectWriteAccess(String projectId) {
        requireProjectReadAccess(projectId);
        String userId = user.requireId();
        if (members(projectId).stream().anyMatch(one -> one.userId().equals(userId) && WRITE_ROLES.contains(one.role()))) {
            return;
        }
        throw new BusinessException(ErrorCode.FORBIDDEN, "Project write access is required.");
    }
}
