package org.myweb.flowmat.crm.flowmat;

/** What an opportunity shows of its quote: its number, its status (quote, confirmed or cancelled) and its customer. */
public record SalesOrderView(String salesOrderId, String projectId, String orderNumber, String status, String partnerId) {
}
