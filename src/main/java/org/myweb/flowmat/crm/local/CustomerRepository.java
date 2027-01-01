package org.myweb.flowmat.crm.local;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, String> {
    List<Customer> findAllByProjectId(String projectId);

    @Query("select c from Customer c where c.projectId = :project and lower(c.customerName) = lower(:name)")
    Optional<Customer> findByName(@Param("project") String projectId, @Param("name") String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.customerId = :id")
    Optional<Customer> findForUpdate(@Param("id") String customerId);

    /** Holds a lock on a key until the transaction ends; a project's customer names are taken one at a time. */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext(:key))", nativeQuery = true)
    Integer lockKey(@Param("key") String key);
}
