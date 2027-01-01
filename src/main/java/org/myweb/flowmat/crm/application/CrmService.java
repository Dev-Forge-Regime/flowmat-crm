package org.myweb.flowmat.crm.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.api.dto.request.CrmActivityRequest;
import org.myweb.flowmat.crm.api.dto.request.CrmContactRequest;
import org.myweb.flowmat.crm.api.dto.request.OpportunityLineRequest;
import org.myweb.flowmat.crm.api.dto.request.OpportunityRequest;
import org.myweb.flowmat.crm.api.dto.response.CrmActivityResponse;
import org.myweb.flowmat.crm.api.dto.response.CrmContactResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityLineResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityResponse;
import org.myweb.flowmat.crm.domain.entity.CrmActivity;
import org.myweb.flowmat.crm.domain.entity.CrmContact;
import org.myweb.flowmat.crm.domain.entity.Opportunity;
import org.myweb.flowmat.crm.domain.entity.OpportunityLine;
import org.myweb.flowmat.crm.repository.CrmActivityRepository;
import org.myweb.flowmat.crm.repository.CrmContactRepository;
import org.myweb.flowmat.crm.repository.OpportunityLineRepository;
import org.myweb.flowmat.crm.repository.OpportunityRepository;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.flowmat.ProjectAccess;
import org.myweb.flowmat.crm.flowmat.SalesOrderQuery;
import org.myweb.flowmat.crm.flowmat.SalesOrderView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.IdGenerator;
import org.myweb.flowmat.crm.global.paging.ListPredicates;
import org.myweb.flowmat.crm.global.DocumentNumbers;
import org.myweb.flowmat.crm.global.StorableText;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CRM-lite (FlowMat ADR-060): the people at a partner, what happened with them and what to do next, and
 * the deals worked on with customers up to a quote. Partners, items and quotes are read from FlowMat only (the {@code flowmat} package).
 */
@Service
@RequiredArgsConstructor
public class CrmService {
    public static final Set<String> KINDS = Set.of("call", "meeting", "email", "visit", "note");
    public static final List<String> STAGES = List.of(Opportunity.LEAD, Opportunity.QUALIFIED, Opportunity.PROPOSAL, Opportunity.WON,
        Opportunity.LOST);
    private static final String KEY = "opportunity|";
    private static final int MAX_LINES = 200;
    private static final int SCALE = 4;
    private static final int MAX_INTEGER_DIGITS = 10;

    private final CrmContactRepository contacts;
    private final CrmActivityRepository activities;
    private final OpportunityRepository opportunities;
    private final OpportunityLineRepository lines;
    private final PartnerQuery partners;
    private final SalesOrderQuery salesOrders;
    private final ItemQuery items;
    private final ProjectAccess access;
    private final IdGenerator ids;

    // Contacts (decision 2).

    /** A partner's contacts, or all of the project's, switched-off ones too, by name. */
    @Transactional(readOnly = true)
    public List<CrmContactResponse> contacts(String projectId, String partnerId) {
        String project = required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> names = partnerNames(project);
        return contacts.findAllByProjectId(project).stream()
            .filter(one -> blank(partnerId) || partnerId.trim().equals(one.getPartnerId()))
            .sorted(Comparator.comparing(CrmContact::getContactName, String.CASE_INSENSITIVE_ORDER))
            .map(one -> contact(one, names)).toList();
    }

    @Transactional
    public CrmContactResponse addContact(CrmContactRequest request) {
        if (request == null) {
            throw bad("Send the contact.");
        }
        String project = required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        PartnerView partner = partner(project, required(request.partnerId(), "partnerId"));
        CrmContact contact = new CrmContact();
        contact.setContactId(ids.generate());
        contact.setProjectId(project);
        contact.setPartnerId(partner.partnerId());
        contact.setActive(request.active() == null || request.active());
        contact.setVersion(0);
        contact.setCreatedBy(access.requireCurrentUserId());
        contact.setCreatedAt(now());
        fill(contact, request);
        return contact(contacts.saveAndFlush(contact), partnerNames(project));
    }

    /** Changes a contact whole from the version the form loaded; its partner stays. */
    @Transactional
    public CrmContactResponse changeContact(String contactId, CrmContactRequest request) {
        CrmContact contact = contacts.findById(contactId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(contact.getProjectId());
        if (request == null) {
            throw bad("Send the contact.");
        }
        if (request.expectedVersion() == null || request.expectedVersion() != contact.getVersion()) {
            throw conflict("The contact changed since it was opened; reload it and try again.");
        }
        fill(contact, request);
        if (request.active() != null) {
            contact.setActive(request.active());
        }
        contact.setVersion(contact.getVersion() + 1);
        contact.setUpdatedBy(access.requireCurrentUserId());
        contact.setUpdatedAt(now());
        return contact(contacts.saveAndFlush(contact), partnerNames(contact.getProjectId()));
    }

    private void fill(CrmContact contact, CrmContactRequest request) {
        String name = text(request.contactName(), "contactName", 50);
        if (name == null) {
            throw bad("Name the contact.");
        }
        String phone = text(request.phone(), "phone", 30);
        if (phone != null && !phone.matches("[0-9+()\\- ]{6,30}")) {
            throw bad("phone is digits, spaces, +, - and brackets, 6 to 30 of them.");
        }
        String email = text(request.email(), "email", 100);
        if (email != null && !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw bad("email is like name@example.com.");
        }
        contact.setContactName(name);
        contact.setJobTitle(text(request.jobTitle(), "jobTitle", 50));
        contact.setPhone(phone);
        contact.setEmail(email);
        contact.setNote(text(request.note(), "note", 500));
    }

    // Activities and follow-ups (decisions 3 and 6).

    /** What happened, newest first; a partner or an opportunity keeps only theirs. */
    @Transactional(readOnly = true)
    public List<CrmActivityResponse> activities(String projectId, String partnerId, String opportunityId) {
        String project = required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("projectId", project);
        wanted.put("partnerId", blank(partnerId) ? null : partnerId.trim());
        wanted.put("opportunityId", blank(opportunityId) ? null : opportunityId.trim());
        return activityResponses(project, activities.findAll((root, query, cb) -> ListPredicates.equal(cb, root, wanted)).stream()
            .sorted(Comparator.comparing(CrmActivity::getHappenedOn).thenComparing(CrmActivity::getCreatedAt).reversed())
            .toList());
    }

    /** Next steps not done yet, the earliest date first and those with no date last. */
    @Transactional(readOnly = true)
    public List<CrmActivityResponse> followUps(String projectId) {
        String project = required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        return activityResponses(project, activities.findAllByProjectIdAndNextStepIsNotNullAndNextStepDoneAtIsNull(project).stream()
            .sorted(Comparator.comparing(CrmActivity::getNextStepOn, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(CrmActivity::getCreatedAt))
            .toList());
    }

    @Transactional
    public CrmActivityResponse log(CrmActivityRequest request) {
        if (request == null) {
            throw bad("Send the activity.");
        }
        String project = required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        PartnerView partner = partner(project, required(request.partnerId(), "partnerId"));
        String kind = request.kind() == null ? null : request.kind().trim().toLowerCase(Locale.ROOT);
        if (kind == null || !KINDS.contains(kind)) {
            throw bad("kind is call, meeting, email, visit or note.");
        }
        if (request.happenedOn() == null) {
            throw bad("happenedOn is required.");
        }
        String summary = text(request.summary(), "summary", 500);
        if (summary == null) {
            throw bad("Say what happened.");
        }
        String nextStep = text(request.nextStep(), "nextStep", 200);
        if (nextStep == null && request.nextStepOn() != null) {
            throw bad("Say what the next step is, or leave its date out.");
        }
        if (!blank(request.contactId())) {
            CrmContact contact = contacts.findById(request.contactId().trim()).orElse(null);
            if (contact == null || !contact.getProjectId().equals(project) || !contact.getPartnerId().equals(partner.partnerId())) {
                throw bad("Choose a contact at " + partner.partnerName() + ".");
            }
        }
        if (!blank(request.opportunityId())) {
            Opportunity opportunity = opportunities.findById(request.opportunityId().trim()).orElse(null);
            if (opportunity == null || !opportunity.getProjectId().equals(project) || !opportunity.getPartnerId().equals(partner.partnerId())) {
                throw bad("Choose an opportunity with " + partner.partnerName() + ".");
            }
        }
        CrmActivity activity = new CrmActivity();
        activity.setActivityId(ids.generate());
        activity.setProjectId(project);
        activity.setPartnerId(partner.partnerId());
        activity.setContactId(blank(request.contactId()) ? null : request.contactId().trim());
        activity.setOpportunityId(blank(request.opportunityId()) ? null : request.opportunityId().trim());
        activity.setKind(kind);
        activity.setHappenedOn(request.happenedOn());
        activity.setSummary(summary);
        activity.setNextStep(nextStep);
        activity.setNextStepOn(request.nextStepOn());
        activity.setCreatedBy(access.requireCurrentUserId());
        activity.setCreatedAt(now());
        return activityResponses(project, List.of(activities.saveAndFlush(activity))).get(0);
    }

    /** Marks an activity's next step done; again, it stays as it is. */
    @Transactional
    public CrmActivityResponse done(String activityId) {
        CrmActivity activity = activities.findById(activityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(activity.getProjectId());
        if (activity.getNextStep() == null) {
            throw conflict("This activity has no next step.");
        }
        if (activity.getNextStepDoneAt() == null) {
            activity.setNextStepDoneAt(now());
            activities.saveAndFlush(activity);
        }
        return activityResponses(activity.getProjectId(), List.of(activity)).get(0);
    }

    // Opportunities (decisions 4 and 5).

    /** The project's opportunities, newest number first; a stage keeps only those at it, and open only those neither won nor lost. */
    @Transactional(readOnly = true)
    public List<OpportunityResponse> opportunities(String projectId, String stage, boolean open) {
        String project = required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("projectId", project);
        wanted.put("stage", blank(stage) ? null : stage.trim());
        return responses(project, opportunities.findAll((root, query, cb) -> open
                ? cb.and(ListPredicates.equal(cb, root, wanted), cb.not(root.get("stage").in(Opportunity.WON, Opportunity.LOST)))
                : ListPredicates.equal(cb, root, wanted)).stream()
            .sorted(Comparator.comparing(Opportunity::getOpportunityNumber, DocumentNumbers.ORDER).reversed()).toList());
    }

    List<OpportunityResponse> responses(String project, List<Opportunity> found) {
        Map<String, String> names = partnerNames(project);
        Map<String, List<OpportunityLineResponse>> linesOf = lineResponses(project, found.stream().map(Opportunity::getOpportunityId).toList());
        return found.stream().map(one -> opportunity(one, names, linesOf)).toList();
    }

    @Transactional(readOnly = true)
    public OpportunityResponse opportunity(String opportunityId) {
        Opportunity found = opportunities.findById(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectReadAccess(found.getProjectId());
        return opportunity(found);
    }

    @Transactional
    public OpportunityResponse open(OpportunityRequest request) {
        if (request == null) {
            throw bad("Send the opportunity.");
        }
        String project = required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        Opportunity opportunity = new Opportunity();
        opportunity.setOpportunityId(ids.generate());
        opportunity.setProjectId(project);
        opportunity.setVersion(0);
        opportunity.setOwnerId(access.requireCurrentUserId());
        opportunity.setCreatedBy(access.requireCurrentUserId());
        opportunity.setCreatedAt(now());
        List<OpportunityLine> built = fill(opportunity, request, true);
        opportunities.lockKey(KEY + project);
        opportunity.setOpportunityNumber(String.format(Locale.ROOT, "OPP-%04d", opportunities.countByProjectId(project) + 1));
        opportunities.saveAndFlush(opportunity);
        saveLines(opportunity, built);
        return opportunity(opportunity);
    }

    /** Changes an opportunity whole from the version the form loaded; its customer stays once a quote is linked. */
    @Transactional
    public OpportunityResponse change(String opportunityId, OpportunityRequest request) {
        Opportunity opportunity = opportunities.findForUpdate(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(opportunity.getProjectId());
        if (request == null) {
            throw bad("Send the opportunity.");
        }
        if (request.expectedVersion() == null || request.expectedVersion() != opportunity.getVersion()) {
            throw conflict("The opportunity changed since it was opened; reload it and try again.");
        }
        String partnerBefore = opportunity.getPartnerId();
        List<OpportunityLine> built = fill(opportunity, request, false);
        if (opportunity.getSalesOrderId() != null && !partnerBefore.equals(opportunity.getPartnerId())) {
            throw conflict(opportunity.getOpportunityNumber() + " has a quote for its customer; the customer stays.");
        }
        opportunity.setVersion(opportunity.getVersion() + 1);
        opportunity.setUpdatedBy(access.requireCurrentUserId());
        opportunity.setUpdatedAt(now());
        opportunities.saveAndFlush(opportunity);
        if (built != null) {
            lines.deleteAllOfOpportunity(opportunity.getOpportunityId());
            saveLines(opportunity, built);
        }
        return opportunity(opportunity);
    }

    /**
     * Links the quote the opportunity led to (decision 5): a quote of the same customer in the project, one per opportunity and one
     * opportunity per quote. An opportunity before the proposal stage moves to it. The same quote again changes nothing.
     */
    @Transactional
    public OpportunityResponse linkQuote(String opportunityId, String salesOrderId) {
        Opportunity opportunity = opportunities.findForUpdate(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(opportunity.getProjectId());
        String orderId = required(salesOrderId, "salesOrderId");
        if (orderId.equals(opportunity.getSalesOrderId())) {
            return opportunity(opportunity);
        }
        if (opportunity.getSalesOrderId() != null) {
            throw conflict(opportunity.getOpportunityNumber() + " has a quote already.");
        }
        SalesOrderView order = salesOrders.find(opportunity.getProjectId(), orderId)
            .orElseThrow(() -> bad("Choose a quote of this project."));
        if (!opportunity.getPartnerId().equals(order.partnerId())) {
            throw bad(order.orderNumber() + " is for another customer.");
        }
        opportunities.findBySalesOrderId(orderId).filter(other -> !other.getOpportunityId().equals(opportunityId)).ifPresent(other -> {
            throw conflict(order.orderNumber() + " belongs to " + other.getOpportunityNumber() + ".");
        });
        opportunity.setSalesOrderId(orderId);
        if (STAGES.indexOf(opportunity.getStage()) < STAGES.indexOf(Opportunity.PROPOSAL)) {
            opportunity.setStage(Opportunity.PROPOSAL);
        }
        opportunity.setVersion(opportunity.getVersion() + 1);
        opportunity.setUpdatedBy(access.requireCurrentUserId());
        opportunity.setUpdatedAt(now());
        opportunities.saveAndFlush(opportunity);
        return opportunity(opportunity);
    }

    /**
     * Fills the opportunity from the request and returns the lines to save in place of its own, or null when the request keeps them
     * (decision 8). With lines the expected amount is their total in whole won, rounded half up.
     */
    private List<OpportunityLine> fill(Opportunity opportunity, OpportunityRequest request, boolean opening) {
        PartnerView partner = partner(opportunity.getProjectId(), required(request.partnerId(), "partnerId"));
        if (!partner.customer()) {
            throw bad(partner.partnerName() + " is not a customer.");
        }
        String title = text(request.title(), "title", 100);
        if (title == null) {
            throw bad("Give the opportunity a title.");
        }
        String stage = request.stage() == null || request.stage().isBlank() ? (opening ? Opportunity.LEAD : null)
            : request.stage().trim().toLowerCase(Locale.ROOT);
        if (stage == null || !STAGES.contains(stage)) {
            throw bad("stage is lead, qualified, proposal, won or lost.");
        }
        String lostReason = text(request.lostReason(), "lostReason", 500);
        if (Opportunity.LOST.equals(stage) && lostReason == null) {
            throw bad("Say why the opportunity was lost.");
        }
        BigDecimal amount = request.expectedAmount();
        if (amount != null && (amount.signum() < 0 || amount.setScale(0, RoundingMode.DOWN).compareTo(amount) != 0
            || amount.compareTo(new BigDecimal("999999999999999")) > 0)) {
            throw bad("expectedAmount is whole won, 0 or more.");
        }
        Integer probability = request.probability();
        if (probability != null && (probability < 0 || probability > 100)) {
            throw bad("probability is a whole percent from 0 to 100.");
        }
        List<OpportunityLine> built = request.lines() == null ? (opening ? List.of() : null)
            : lines(opportunity, request.lines());
        BigDecimal total = built == null ? (lineTotal(lines.findAllByOpportunityIdInOrderByLineNo(
            List.of(opportunity.getOpportunityId())))) : lineTotal(built);
        if (total != null) {
            if (amount != null && amount.compareTo(total) != 0) {
                throw bad("With lines the expected amount is their total, " + total.toPlainString() + "; leave it out.");
            }
            amount = total;
        }
        opportunity.setPartnerId(partner.partnerId());
        opportunity.setTitle(title);
        opportunity.setStage(stage);
        opportunity.setLostReason(Opportunity.LOST.equals(stage) ? lostReason : null);
        opportunity.setExpectedAmount(amount == null ? null : amount.setScale(0, RoundingMode.DOWN));
        opportunity.setProbability(probability);
        opportunity.setExpectedCloseOn(request.expectedCloseOn());
        opportunity.setNote(text(request.note(), "note", 500));
        return built;
    }

    /**
     * The lines as sent: each an item of the opportunity's project that is not deleted (FlowMat answers; nothing holds the item there
     * meanwhile, docs/adr/ADR-001 decision 3), more than 0 of it at 0 or more each, to four decimals and ten whole digits like a quote line (FlowMat ADR-053 decision 3).
     */
    private List<OpportunityLine> lines(Opportunity opportunity, List<OpportunityLineRequest> sent) {
        if (sent.size() > MAX_LINES) {
            throw bad("An opportunity has at most " + MAX_LINES + " lines.");
        }
        Map<String, ItemView> known = new HashMap<>();
        List<OpportunityLine> built = new ArrayList<>();
        for (int i = 0; i < sent.size(); i++) {
            OpportunityLineRequest line = sent.get(i);
            if (line == null) {
                throw bad("A line is empty.");
            }
            String itemId = required(line.itemId(), "itemId");
            ItemView item = known.computeIfAbsent(itemId,
                id -> items.find(opportunity.getProjectId(), id).orElse(null));
            if (item == null) {
                throw bad("Line " + (i + 1) + ": choose an item of this project.");
            }
            OpportunityLine saved = new OpportunityLine();
            saved.setLineId(ids.generate());
            saved.setOpportunityId(opportunity.getOpportunityId());
            saved.setLineNo(i + 1);
            saved.setItemId(item.itemId());
            saved.setQuantity(decimal(line.quantity(), "quantity", false, i + 1));
            saved.setUnitPrice(decimal(line.unitPrice(), "unitPrice", true, i + 1));
            built.add(saved);
        }
        return built;
    }

    private void saveLines(Opportunity opportunity, List<OpportunityLine> built) {
        built.forEach(line -> line.setOpportunityId(opportunity.getOpportunityId()));
        lines.saveAllAndFlush(built);
    }

    /** The lines' quantity × unit price added up, in whole won rounded half up; null when there are no lines. */
    private static BigDecimal lineTotal(Collection<OpportunityLine> found) {
        if (found.isEmpty()) {
            return null;
        }
        return found.stream().map(line -> line.getQuantity().multiply(line.getUnitPrice()))
            .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(0, RoundingMode.HALF_UP);
    }

    /** More than 0 (or 0 and more when it may be free), at most four decimals and ten whole digits. */
    private static BigDecimal decimal(BigDecimal value, String field, boolean zeroAllowed, int lineNo) {
        String where = "Line " + lineNo + ": " + field;
        if (value == null) {
            throw bad(where + " is required.");
        }
        if (zeroAllowed ? value.signum() < 0 : value.signum() <= 0) {
            throw bad(where + (zeroAllowed ? " cannot be below 0." : " must be more than 0."));
        }
        BigDecimal plain = value.stripTrailingZeros();
        if (plain.scale() > SCALE) {
            throw bad(where + " has more than four decimals.");
        }
        if (plain.precision() - plain.scale() > MAX_INTEGER_DIGITS) {
            throw bad(where + " has more than " + MAX_INTEGER_DIGITS + " digits before the decimal point.");
        }
        return value.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    // Answers.

    private List<CrmActivityResponse> activityResponses(String project, List<CrmActivity> found) {
        if (found.isEmpty()) {
            return List.of();
        }
        Map<String, String> names = partnerNames(project);
        Map<String, String> contactNames = contacts.findAllById(found.stream().map(CrmActivity::getContactId).filter(Objects::nonNull)
            .distinct().toList()).stream().collect(Collectors.toMap(CrmContact::getContactId, CrmContact::getContactName));
        Map<String, String> numbers = opportunities.findAllById(found.stream().map(CrmActivity::getOpportunityId)
            .filter(Objects::nonNull).distinct().toList()).stream()
            .collect(Collectors.toMap(Opportunity::getOpportunityId, Opportunity::getOpportunityNumber));
        return found.stream().map(one -> new CrmActivityResponse(one.getActivityId(), one.getProjectId(), one.getPartnerId(),
            names.get(one.getPartnerId()), one.getContactId(), contactNames.get(one.getContactId()), one.getOpportunityId(),
            numbers.get(one.getOpportunityId()), one.getKind(), one.getHappenedOn(), one.getSummary(), one.getNextStep(),
            one.getNextStepOn(), one.getNextStepDoneAt() != null, one.getNextStepDoneAt(), one.getCreatedBy(), one.getCreatedAt())).toList();
    }

    private OpportunityResponse opportunity(Opportunity one) {
        return opportunity(one, partnerNames(one.getProjectId()), lineResponses(one.getProjectId(), List.of(one.getOpportunityId())));
    }

    /** Each opportunity's lines, by opportunity id, with the items as they are now; a deleted item's line has its id only. */
    private Map<String, List<OpportunityLineResponse>> lineResponses(String project, Collection<String> opportunityIds) {
        if (opportunityIds.isEmpty()) {
            return Map.of();
        }
        List<OpportunityLine> found = lines.findAllByOpportunityIdInOrderByLineNo(opportunityIds);
        Map<String, ItemView> itemsNow = items.findAll(project, found.stream().map(OpportunityLine::getItemId).distinct().toList());
        return found.stream().collect(Collectors.groupingBy(OpportunityLine::getOpportunityId, Collectors.mapping(line -> {
            ItemView item = itemsNow.get(line.getItemId());
            return new OpportunityLineResponse(line.getLineNo(), line.getItemId(), item == null ? null : item.itemCode(),
                item == null ? null : item.itemName(), item == null ? null : item.unitCode(), line.getQuantity(), line.getUnitPrice(),
                line.getQuantity().multiply(line.getUnitPrice()).setScale(SCALE, RoundingMode.HALF_UP));
        }, Collectors.toList())));
    }

    private OpportunityResponse opportunity(Opportunity one, Map<String, String> names, Map<String, List<OpportunityLineResponse>> linesOf) {
        SalesOrderView order = one.getSalesOrderId() == null ? null : salesOrders.find(one.getProjectId(), one.getSalesOrderId()).orElse(null);
        return new OpportunityResponse(one.getOpportunityId(), one.getProjectId(), one.getOpportunityNumber(), one.getPartnerId(),
            names.get(one.getPartnerId()), one.getTitle(), one.getStage(), one.getExpectedAmount(), one.getProbability(),
            weighted(one), one.getExpectedCloseOn(), one.getOwnerId(), one.getLostReason(), one.getNote(), one.getSalesOrderId(),
            order == null ? null : order.orderNumber(), order == null ? null : order.status(),
            linesOf.getOrDefault(one.getOpportunityId(), List.of()), one.getVersion(), one.getCreatedBy(), one.getCreatedAt(), one.getUpdatedBy(),
            one.getUpdatedAt());
    }

    /** The expected amount × the probability, rounded down to whole won; null when either is not known (decision 8). */
    private static BigDecimal weighted(Opportunity one) {
        if (one.getExpectedAmount() == null || one.getProbability() == null) {
            return null;
        }
        return one.getExpectedAmount().multiply(BigDecimal.valueOf(one.getProbability())).divide(BigDecimal.valueOf(100), 0,
            RoundingMode.DOWN);
    }

    private static CrmContactResponse contact(CrmContact one, Map<String, String> names) {
        return new CrmContactResponse(one.getContactId(), one.getProjectId(), one.getPartnerId(), names.get(one.getPartnerId()),
            one.getContactName(), one.getJobTitle(), one.getPhone(), one.getEmail(), one.getNote(), one.isActive(), one.getVersion(),
            one.getCreatedBy(), one.getCreatedAt(), one.getUpdatedBy(), one.getUpdatedAt());
    }

    Map<String, String> partnerNames(String project) {
        return partners.list(project).stream().collect(Collectors.toMap(PartnerView::partnerId, PartnerView::partnerName, (a, b) -> a));
    }

    private PartnerView partner(String project, String partnerId) {
        return partners.find(project, partnerId).orElseThrow(() -> bad("Choose a partner of this project."));
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String required(String value, String field) {
        if (blank(value)) {
            throw bad(field + " is required.");
        }
        return value.trim();
    }

    private static String text(String value, String field, int max) {
        StorableText.require(value, field);
        String trimmed = blank(value) ? null : value.trim();
        if (trimmed != null && trimmed.length() > max) {
            throw bad(field + " must be at most " + max + " characters.");
        }
        return trimmed;
    }

    private static BusinessException bad(String message) {
        return new BusinessException(ErrorCode.BAD_REQUEST, message);
    }

    private static BusinessException conflict(String message) {
        return new BusinessException(ErrorCode.CONFLICT, message);
    }
}
