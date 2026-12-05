package org.myweb.flowmat.crm.repository;

import java.util.List;
import org.myweb.flowmat.crm.domain.entity.CrmActivity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CrmActivityRepository extends JpaRepository<CrmActivity, String> {
    List<CrmActivity> findAllByProjectId(String projectId);
}
