package org.myweb.flowmat.crm.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.myweb.flowmat.crm.domain.entity.CrmActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrmActivityRepository extends JpaRepository<CrmActivity, String>, JpaSpecificationExecutor<CrmActivity> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CrmActivity a where a.activityId = :id")
    Optional<CrmActivity> findForUpdate(@Param("id") String activityId);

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
