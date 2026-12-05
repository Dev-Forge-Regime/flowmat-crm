package org.myweb.flowmat.crm.flowmat;

import java.util.List;
import java.util.Optional;

/** FlowMat's partners, which contacts, activities and opportunities point at by id. Callers check access to the project first. */
public interface PartnerQuery {

    /** The partner with this id in this project; empty when there is none, or it belongs to another project. */
    Optional<PartnerView> find(String projectId, String partnerId);

    /** All of a project's partners, switched-off ones too, in no particular order. */
    List<PartnerView> list(String projectId);
}
