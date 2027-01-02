package org.myweb.flowmat.crm.api;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.api.dto.request.BulkChangeRequest;
import org.myweb.flowmat.crm.api.dto.request.ContactImportRequest;
import org.myweb.flowmat.crm.api.dto.request.ContactMergeRequest;
import org.myweb.flowmat.crm.api.dto.request.CrmActivityRequest;
import org.myweb.flowmat.crm.api.dto.request.CrmContactRequest;
import org.myweb.flowmat.crm.api.dto.request.OpportunityRequest;
import org.myweb.flowmat.crm.api.dto.request.QuoteLinkRequest;
import org.myweb.flowmat.crm.api.dto.request.StepDateRequest;
import org.myweb.flowmat.crm.api.dto.request.StepDoneRequest;
import org.myweb.flowmat.crm.api.dto.request.StepRepeatRequest;
import org.myweb.flowmat.crm.api.dto.response.ContactMergeResponse;
import org.myweb.flowmat.crm.api.dto.response.CrmActivityResponse;
import org.myweb.flowmat.crm.api.dto.response.CrmContactResponse;
import org.myweb.flowmat.crm.api.dto.response.ForecastResponse;
import org.myweb.flowmat.crm.api.dto.response.LostReasonTotals;
import org.myweb.flowmat.crm.api.dto.response.OpportunityChangeResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityListResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityPageResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityStageTotals;
import org.myweb.flowmat.crm.api.dto.response.SearchResponse;
import org.myweb.flowmat.crm.application.ContactImportService;
import org.myweb.flowmat.crm.application.ContactMergeService;
import org.myweb.flowmat.crm.application.CrmService;
import org.myweb.flowmat.crm.application.ForecastService;
import org.myweb.flowmat.crm.application.OpportunitySearchService;
import org.myweb.flowmat.crm.application.SearchService;
import org.myweb.flowmat.crm.global.ApiResponse;
import org.myweb.flowmat.crm.global.ImportResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contacts, activities and opportunities (FlowMat ADR-060). */
@RestController
@RequiredArgsConstructor
public class CrmController {
    private final CrmService crm;
    private final OpportunitySearchService opportunitySearch;
    private final ForecastService forecasts;
    private final ContactImportService contactImports;
    private final ContactMergeService contactMerges;
    private final SearchService search;

    /** A few deals, contacts, customers and activities that have every word, or the phone number. */
    @GetMapping("/crm-search")
    public ApiResponse<SearchResponse> search(@RequestParam(value = "projectId", required = false) String projectId,
                                              @RequestParam(value = "q", required = false) String text) {
        return ApiResponse.ok(search.search(projectId, text));
    }

    @GetMapping("/crm-contacts")
    public ApiResponse<List<CrmContactResponse>> contacts(@RequestParam(value = "projectId", required = false) String projectId,
                                                          @RequestParam(value = "partnerId", required = false) String partnerId) {
        return ApiResponse.ok(crm.contacts(projectId, partnerId));
    }

    @PostMapping("/crm-contacts")
    public ApiResponse<CrmContactResponse> addContact(@RequestBody(required = false) CrmContactRequest request) {
        return ApiResponse.ok(crm.addContact(request));
    }

    /** Adds many contacts at once, all or none; a trial says what would happen. */
    @PostMapping("/crm-contacts/import")
    public ApiResponse<ImportResponse> importContacts(@RequestBody(required = false) ContactImportRequest request) {
        return ApiResponse.ok(contactImports.importRows(request));
    }

    /** Makes one contact of two that are the same person; there is no undoing it. */
    @PostMapping("/crm-contacts/merge")
    public ApiResponse<CrmContactResponse> mergeContacts(@RequestBody(required = false) ContactMergeRequest request) {
        return ApiResponse.ok(contactMerges.merge(request));
    }

    /** What was merged into the contact, and what each looked like before. */
    @GetMapping("/crm-contacts/{contactId}/merges")
    public ApiResponse<List<ContactMergeResponse>> mergesInto(@PathVariable("contactId") String contactId) {
        return ApiResponse.ok(contactMerges.mergesInto(contactId));
    }

    @PutMapping("/crm-contacts/{contactId}")
    public ApiResponse<CrmContactResponse> changeContact(@PathVariable("contactId") String contactId,
                                                         @RequestBody(required = false) CrmContactRequest request) {
        return ApiResponse.ok(crm.changeContact(contactId, request));
    }

    @GetMapping("/crm-activities")
    public ApiResponse<List<CrmActivityResponse>> activities(@RequestParam(value = "projectId", required = false) String projectId,
                                                             @RequestParam(value = "partnerId", required = false) String partnerId,
                                                             @RequestParam(value = "opportunityId", required = false) String opportunityId,
                                                             @RequestParam(value = "limit", required = false) Integer limit,
                                                             @RequestParam(value = "page", required = false) Integer page) {
        return ApiResponse.ok(crm.activities(projectId, partnerId, opportunityId, limit, page));
    }

    /** Next steps not done yet, earliest first (FlowMat ADR-060 decision 6). */
    @GetMapping("/crm-follow-ups")
    public ApiResponse<List<CrmActivityResponse>> followUps(@RequestParam(value = "projectId", required = false) String projectId) {
        return ApiResponse.ok(crm.followUps(projectId));
    }

    @PostMapping("/crm-activities")
    public ApiResponse<CrmActivityResponse> log(@RequestBody(required = false) CrmActivityRequest request) {
        return ApiResponse.ok(crm.log(request));
    }

    @PostMapping("/crm-activities/{activityId}/done")
    public ApiResponse<CrmActivityResponse> done(@PathVariable("activityId") String activityId,
                                                 @RequestBody(required = false) StepDoneRequest request) {
        return ApiResponse.ok(crm.done(activityId, request == null ? null : request.followUp()));
    }

    /** Makes a next step not done yet come again, or ends that and keeps the step. */
    @PostMapping("/crm-activities/{activityId}/repeat")
    public ApiResponse<CrmActivityResponse> repeat(@PathVariable("activityId") String activityId,
                                                   @RequestBody(required = false) StepRepeatRequest request) {
        return ApiResponse.ok(crm.repeat(activityId, request));
    }

    /** Moves a next step not done yet to another day. */
    @PostMapping("/crm-activities/{activityId}/reschedule")
    public ApiResponse<CrmActivityResponse> reschedule(@PathVariable("activityId") String activityId,
                                                       @RequestBody(required = false) StepDateRequest request) {
        return ApiResponse.ok(crm.reschedule(activityId, request));
    }

    @GetMapping("/opportunities")
    public ApiResponse<List<OpportunityResponse>> opportunities(@RequestParam(value = "projectId", required = false) String projectId,
                                                                @RequestParam(value = "stage", required = false) String stage,
                                                                @RequestParam(value = "open", defaultValue = "false") boolean open) {
        return ApiResponse.ok(crm.opportunities(projectId, stage, open));
    }

    /** A page of the opportunities that match, newest first (FlowMat ADR-103). */
    @GetMapping("/opportunities/search")
    public ApiResponse<OpportunityPageResponse> searchOpportunities(@RequestParam(value = "projectId", required = false) String projectId,
                                                                    @RequestParam(value = "stage", required = false) String stage,
                                                                    @RequestParam(value = "q", required = false) String text,
                                                                    @RequestParam(value = "ownerId", required = false) String ownerId,
                                                                    @RequestParam(value = "limit", required = false) Integer limit,
                                                                    @RequestParam(value = "cursor", required = false) String cursor) {
        return ApiResponse.ok(opportunitySearch.search(projectId, stage, text, ownerId, limit, cursor));
    }

    /** A sorted list of the opportunities that match, for a table or an export; see {@link OpportunitySearchService#list}. */
    @GetMapping("/opportunities/list")
    public ApiResponse<OpportunityListResponse> listOpportunities(@RequestParam(value = "projectId", required = false) String projectId,
                                                                  @RequestParam(value = "stage", required = false) String stage,
                                                                  @RequestParam(value = "q", required = false) String text,
                                                                  @RequestParam(value = "ownerId", required = false) String ownerId,
                                                                  @RequestParam(value = "partnerId", required = false) String partnerId,
                                                                  @RequestParam(value = "closeFrom", required = false) LocalDate closeFrom,
                                                                  @RequestParam(value = "closeTo", required = false) LocalDate closeTo,
                                                                  @RequestParam(value = "undated", defaultValue = "false") boolean undated,
                                                                  @RequestParam(value = "sort", required = false) String sort,
                                                                  @RequestParam(value = "limit", required = false) Integer limit,
                                                                  @RequestParam(value = "page", required = false) Integer page) {
        return ApiResponse.ok(opportunitySearch.list(projectId, stage, text, ownerId, partnerId, closeFrom, closeTo, undated, sort, limit, page));
    }

    /** One change to many opportunities, all or none; answers how many it changed. */
    @PostMapping("/opportunities/bulk")
    public ApiResponse<Integer> changeMany(@RequestBody(required = false) BulkChangeRequest request) {
        return ApiResponse.ok(crm.changeMany(request));
    }

    /** What the opportunities at each stage add up to; with {@code q}, those the search finds with it. */
    @GetMapping("/opportunities/totals")
    public ApiResponse<List<OpportunityStageTotals>> opportunityTotals(@RequestParam(value = "projectId", required = false) String projectId,
                                                                       @RequestParam(value = "q", required = false) String text,
                                                                       @RequestParam(value = "ownerId", required = false) String ownerId) {
        return ApiResponse.ok(opportunitySearch.totals(projectId, text, ownerId));
    }

    /** Open and won deals by month; {@code zone} says where the reader's days begin. */
    @GetMapping("/opportunities/forecast")
    public ApiResponse<ForecastResponse> forecast(@RequestParam(value = "projectId", required = false) String projectId,
                                                  @RequestParam(value = "ownerId", required = false) String ownerId,
                                                  @RequestParam(value = "zone", required = false) String zone) {
        return ApiResponse.ok(forecasts.forecast(projectId, ownerId, zone));
    }

    @GetMapping("/opportunities/lost-reasons")
    public ApiResponse<List<LostReasonTotals>> lostReasons(@RequestParam(value = "projectId", required = false) String projectId,
                                                           @RequestParam(value = "ownerId", required = false) String ownerId) {
        return ApiResponse.ok(forecasts.lostReasons(projectId, ownerId));
    }

    @GetMapping("/opportunities/{opportunityId}")
    public ApiResponse<OpportunityResponse> opportunity(@PathVariable("opportunityId") String opportunityId) {
        return ApiResponse.ok(crm.opportunity(opportunityId));
    }

    @PostMapping("/opportunities")
    public ApiResponse<OpportunityResponse> open(@RequestBody(required = false) OpportunityRequest request) {
        return ApiResponse.ok(crm.open(request));
    }

    @PutMapping("/opportunities/{opportunityId}")
    public ApiResponse<OpportunityResponse> change(@PathVariable("opportunityId") String opportunityId,
                                                   @RequestBody(required = false) OpportunityRequest request) {
        return ApiResponse.ok(crm.change(opportunityId, request));
    }

    /** What changed on the opportunity and when, newest first; from before V4 nothing is known. */
    @GetMapping("/opportunities/{opportunityId}/changes")
    public ApiResponse<List<OpportunityChangeResponse>> changes(@PathVariable("opportunityId") String opportunityId) {
        return ApiResponse.ok(crm.changes(opportunityId));
    }

    /** Links the quote the opportunity led to (FlowMat ADR-060 decision 5). */
    @PostMapping("/opportunities/{opportunityId}/quote")
    public ApiResponse<OpportunityResponse> linkQuote(@PathVariable("opportunityId") String opportunityId,
                                                      @RequestBody(required = false) QuoteLinkRequest request) {
        return ApiResponse.ok(crm.linkQuote(opportunityId, request == null ? null : request.salesOrderId()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> invalidBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(ApiResponse.error("Send it as JSON; dates are like 2026-12-01 and amounts are numbers."));
    }
}
