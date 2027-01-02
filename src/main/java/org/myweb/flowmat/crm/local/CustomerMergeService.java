package org.myweb.flowmat.crm.local;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.CreateRequests;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.local.CustomerMergeResponse.Details;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Makes one customer of two that are the same company (V9), where customers are kept here; an ERP's are the ERP's to merge. Everything that
 * keeps the merged one's id moves: its deals, contacts and activities, with their next steps. Two contacts who are one person stay two, for
 * the contact merge. There is no undoing it, but everything needed to put it right by hand is kept.
 */
@Service
@RequiredArgsConstructor
public class CustomerMergeService {

    private record Field(String name, Function<Customer, String> get, BiConsumer<Customer, String> set) {
    }

    private static final List<Field> FIELDS = List.of(new Field("customerName", Customer::getCustomerName, Customer::setCustomerName),
        new Field("businessNumber", Customer::getBusinessNumber, Customer::setBusinessNumber),
        new Field("phone", Customer::getPhone, Customer::setPhone), new Field("email", Customer::getEmail, Customer::setEmail));

    private final CustomerService service;
    private final CustomerRepository customers;
    private final CustomerMerges merges;
    private final CreateRequests requests;
    private final ProjectAccess access;
    private final CurrentUser user;
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public CustomerResponse merge(CustomerMergeRequest request) {
        service.requireLocal();
        if (request == null) {
            throw Fields.bad("Send the two customers.");
        }
        String keptId = Fields.required(request.keptId(), "keptId");
        String mergedId = Fields.required(request.mergedId(), "mergedId");
        String project = customers.findById(keptId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND)).getProjectId();
        access.requireProjectWriteAccess(project);
        if (keptId.equals(mergedId)) {
            throw Fields.bad("Choose two different customers.");
        }
        String userId = user.requireId();
        requests.once(project, request.requestId(), "customer_merge", request, () -> {
            // Locked in the order of their ids, so that the same two merged both ways at once do not deadlock.
            Stream.of(keptId, mergedId).sorted().forEach(customers::findForUpdate);
            Customer kept = locked(keptId, project);
            Customer merged = locked(mergedId, project);
            merges.requireNotMerged(keptId);
            merges.requireNotMerged(mergedId);
            if (merges.hasTakenIn(mergedId)) {
                throw new BusinessException(ErrorCode.CONFLICT, "The customer " + merged.getCustomerName() + " has another merged into it; keep that one instead.");
            }
            requireVersion(kept, request.keptVersion());
            requireVersion(merged, request.mergedVersion());
            String keptBefore = json(details(kept));
            String mergedBefore = json(details(merged));
            OffsetDateTime now = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
            service.lockNames(project);
            String keptName = kept.getCustomerName();
            List<String> values = FIELDS.stream().map(field -> chosen(field, kept, merged, request.choices())).toList();
            if (!values.get(0).equals(keptName)) {
                // A name is taken once in a project, so the two change places: both stay known, and neither can be added again. The merged
                // one gives its name up before the kept one changes at all, as one flush writes both in an order of its own.
                merged.setCustomerName(mergedId);
                customers.saveAndFlush(merged);
            }
            for (int i = 0; i < FIELDS.size(); i++) {
                FIELDS.get(i).set().accept(kept, values.get(i));
            }
            kept.setActive(kept.isActive() || merged.isActive());
            merged.setActive(false);
            for (Customer one : List.of(kept, merged)) {
                one.setVersion(one.getVersion() + 1);
                one.setUpdatedBy(userId);
                one.setUpdatedAt(now);
            }
            customers.saveAllAndFlush(List.of(kept, merged));
            if (!values.get(0).equals(keptName)) {
                merged.setCustomerName(keptName);
                customers.saveAndFlush(merged);
            }
            // Contacts, then deals, then activities, each in the order of their ids, as others lock them. A deal's version goes up, as a form
            // open on it has the other customer; when it was last changed stays, as the month it was won in may be read from that.
            List<String> contacts = move("crm_contact", "contact_id", "", keptId, mergedId);
            List<String> deals = move("opportunity", "opportunity_id", ", version = version + 1", keptId, mergedId);
            List<String> activities = move("crm_activity", "activity_id", "", keptId, mergedId);
            jdbc.sql("""
                    insert into crm_customer_merge (merged_id, kept_id, project_id, merged_before, kept_before, opportunity_ids, contact_ids, activity_ids,
                        merged_by, merged_at)
                    values (:merged, :kept, :project, cast(:mergedBefore as jsonb), cast(:keptBefore as jsonb), cast(:deals as varchar[]),
                        cast(:contacts as varchar[]), cast(:activities as varchar[]), :by, :at)
                    """)
                .param("merged", mergedId).param("kept", keptId).param("project", project).param("mergedBefore", mergedBefore)
                .param("keptBefore", keptBefore).param("deals", deals.toArray(String[]::new)).param("contacts", contacts.toArray(String[]::new))
                .param("activities", activities.toArray(String[]::new)).param("by", userId).param("at", now).update();
            return keptId;
        });
        return service.one(keptId);
    }

    /** Gives every row of the merged customer to the kept one; the names are this class's own. */
    private List<String> move(String table, String id, String also, String keptId, String mergedId) {
        jdbc.sql("select " + id + " from " + table + " where partner_id = :merged order by " + id + " for update").param("merged", mergedId)
            .query(String.class).list();
        return jdbc.sql("update " + table + " set partner_id = :kept" + also + " where partner_id = :merged returning " + id)
            .param("kept", keptId).param("merged", mergedId).query(String.class).list();
    }

    /** What a merge of this customer into another would move. */
    public CustomerHoldings holdings(String customerId) {
        Customer customer = readable(customerId);
        return new CustomerHoldings(count("opportunity", customer), count("crm_contact", customer), count("crm_activity", customer));
    }

    private long count(String table, Customer customer) {
        return jdbc.sql("select count(*) from " + table + " where project_id = :project and partner_id = :id").param("project", customer.getProjectId())
            .param("id", customer.getCustomerId()).query(Long.class).single();
    }

    /** The merges into this customer, newest first. */
    public List<CustomerMergeResponse> mergesInto(String customerId) {
        readable(customerId);
        record Row(String mergedId, String merged, String kept, String by, OffsetDateTime at) {
        }
        return jdbc.sql("select * from crm_customer_merge where kept_id = :kept order by merged_at desc, merged_id").param("kept", customerId)
            .query((row, at) -> new Row(row.getString("merged_id"), row.getString("merged_before"), row.getString("kept_before"), row.getString("merged_by"),
                row.getObject("merged_at", OffsetDateTime.class))).list().stream()
            .map(one -> new CustomerMergeResponse(one.mergedId(), details(one.merged()), details(one.kept()),
                moved(one.mergedId(), "opportunity", "opportunity_id", "opportunity_ids", "r.opportunity_number", (row, at) -> new CustomerMergeResponse.Deal(
                    row.getString("opportunity_id"), row.getString("opportunity_number"), row.getString("title"))),
                moved(one.mergedId(), "crm_contact", "contact_id", "contact_ids", "r.contact_name", (row, at) -> new CustomerMergeResponse.Contact(
                    row.getString("contact_id"), row.getString("contact_name"))),
                moved(one.mergedId(), "crm_activity", "activity_id", "activity_ids", "r.happened_on desc", (row, at) -> new CustomerMergeResponse.Activity(
                    row.getString("activity_id"), row.getObject("happened_on", LocalDate.class), row.getString("summary"))),
                one.by(), one.at())).toList();
    }

    private <T> List<T> moved(String mergedId, String table, String id, String ids, String order, RowMapper<T> row) {
        return jdbc.sql("select r.* from crm_customer_merge m join " + table + " r on r." + id + " = any(m." + ids + ") where m.merged_id = :merged order by "
            + order + ", r." + id).param("merged", mergedId).query(row).list();
    }

    private Customer readable(String customerId) {
        service.requireLocal();
        Customer customer = customers.findById(customerId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectReadAccess(customer.getProjectId());
        return customer;
    }

    private Customer locked(String customerId, String project) {
        return customers.findById(customerId).filter(one -> one.getProjectId().equals(project))
            .orElseThrow(() -> Fields.bad("Choose two customers of this project."));
    }

    private static void requireVersion(Customer customer, Long expected) {
        if (expected == null || expected != customer.getVersion()) {
            throw new BusinessException(ErrorCode.CONFLICT, "The customer changed since it was opened; reload it and try again.");
        }
    }

    /** What the kept customer will have: what the two share, what only one has, or what the person chose. */
    private static String chosen(Field field, Customer kept, Customer merged, Map<String, String> choices) {
        String mine = field.get().apply(kept);
        String other = field.get().apply(merged);
        if (other == null || other.equals(mine)) {
            return mine;
        }
        if (mine == null) {
            return other;
        }
        String choice = choices == null ? null : choices.get(field.name());
        if ("kept".equals(choice)) {
            return mine;
        }
        if ("merged".equals(choice)) {
            return other;
        }
        throw Fields.bad("Both customers have " + field.name() + "; say which to keep.");
    }

    private static Details details(Customer one) {
        return new Details(one.getCustomerName(), BusinessNumber.formatted(one.getBusinessNumber()), one.getPhone(), one.getEmail(), one.isActive());
    }

    private Details details(String json) {
        try {
            return mapper.readValue(json, Details.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String json(Details details) {
        try {
            return mapper.writeValueAsString(details);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
