package org.myweb.flowmat.crm.flowmat;

/** What an opportunity's line shows of a FlowMat item; {@code unitCode} is null when the item has no unit. */
public record ItemView(String itemId, String projectId, String itemCode, String itemName, String unitCode) {
}
