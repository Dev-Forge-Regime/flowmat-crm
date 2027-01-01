package org.myweb.flowmat.crm.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.myweb.flowmat.crm.domain.entity.CrmActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrmActivityRepository extends JpaRepository<CrmActivity, String>, JpaSpecificationExecutor<CrmActivity> {
    /** The day each of these deals was last in touch; a deal with no activity is left out. */
    @Query("select a.opportunityId as opportunityId, max(a.happenedOn) as lastOn from CrmActivity a "
        + "where a.projectId = :project and a.opportunityId in :ids group by a.opportunityId")
    List<LastActivity> lastActivities(@Param("project") String projectId, @Param("ids") Collection<String> opportunityIds);

    interface LastActivity {
        String getOpportunityId();

        LocalDate getLastOn();
    }

    /** Next steps not done yet. */
    List<CrmActivity> findAllByProjectIdAndNextStepIsNotNullAndNextStepDoneAtIsNull(String projectId);
}
