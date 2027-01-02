package org.myweb.flowmat.crm.flowmat;

/** What CRM needs to know of a FlowMat partner: who it is and whether it is a customer. */
public record PartnerView(String partnerId, String projectId, String partnerName, boolean customer, boolean active) {
}
