package org.myweb.flowmat.crm.repository;

import java.util.List;
import org.myweb.flowmat.crm.domain.entity.OpportunityChange;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OpportunityChangeRepository extends JpaRepository<OpportunityChange, String> {
    List<OpportunityChange> findAllByOpportunityIdOrderByChangedAtDescFieldAsc(String opportunityId);
}
