package org.myweb.flowmat.crm.api;

import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.MemberView;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.access.ProjectView;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.global.ApiResponse;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.global.ImportResponse;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.myweb.flowmat.crm.local.CustomerImportRequest;
import org.myweb.flowmat.crm.local.CustomerHoldings;
import org.myweb.flowmat.crm.local.CustomerMergeRequest;
import org.myweb.flowmat.crm.local.CustomerMergeResponse;
import org.myweb.flowmat.crm.local.CustomerMergeService;
import org.myweb.flowmat.crm.local.CustomerRequest;
import org.myweb.flowmat.crm.local.CustomerResponse;
import org.myweb.flowmat.crm.local.CustomerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What the screens need besides the CRM's own records, whichever master they come from (docs/adr/ADR-003-standalone.md). */
@RestController
@RequiredArgsConstructor
public class MasterController {
    private final CrmMaster master;
    private final CurrentUser user;
    private final ProjectAccess access;
    private final PartnerQuery partners;
    private final CustomerService customers;
    private final CustomerMergeService customerMerges;

    /** @param master {@code erp} or {@code local} */
    public record Settings(String master, String userId) {
    }

    @GetMapping("/crm-settings")
    public ApiResponse<Settings> settings() {
        return ApiResponse.ok(new Settings(master.name(), user.requireId()));
    }

    @GetMapping("/crm-projects")
    public ApiResponse<List<ProjectView>> projects() {
        return ApiResponse.ok(access.projects());
    }

    /** Who can be given a deal. */
    @GetMapping("/crm-members")
    public ApiResponse<List<MemberView>> members(@RequestParam(value = "projectId", required = false) String projectId) {
        return ApiResponse.ok(access.members(Fields.required(projectId, "projectId")));
    }

    /** Whom deals and contacts can point at, switched-off ones too, by name: the ERP's partners or the customers kept here. */
    @GetMapping("/crm-partners")
    public ApiResponse<List<PartnerView>> partners(@RequestParam(value = "projectId", required = false) String projectId) {
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        return ApiResponse.ok(partners.list(project).stream()
            .sorted(Comparator.comparing(PartnerView::partnerName, String.CASE_INSENSITIVE_ORDER).thenComparing(PartnerView::partnerId)).toList());
    }

    @GetMapping("/crm-customers")
    public ApiResponse<List<CustomerResponse>> customers(@RequestParam(value = "projectId", required = false) String projectId) {
        return ApiResponse.ok(customers.list(projectId));
    }

    @PostMapping("/crm-customers")
    public ApiResponse<CustomerResponse> addCustomer(@RequestBody(required = false) CustomerRequest request) {
        return ApiResponse.ok(customers.add(request));
    }

    /** Adds many customers at once, all or none; a trial says what would happen. */
    @PostMapping("/crm-customers/import")
    public ApiResponse<ImportResponse> importCustomers(@RequestBody(required = false) CustomerImportRequest request) {
        return ApiResponse.ok(customers.importRows(request));
    }

    /** Makes one customer of two that are the same company; there is no undoing it. */
    @PostMapping("/crm-customers/merge")
    public ApiResponse<CustomerResponse> mergeCustomers(@RequestBody(required = false) CustomerMergeRequest request) {
        return ApiResponse.ok(customerMerges.merge(request));
    }

    /** What was merged into the customer, what each looked like before, and what moved. */
    @GetMapping("/crm-customers/{customerId}/merges")
    public ApiResponse<List<CustomerMergeResponse>> mergesInto(@PathVariable("customerId") String customerId) {
        return ApiResponse.ok(customerMerges.mergesInto(customerId));
    }

    /** How many deals, contacts and activities merging the customer into another would move. */
    @GetMapping("/crm-customers/{customerId}/holdings")
    public ApiResponse<CustomerHoldings> holdings(@PathVariable("customerId") String customerId) {
        return ApiResponse.ok(customerMerges.holdings(customerId));
    }

    @PutMapping("/crm-customers/{customerId}")
    public ApiResponse<CustomerResponse> changeCustomer(@PathVariable("customerId") String customerId,
                                                        @RequestBody(required = false) CustomerRequest request) {
        return ApiResponse.ok(customers.change(customerId, request));
    }
}
