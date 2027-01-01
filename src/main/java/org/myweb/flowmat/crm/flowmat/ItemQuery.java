package org.myweb.flowmat.crm.flowmat;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** FlowMat's items, which an opportunity's lines point at by id (FlowMat ADR-060 decision 8). Callers check access first. */
public interface ItemQuery {

    /** The item if it exists, is not deleted and belongs to the project. */
    Optional<ItemView> find(String projectId, String itemId);

    /** The project's items with these ids; those FlowMat does not list (deleted ones too) are left out. Nothing is asked without ids. */
    Map<String, ItemView> findAll(String projectId, Collection<String> itemIds);
}
