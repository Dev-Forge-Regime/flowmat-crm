package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Items from FlowMat's {@code GET /items?projectId=}, with their unit's code from {@code GET /units}. The project's items are read
 * once per request, however many lines point at them.
 */
@Component
@ConditionalOnProperty(name = "crm.master", havingValue = CrmMaster.ERP, matchIfMissing = true)
@RequiredArgsConstructor
public class HttpItemQuery implements ItemQuery {
    private final FlowMatClient flowMat;

    @Override
    public Optional<ItemView> find(String projectId, String itemId) {
        return Optional.ofNullable(items(projectId).get(itemId));
    }

    @Override
    public Map<String, ItemView> findAll(String projectId, Collection<String> itemIds) {
        if (itemIds.isEmpty()) {
            return Map.of();
        }
        Map<String, ItemView> found = new HashMap<>(items(projectId));
        found.keySet().retainAll(itemIds);
        return found;
    }

    private Map<String, ItemView> items(String projectId) {
        String key = "crm.items." + projectId;
        if (CallerToken.remembered(key).orElse(null) instanceof Items known) {
            return known.byId();
        }
        Map<String, String> unitCodes = new HashMap<>();
        for (JsonNode unit : flowMat.get("/units?includeInactive=true")) {
            unitCodes.put(unit.path("unitId").asText(), unit.path("unitCode").asText(null));
        }
        Map<String, ItemView> byId = new HashMap<>();
        for (JsonNode item : flowMat.get("/items?projectId={projectId}", projectId)) {
            byId.put(item.path("itemId").asText(), new ItemView(item.path("itemId").asText(), item.path("projectId").asText(),
                item.path("itemCode").asText(null), item.path("itemName").asText(null), unitCodes.get(item.path("unitId").asText(""))));
        }
        CallerToken.remember(key, new Items(Map.copyOf(byId)));
        return byId;
    }

    private record Items(Map<String, ItemView> byId) {
    }
}
