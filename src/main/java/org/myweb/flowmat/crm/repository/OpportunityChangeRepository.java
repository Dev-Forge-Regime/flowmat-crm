package org.myweb.flowmat.crm.repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.myweb.flowmat.crm.domain.entity.OpportunityChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OpportunityChangeRepository extends JpaRepository<OpportunityChange, String> {
    List<OpportunityChange> findAllByOpportunityIdOrderByChangedAtDescFieldAsc(String opportunityId);

    /** When each of these deals last came to the stage it is at; one with no such change kept is left out. */
    @Query("select c.opportunityId as opportunityId, max(c.changedAt) as since from OpportunityChange c, Opportunity o "
        + "where o.opportunityId = c.opportunityId and c.field = 'stage' and c.newValue = o.stage and c.opportunityId in :ids group by c.opportunityId")
    List<StageSince> stagesSince(@Param("ids") Collection<String> opportunityIds);

    interface StageSince {
        String getOpportunityId();

        OffsetDateTime getSince();
    }
}
