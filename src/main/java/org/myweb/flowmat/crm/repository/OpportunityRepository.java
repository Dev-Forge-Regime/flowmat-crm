package org.myweb.flowmat.crm.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.myweb.flowmat.crm.domain.entity.Opportunity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OpportunityRepository extends JpaRepository<Opportunity, String>, JpaSpecificationExecutor<Opportunity> {
    long countByProjectId(String projectId);

    Optional<Opportunity> findBySalesOrderId(String salesOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Opportunity o where o.opportunityId = :id")
    Optional<Opportunity> findForUpdate(@Param("id") String opportunityId);

    /** Locked in the order of their ids, so that two such changes wait for each other rather than deadlock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Opportunity o where o.opportunityId in :ids order by o.opportunityId")
    List<Opportunity> findAllForUpdate(@Param("ids") Collection<String> opportunityIds);

    /** Holds a lock on a key until the transaction ends; a project's opportunity numbers are handed out one at a time. */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext(:key))", nativeQuery = true)
    Integer lockKey(@Param("key") String key);
}
