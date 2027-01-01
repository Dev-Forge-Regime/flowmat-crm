package org.myweb.flowmat.crm.local;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.global.IdGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The customers this service keeps itself without an ERP (docs/adr/ADR-003-standalone.md). With one, every call is
 * refused. Access is asked for over HTTP, so before the transaction that locks and writes.
 */
@Service
@RequiredArgsConstructor
public class CustomerService {
    private final CustomerRepository customers;
    private final CrmMaster master;
    private final ProjectAccess access;
    private final CurrentUser user;
    private final IdGenerator ids;
    private final TransactionTemplate transaction;

    /** The project's customers, switched-off ones too, by name. */
    public List<CustomerResponse> list(String projectId) {
        requireLocal();
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        return customers.findAllByProjectId(project).stream()
            .sorted(Comparator.comparing(Customer::getCustomerName, String.CASE_INSENSITIVE_ORDER).thenComparing(Customer::getCustomerId))
            .map(CustomerService::response).toList();
    }

    public CustomerResponse add(CustomerRequest request) {
        requireLocal();
        if (request == null) {
            throw Fields.bad("Send the customer.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        Customer customer = new Customer();
        customer.setCustomerId(ids.generate());
        customer.setProjectId(project);
        customer.setActive(true);
        customer.setCreatedBy(user.requireId());
        customer.setCreatedAt(OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS));
        return response(transaction.execute(status -> {
            fill(customer, request);
            return customers.saveAndFlush(customer);
        }));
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
        return response(transaction.execute(status -> {
            Customer customer = customers.findForUpdate(customerId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (request.expectedVersion() == null || request.expectedVersion() != customer.getVersion()) {
                throw new BusinessException(ErrorCode.CONFLICT, "The customer changed since it was opened; reload it and try again.");
            }
            fill(customer, request);
            if (request.active() != null) {
                customer.setActive(request.active());
            }
            customer.setVersion(customer.getVersion() + 1);
            customer.setUpdatedBy(userId);
            customer.setUpdatedAt(OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS));
            return customers.saveAndFlush(customer);
        }));
    }

    /** Checks everything before the row changes, so the name check's query does not write a clashing name first. */
    private void fill(Customer customer, CustomerRequest request) {
        String name = Fields.text(request.customerName(), "customerName", 100);
        if (name == null) {
            throw Fields.bad("Name the customer.");
        }
        String number = businessNumber(request.businessNumber());
        String phone = Fields.phone(request.phone());
        String email = Fields.email(request.email());
        customers.lockKey("crm_customer|" + customer.getProjectId());
        customers.findByName(customer.getProjectId(), name).filter(other -> !other.getCustomerId().equals(customer.getCustomerId()))
            .ifPresent(other -> {
                throw new BusinessException(ErrorCode.CONFLICT, other.getCustomerName() + " is already a customer of this project.");
            });
        customer.setCustomerName(name);
        customer.setBusinessNumber(number);
        customer.setPhone(phone);
        customer.setEmail(email);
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

    private void requireLocal() {
        if (!master.local()) {
            throw new BusinessException(ErrorCode.CONFLICT, "Customers are kept in the ERP; change them there.");
        }
    }

    private static CustomerResponse response(Customer one) {
        return new CustomerResponse(one.getCustomerId(), one.getProjectId(), one.getCustomerName(), BusinessNumber.formatted(one.getBusinessNumber()),
            one.getPhone(), one.getEmail(), one.isActive(), one.getVersion(), one.getCreatedBy(), one.getCreatedAt(), one.getUpdatedBy(),
            one.getUpdatedAt());
    }
}
