package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Partners from FlowMat's {@code GET /partners/{id}} and {@code GET /partners?projectId=&includeInactive=true}. */
@Component
@ConditionalOnProperty(name = "crm.master", havingValue = CrmMaster.ERP, matchIfMissing = true)
@RequiredArgsConstructor
public class HttpPartnerQuery implements PartnerQuery {
    private final FlowMatClient flowMat;

    @Override
    public Optional<PartnerView> find(String projectId, String partnerId) {
        try {
            PartnerView partner = view(flowMat.get("/partners/{partnerId}", partnerId));
            return projectId.equals(partner.projectId()) ? Optional.of(partner) : Optional.empty();
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.NOT_FOUND || e.getErrorCode() == ErrorCode.FORBIDDEN) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public List<PartnerView> list(String projectId) {
        String key = "crm.partners." + projectId;
        Object known = CallerToken.remembered(key).orElse(null);
        if (known instanceof List<?> partners) {
            return partners.stream().map(PartnerView.class::cast).toList();
        }
        List<PartnerView> partners = new ArrayList<>();
        for (JsonNode one : flowMat.get("/partners?projectId={projectId}&includeInactive=true", projectId)) {
            partners.add(view(one));
        }
        CallerToken.remember(key, List.copyOf(partners));
        return partners;
    }

    static PartnerView view(JsonNode node) {
        return new PartnerView(node.path("partnerId").asText(), node.path("projectId").asText(), node.path("partnerName").asText(),
            node.path("customer").asBoolean(false), node.path("active").asBoolean(true));
    }
}
