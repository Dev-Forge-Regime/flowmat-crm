package org.myweb.flowmat.crm.support;

import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.flowmat.SalesOrderQuery;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Boots the service against a throwaway Postgres (never FlowMat's development or production database), with FlowMat replaced by
 * {@link FakeFlowMat}. The container is started once per JVM.
 */
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate",
    // Never called: FakeFlowMat stands in for the HTTP adapters.
    "flowmat.api.base-url=http://127.0.0.1:9",
})
@Import(IntegrationTestSupport.FakeFlowMatConfig.class)
public abstract class IntegrationTestSupport {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @TestConfiguration
    static class FakeFlowMatConfig {
        @Bean
        FakeFlowMat fakeFlowMat() {
            return new FakeFlowMat();
        }

        @Bean
        @Primary
        CurrentUser fakeCurrentUser(FakeFlowMat flowMat) {
            return flowMat.currentUser;
        }

        @Bean
        @Primary
        ProjectAccess fakeProjectAccess(FakeFlowMat flowMat) {
            return flowMat.projectAccess;
        }

        @Bean
        @Primary
        PartnerQuery fakePartnerQuery(FakeFlowMat flowMat) {
            return flowMat.partners;
        }

        @Bean
        @Primary
        ItemQuery fakeItemQuery(FakeFlowMat flowMat) {
            return flowMat.items;
        }

        @Bean
        @Primary
        SalesOrderQuery fakeSalesOrderQuery(FakeFlowMat flowMat) {
            return flowMat.salesOrders;
        }
    }
}
