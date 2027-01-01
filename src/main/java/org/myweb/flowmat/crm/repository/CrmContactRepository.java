package org.myweb.flowmat.crm.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.myweb.flowmat.crm.domain.entity.CrmContact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CrmContactRepository extends JpaRepository<CrmContact, String> {
    List<CrmContact> findAllByProjectId(String projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CrmContact c where c.contactId = :id")
    Optional<CrmContact> findForUpdate(@Param("id") String contactId);
}
