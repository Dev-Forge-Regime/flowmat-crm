package org.myweb.flowmat.crm.flowmat;

import java.util.Optional;

/** FlowMat's quotes and sales orders, which an opportunity links by id (FlowMat ADR-060 decision 5). */
public interface SalesOrderQuery {

    /** The sales order with this id in this project; empty when there is none, or it belongs to another project. */
    Optional<SalesOrderView> find(String projectId, String salesOrderId);
}
