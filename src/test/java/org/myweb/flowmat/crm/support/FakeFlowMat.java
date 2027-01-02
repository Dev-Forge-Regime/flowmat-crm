package org.myweb.flowmat.crm.support;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.MemberView;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.access.ProjectView;
import org.myweb.flowmat.crm.flowmat.SalesOrderQuery;
import org.myweb.flowmat.crm.flowmat.SalesOrderView;
import org.myweb.flowmat.crm.flowmat.http.CallerToken;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * FlowMat in memory, in place of its HTTP API: projects with members' roles, partners, items and sales orders. The bearer token is the
 * user's id. It refuses as FlowMat does: 401 without a token, 404 for an unknown project, 403 for a non-member or too low a role.
 */
public class FakeFlowMat {
    private static final Set<String> WRITE_ROLES = Set.of("owner", "editor");

    private final Map<String, Map<String, String>> members = new ConcurrentHashMap<>();
    private final Map<String, PartnerView> partnerRows = new ConcurrentHashMap<>();
    private final Map<String, ItemView> itemRows = new ConcurrentHashMap<>();
    private final Map<String, ItemView> deletedItems = new ConcurrentHashMap<>();
    private final Map<String, SalesOrderView> orders = new ConcurrentHashMap<>();

    public void project(String projectId, String ownerId) {
        members.computeIfAbsent(projectId, id -> new ConcurrentHashMap<>()).put(ownerId, "owner");
    }

    public void member(String projectId, String userId, String role) {
        members.get(projectId).put(userId, role);
    }

    public void partner(String projectId, String partnerId, String name, boolean customer) {
        partnerRows.put(partnerId, new PartnerView(partnerId, projectId, name, customer, true));
    }

    public void item(String projectId, String itemId, String code) {
        itemRows.put(itemId, new ItemView(itemId, projectId, code, code.toLowerCase(), "EA"));
    }

    /** FlowMat no longer lists the item. */
    public void deleteItem(String itemId) {
        deletedItems.put(itemId, itemRows.remove(itemId));
    }

    public void order(String projectId, String salesOrderId, String number, String status, String partnerId) {
        orders.put(salesOrderId, new SalesOrderView(salesOrderId, projectId, number, status, partnerId));
    }

    /** The real one is asked over HTTP: doing so inside a transaction would hold a connection, and maybe a lock, for as long as it takes. */
    private static void asked() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("FlowMat was asked inside a database transaction.");
        }
    }

    private String role(String projectId) {
        String user = currentUser.requireId();
        Map<String, String> roles = members.get(projectId);
        if (roles == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        String role = roles.get(user);
        if (role == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return role;
    }

    /** FlowMat's answers on who is signed in and what they may do. */
    public final CurrentUser currentUser = () -> {
        asked();
        return CallerToken.current().map(header -> header.substring(7).trim()).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    };

    public final ProjectAccess projectAccess = new ProjectAccess() {
        @Override
        public List<ProjectView> projects() {
            String user = currentUser.requireId();
            return members.entrySet().stream().filter(one -> one.getValue().containsKey(user))
                .map(one -> new ProjectView(one.getKey(), one.getKey())).toList();
        }

        @Override
        public List<MemberView> members(String projectId) {
            role(projectId);
            return members.get(projectId).entrySet().stream().map(one -> new MemberView(one.getKey(), null, one.getValue())).toList();
        }

        @Override
        public void requireProjectReadAccess(String projectId) {
            role(projectId);
        }

        @Override
        public void requireProjectWriteAccess(String projectId) {
            if (!WRITE_ROLES.contains(role(projectId))) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
        }
    };

    /** FlowMat's partners. */
    public final PartnerQuery partners = new PartnerQuery() {
        @Override
        public Optional<PartnerView> find(String projectId, String partnerId) {
            asked();
            return Optional.ofNullable(partnerRows.get(partnerId)).filter(one -> one.projectId().equals(projectId));
        }

        @Override
        public List<PartnerView> list(String projectId) {
            asked();
            return partnerRows.values().stream().filter(one -> one.projectId().equals(projectId)).toList();
        }
    };

    /** FlowMat's items. */
    public final ItemQuery items = new ItemQuery() {
        @Override
        public Optional<ItemView> find(String projectId, String itemId) {
            asked();
            return Optional.ofNullable(itemRows.get(itemId)).filter(one -> one.projectId().equals(projectId));
        }

        @Override
        public Map<String, ItemView> findAll(String projectId, Collection<String> itemIds) {
            Map<String, ItemView> found = new HashMap<>();
            itemIds.forEach(id -> find(projectId, id).ifPresent(one -> found.put(id, one)));
            return found;
        }

        @Override
        public Map<String, ItemView> names(String projectId, Collection<String> itemIds) {
            Map<String, ItemView> found = findAll(projectId, itemIds);
            itemIds.stream().map(deletedItems::get).filter(one -> one != null && one.projectId().equals(projectId))
                .forEach(one -> found.put(one.itemId(), new ItemView(one.itemId(), projectId, one.itemCode(), one.itemName(), null)));
            return found;
        }
    };

    /** FlowMat's sales orders. */
    public final SalesOrderQuery salesOrders = (projectId, salesOrderId) -> {
        asked();
        return Optional.ofNullable(orders.get(salesOrderId)).filter(one -> one.projectId().equals(projectId));
    };
}
