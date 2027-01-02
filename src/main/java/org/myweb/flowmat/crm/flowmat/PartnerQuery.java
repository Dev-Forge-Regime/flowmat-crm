package org.myweb.flowmat.crm.flowmat;

import java.util.List;
import java.util.Optional;

/** FlowMat's partners, which contacts, activities and opportunities point at by id. Callers check access to the project first. */
public interface PartnerQuery {

    /** The partner with this id in this project; empty when there is none, or it belongs to another project. */
    Optional<PartnerView> find(String projectId, String partnerId);

    /** All of a project's partners, switched-off ones too, in no particular order. */
    List<PartnerView> list(String projectId);

    /**
     * Called first in a transaction that writes something to a partner: keeps it there until the transaction ends, or refuses one that is
     * another one now. An ERP's partners are not held: nothing is moved between them here.
     */
    default void hold(String partnerId) {
    }
}
