package org.myweb.flowmat.crm.local;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.CreateRequests;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.global.IdGenerator;
import org.myweb.flowmat.crm.global.ImportResponse;
import org.myweb.flowmat.crm.global.ImportResponse.Row;
import org.myweb.flowmat.crm.global.ImportResponse.Status;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The customers this service keeps itself without an ERP (docs/adr/ADR-003-standalone.md). With one, every call is
 * refused. Access is asked for over HTTP, so before the transaction that locks and writes.
 */
@Service
@RequiredArgsConstructor
public class CustomerService {
    private static final String NAMES = "crm_customer|";

    private final CustomerRepository customers;
    private final CrmMaster master;
    private final ProjectAccess access;
    private final CurrentUser user;
    private final IdGenerator ids;
    private final TransactionTemplate transaction;
    private final CreateRequests requests;
    private final CustomerMerges merges;

    /** The project's customers, switched-off ones too, by name. */
    public List<CustomerResponse> list(String projectId) {
        requireLocal();
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> into = merges.of(project);
        return customers.findAllByProjectId(project).stream()
            .sorted(Comparator.comparing(Customer::getCustomerName, String.CASE_INSENSITIVE_ORDER).thenComparing(Customer::getCustomerId))
            .map(one -> response(one, into.get(one.getCustomerId()))).toList();
    }

    public CustomerResponse add(CustomerRequest request) {
        requireLocal();
        if (request == null) {
            throw Fields.bad("Send the customer.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        Customer customer = blank(project, user.requireId());
        String customerId = requests.once(project, request.requestId(), "customer", request, () -> {
            fill(customer, request);
            return customers.saveAndFlush(customer).getCustomerId();
        });
        return one(customerId);
    }

    /** One customer as it is now; the caller has checked who asks. */
    CustomerResponse one(String customerId) {
        Customer found = customers.findById(customerId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return response(found, merges.of(found.getProjectId()).get(customerId));
    }

    /** Names are taken and given up one transaction at a time; after any customer's row is locked. */
    void lockNames(String project) {
        customers.lockKey(NAMES + project);
    }

    private Customer blank(String project, String userId) {
        Customer customer = new Customer();
        customer.setCustomerId(ids.generate());
        customer.setProjectId(project);
        customer.setActive(true);
        customer.setCreatedBy(userId);
        customer.setCreatedAt(OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS));
        return customer;
    }

    /** Many customers at once, all or none. One whose name is here already is skipped, as is
     * one that was merged into another; a shared business number is only pointed out, with who has it now. */
    public ImportResponse importRows(CustomerImportRequest request) {
        requireLocal();
        if (request == null) {
            throw Fields.bad("Send the customers.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        ImportResponse.requireRows(request.rows());
        String userId = user.requireId();
        return transaction.execute(status -> {
            customers.lockKey(NAMES + project);
            Map<String, Customer> byName = new HashMap<>();
            Map<String, Customer> byNumber = new HashMap<>();
            Map<String, String> into = merges.of(project);
            List<Customer> here = customers.findAllByProjectId(project);
            here.stream().filter(one -> !into.containsKey(one.getCustomerId())).forEach(one -> known(one, byName, byNumber));
            Map<String, Customer> byId = here.stream().collect(Collectors.toMap(Customer::getCustomerId, one -> one));
            here.stream().filter(one -> into.containsKey(one.getCustomerId())).forEach(one -> {
                Customer kept = byId.get(into.get(one.getCustomerId()));
                byName.put(key(one), kept);
                if (one.getBusinessNumber() != null) {
                    byNumber.putIfAbsent(one.getBusinessNumber(), kept);
                }
            });
            List<Customer> made = new ArrayList<>();
            List<Row> rows = new ArrayList<>();
            for (int at = 0; at < request.rows().size(); at++) {
                CustomerImportRequest.Row row = request.rows().get(at);
                try {
                    Customer customer = blank(project, userId);
                    write(customer, row == null ? null : row.customerName(), row == null ? null : row.businessNumber(),
                        row == null ? null : row.phone(), row == null ? null : row.email());
                    if (byName.containsKey(key(customer))) {
                        rows.add(Row.of(at, Status.SAME, null));
                        continue;
                    }
                    Customer sharing = customer.getBusinessNumber() == null ? null : byNumber.get(customer.getBusinessNumber());
                    rows.add(Row.of(at, Status.NEW, sharing == null ? null : sharing.getCustomerName() + " has the same business number."));
                    known(customer, byName, byNumber);
                    made.add(customer);
                } catch (BusinessException e) {
                    rows.add(Row.of(at, Status.PROBLEM, e.getMessage()));
                }
            }
            ImportResponse result = ImportResponse.of(request.dryRun(), rows);
            if (result.saved()) {
                customers.saveAllAndFlush(made);
            }
            return result;
        });
    }

    private static void known(Customer customer, Map<String, Customer> byName, Map<String, Customer> byNumber) {
        byName.put(key(customer), customer);
        if (customer.getBusinessNumber() != null) {
            byNumber.putIfAbsent(customer.getBusinessNumber(), customer);
        }
    }

    private static String key(Customer customer) {
        return customer.getCustomerName().toLowerCase(Locale.ROOT);
    }

    /** Changes a customer whole from the version the form loaded. */
    public CustomerResponse change(String customerId, CustomerRequest request) {
        requireLocal();
        Customer opened = customers.findById(customerId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(opened.getProjectId());
        if (request == null) {
            throw Fields.bad("Send the customer.");
        }
        String userId = user.requireId();
        transaction.execute(status -> {
            Customer customer = customers.findForUpdate(customerId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (request.expectedVersion() == null || request.expectedVersion() != customer.getVersion()) {
                throw new BusinessException(ErrorCode.CONFLICT, "The customer changed since it was opened; reload it and try again.");
            }
            merges.requireNotMerged(customerId);
            fill(customer, request);
            if (request.active() != null) {
                customer.setActive(request.active());
            }
            customer.setVersion(customer.getVersion() + 1);
            customer.setUpdatedBy(userId);
            customer.setUpdatedAt(OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS));
            return customers.saveAndFlush(customer);
        });
        return one(customerId);
    }

    /** Checks everything before the row changes, so the name check's query does not write a clashing name first. */
    private void fill(Customer customer, CustomerRequest request) {
        Customer checked = new Customer();
        write(checked, request.customerName(), request.businessNumber(), request.phone(), request.email());
        customers.lockKey(NAMES + customer.getProjectId());
        Customer other = customers.findByName(customer.getProjectId(), checked.getCustomerName())
            .filter(one -> !one.getCustomerId().equals(customer.getCustomerId())).orElse(null);
        if (other != null && customer.getCustomerId().equals(merges.of(customer.getProjectId()).get(other.getCustomerId()))) {
            // A name it took over with the customer merged into it: the two change places, so that both stay known.
            String before = customer.getCustomerName();
            other.setCustomerName(other.getCustomerId());
            customers.saveAndFlush(other);
            write(customer, request.customerName(), request.businessNumber(), request.phone(), request.email());
            customers.saveAndFlush(customer);
            other.setCustomerName(before);
            customers.saveAndFlush(other);
            return;
        }
        if (other != null) {
            merges.requireNotMerged(other.getCustomerId());
            throw new BusinessException(ErrorCode.CONFLICT, other.getCustomerName() + " is already a customer of this project.");
        }
        write(customer, request.customerName(), request.businessNumber(), request.phone(), request.email());
    }

    private static void write(Customer customer, String customerName, String number, String phone, String email) {
        String name = Fields.text(customerName, "customerName", 100);
        if (name == null) {
            throw Fields.bad("Name the customer.");
        }
        customer.setCustomerName(name);
        customer.setBusinessNumber(businessNumber(number));
        customer.setPhone(Fields.phone(phone));
        customer.setEmail(Fields.email(email));
    }

    private static String businessNumber(String typed) {
        String text = Fields.text(typed, "businessNumber", 20);
        if (text == null) {
            return null;
        }
        String digits = BusinessNumber.digits(text);
        if (digits == null) {
            throw Fields.bad("businessNumber is ten digits, like 123-45-67890.");
        }
        if (!BusinessNumber.valid(digits)) {
            throw Fields.bad("Business number " + BusinessNumber.formatted(digits) + " does not pass its check digit; check it against the registration.");
        }
        return digits;
    }

    void requireLocal() {
        if (!master.local()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Customers are kept in the ERP; change them there.");
        }
    }

    private static CustomerResponse response(Customer one, String mergedInto) {
        return new CustomerResponse(one.getCustomerId(), one.getProjectId(), one.getCustomerName(), BusinessNumber.formatted(one.getBusinessNumber()),
            one.getPhone(), one.getEmail(), one.isActive(), one.getVersion(), one.getCreatedBy(), one.getCreatedAt(), one.getUpdatedBy(),
            one.getUpdatedAt(), mergedInto);
    }
}
