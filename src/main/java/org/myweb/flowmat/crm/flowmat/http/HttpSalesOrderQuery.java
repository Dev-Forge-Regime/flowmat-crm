package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.SalesOrderQuery;
import org.myweb.flowmat.crm.flowmat.SalesOrderView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Sales orders from FlowMat's {@code GET /sales-orders/{id}}, each once per request. */
@Component
@ConditionalOnProperty(name = "crm.master", havingValue = CrmMaster.ERP, matchIfMissing = true)
@RequiredArgsConstructor
public class HttpSalesOrderQuery implements SalesOrderQuery {
    private final FlowMatClient flowMat;

    @Override
    public Optional<SalesOrderView> find(String projectId, String salesOrderId) {
        String key = "crm.order." + salesOrderId;
        if (CallerToken.remembered(key).orElse(null) instanceof SalesOrderView known && projectId.equals(known.projectId())) {
            return Optional.of(known);
        }
        try {
            JsonNode node = flowMat.get("/sales-orders/{salesOrderId}", salesOrderId);
            SalesOrderView order = new SalesOrderView(node.path("salesOrderId").asText(), node.path("projectId").asText(),
                node.path("orderNumber").asText(), node.path("status").asText(), node.path("partnerId").asText());
            CallerToken.remember(key, order);
            return projectId.equals(order.projectId()) ? Optional.of(order) : Optional.empty();
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.NOT_FOUND || e.getErrorCode() == ErrorCode.FORBIDDEN) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
