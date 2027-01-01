package org.myweb.flowmat.crm.repository;

import java.util.Collection;
import java.util.List;
import org.myweb.flowmat.crm.domain.entity.OpportunityLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OpportunityLineRepository extends JpaRepository<OpportunityLine, String> {
    List<OpportunityLine> findAllByOpportunityIdInOrderByLineNo(Collection<String> opportunityIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from OpportunityLine l where l.opportunityId = :id")
    void deleteAllOfOpportunity(@Param("id") String opportunityId);
}
