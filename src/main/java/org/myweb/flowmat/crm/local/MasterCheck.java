package org.myweb.flowmat.crm.local;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Stops the service from starting on records of the other master. Changing {@code crm.master} alone would leave every deal pointing at
 * a customer the new master does not know; matching the two (FlowMat ADR-081 decision 4) is not built yet.
 */
@Component
@RequiredArgsConstructor
public class MasterCheck implements ApplicationRunner {
    private final CrmMaster master;
    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        String strangers = master.local()
            ? "select exists (select 1 from (select partner_id from opportunity union select partner_id from crm_contact "
                + "union select partner_id from crm_activity) used where not exists (select 1 from crm_customer c where c.customer_id = used.partner_id))"
            : "select exists (select 1 from crm_customer)";
        if (Boolean.TRUE.equals(jdbc.queryForObject(strangers, Boolean.class))) {
            throw new IllegalStateException("crm.master is " + master.name() + ", but this database holds records made with "
                + (master.local() ? CrmMaster.ERP : CrmMaster.LOCAL) + ". Set CRM_MASTER back; moving between the two is not supported yet "
                + "(docs/adr/ADR-003-standalone.md).");
        }
    }
}
