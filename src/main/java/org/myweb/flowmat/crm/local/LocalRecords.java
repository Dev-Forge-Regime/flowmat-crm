package org.myweb.flowmat.crm.local;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.flowmat.SalesOrderQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/** Without an ERP: partners are this service's customers, and there are no items or quotes to point at. */
@Configuration
@ConditionalOnProperty(name = "crm.master", havingValue = CrmMaster.LOCAL)
public class LocalRecords {

    @Component
    @ConditionalOnProperty(name = "crm.master", havingValue = CrmMaster.LOCAL)
    @RequiredArgsConstructor
    static class LocalPartnerQuery implements PartnerQuery {
        private final CustomerRepository customers;
        private final CustomerMerges merges;

        @Override
        public void hold(String partnerId) {
            merges.hold(partnerId);
        }

        @Override
        public Optional<PartnerView> find(String projectId, String partnerId) {
            return customers.findById(partnerId).filter(one -> one.getProjectId().equals(projectId)).map(LocalPartnerQuery::view);
        }

        @Override
        public List<PartnerView> list(String projectId) {
            return customers.findAllByProjectId(projectId).stream().map(LocalPartnerQuery::view).toList();
        }

        private static PartnerView view(Customer one) {
            return new PartnerView(one.getCustomerId(), one.getProjectId(), one.getCustomerName(), true, one.isActive());
        }
    }

    @Bean
    ItemQuery noItems() {
        return new ItemQuery() {
            @Override
            public Optional<ItemView> find(String projectId, String itemId) {
                return Optional.empty();
            }

            @Override
            public Map<String, ItemView> findAll(String projectId, Collection<String> itemIds) {
                return Map.of();
            }

            @Override
            public Map<String, ItemView> names(String projectId, Collection<String> itemIds) {
                return Map.of();
            }
        };
    }

    @Bean
    SalesOrderQuery noSalesOrders() {
        return (projectId, salesOrderId) -> Optional.empty();
    }
}
