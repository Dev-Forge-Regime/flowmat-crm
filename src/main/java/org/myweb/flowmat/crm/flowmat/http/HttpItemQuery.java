package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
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
    /** As many ids as FlowMat takes at a time. */
    private static final int MAX_LOOKUP = 100;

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

    @Override
    public Map<String, ItemView> names(String projectId, Collection<String> itemIds) {
        Map<String, ItemView> found = new HashMap<>(findAll(projectId, itemIds));
        List<String> missing = itemIds.stream().filter(id -> !found.containsKey(id)).distinct().sorted().toList();
        for (int from = 0; from < missing.size(); from += MAX_LOOKUP) {
            deleted(projectId, missing.subList(from, Math.min(from + MAX_LOOKUP, missing.size()))).forEach(one -> found.put(one.itemId(), one));
        }
        return found;
    }

    /** From {@code GET /items/lookup} (FlowMat API 2.34.0). An older FlowMat has no such path and answers 404; the names stay unknown then. */
    private List<ItemView> deleted(String projectId, List<String> itemIds) {
        String key = "crm.items.deleted." + projectId + "." + String.join(",", itemIds);
        if (CallerToken.remembered(key).orElse(null) instanceof Deleted known) {
            return known.items();
        }
        List<ItemView> items = new ArrayList<>();
        try {
            for (JsonNode item : flowMat.get("/items/lookup?projectId={projectId}&itemIds={itemIds}", projectId, String.join(",", itemIds))) {
                items.add(new ItemView(item.path("itemId").asText(), projectId, item.path("itemCode").asText(null), item.path("itemName").asText(null), null));
            }
        } catch (BusinessException e) {
            if (e.getErrorCode() != ErrorCode.NOT_FOUND) {
                throw e;
            }
        }
        CallerToken.remember(key, new Deleted(List.copyOf(items)));
        return items;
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

    private record Deleted(List<ItemView> items) {
    }

    private record Items(Map<String, ItemView> byId) {
    }
}
