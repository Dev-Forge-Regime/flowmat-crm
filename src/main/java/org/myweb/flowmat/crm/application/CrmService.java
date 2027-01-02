package org.myweb.flowmat.crm.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.flowmat.ItemQuery;
import org.myweb.flowmat.crm.api.dto.request.BulkChangeRequest;
import org.myweb.flowmat.crm.api.dto.request.CrmActivityRequest;
import org.myweb.flowmat.crm.api.dto.request.CrmContactRequest;
import org.myweb.flowmat.crm.api.dto.request.OpportunityLineRequest;
import org.myweb.flowmat.crm.api.dto.request.OpportunityRequest;
import org.myweb.flowmat.crm.api.dto.request.StepDateRequest;
import org.myweb.flowmat.crm.api.dto.request.StepRepeatRequest;
import org.myweb.flowmat.crm.api.dto.response.CrmActivityResponse;
import org.myweb.flowmat.crm.api.dto.response.CrmContactResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityChangeResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityLineResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityResponse;
import org.myweb.flowmat.crm.domain.entity.CrmActivity;
import org.myweb.flowmat.crm.domain.entity.CrmContact;
import org.myweb.flowmat.crm.domain.entity.Opportunity;
import org.myweb.flowmat.crm.domain.entity.OpportunityChange;
import org.myweb.flowmat.crm.domain.entity.OpportunityLine;
import org.myweb.flowmat.crm.repository.CrmActivityRepository;
import org.myweb.flowmat.crm.repository.CrmContactRepository;
import org.myweb.flowmat.crm.repository.OpportunityChangeRepository;
import org.myweb.flowmat.crm.repository.OpportunityLineRepository;
import org.myweb.flowmat.crm.repository.OpportunityRepository;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.flowmat.SalesOrderQuery;
import org.myweb.flowmat.crm.flowmat.SalesOrderView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.global.IdGenerator;
import org.myweb.flowmat.crm.global.paging.ListPredicates;
import org.myweb.flowmat.crm.global.CreateRequests;
import org.myweb.flowmat.crm.global.DocumentNumbers;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CRM-lite (FlowMat ADR-060): the people at a partner, what happened with them and what to do next, and
 * the deals worked on with customers up to a quote. Partners, items and quotes are read from FlowMat only (the {@code flowmat} package).
 *
 * <p>FlowMat is asked over HTTP, so never inside a transaction: each write asks first (who, may they, which partner, items or quote),
 * then opens a short transaction that locks the row and checks again what may have changed meanwhile, and words its answer after it.
 * The names the answer needs are asked for before saving too, and the adapters remember them for the request: asked for after, a FlowMat that
 * went away meanwhile would turn a save into a failure, and the person would save again.
 */
@Service
@RequiredArgsConstructor
public class CrmService {
    public static final Set<String> KINDS = Set.of("call", "meeting", "email", "visit", "note");
    public static final List<String> STAGES = List.of(Opportunity.LEAD, Opportunity.QUALIFIED, Opportunity.PROPOSAL, Opportunity.WON,
        Opportunity.LOST);
    public static final Set<String> LOST_CATEGORIES = Set.of("price", "delivery", "spec", "competitor", "customer", "other");
    private static final String KEY = "opportunity|";
    private static final int MAX_LINES = 200;
    private static final int MAX_BULK = 200;
    private static final int MAX_ACTIVITIES = 200;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("happenedOn"), Sort.Order.desc("createdAt"), Sort.Order.desc("activityId"));
    private static final int SCALE = 4;
    private static final int MAX_INTEGER_DIGITS = 10;

    private final CrmContactRepository contacts;
    private final CrmActivityRepository activities;
    private final OpportunityRepository opportunities;
    private final OpportunityLineRepository lines;
    private final OpportunityChangeRepository changes;
    private final PartnerQuery partners;
    private final SalesOrderQuery salesOrders;
    private final ItemQuery items;
    private final ProjectAccess access;
    private final CurrentUser user;
    private final IdGenerator ids;
    private final TransactionTemplate transaction;
    private final CreateRequests requests;
    private final ContactMerges merges;

    // Contacts (decision 2).

    /** A partner's contacts, or all of the project's, switched-off ones too, by name. */
    public List<CrmContactResponse> contacts(String projectId, String partnerId) {
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> names = partnerNames(project);
        Map<String, String> into = merges.of(project);
        return contacts.findAllByProjectId(project).stream()
            .filter(one -> Fields.blank(partnerId) || partnerId.trim().equals(one.getPartnerId()))
            .sorted(Comparator.comparing(CrmContact::getContactName, String.CASE_INSENSITIVE_ORDER))
            .map(one -> contact(one, names, into.get(one.getContactId()))).toList();
    }

    public CrmContactResponse addContact(CrmContactRequest request) {
        if (request == null) {
            throw Fields.bad("Send the contact.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        PartnerView partner = partner(project, Fields.required(request.partnerId(), "partnerId"));
        partnerNames(project);
        CrmContact made = newContact(project, partner, request, user.requireId());
        String contactId = requests.once(project, request.requestId(), "contact", request, () -> {
            partners.hold(made.getPartnerId());
            return contacts.saveAndFlush(made).getContactId();
        });
        return contact(contactId);
    }

    /** One contact as it is now; the caller has checked who asks. */
    CrmContactResponse contact(String contactId) {
        CrmContact found = contacts.findById(contactId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return contact(found, partnerNames(found.getProjectId()), merges.of(found.getProjectId()).get(contactId));
    }

    /** A contact as the request has it, checked but not saved. */
    CrmContact newContact(String project, PartnerView partner, CrmContactRequest request, String userId) {
        CrmContact contact = new CrmContact();
        contact.setContactId(ids.generate());
        contact.setProjectId(project);
        contact.setPartnerId(partner.partnerId());
        contact.setActive(request.active() == null || request.active());
        contact.setVersion(0);
        contact.setCreatedBy(userId);
        contact.setCreatedAt(now());
        fill(contact, request);
        return contact;
    }

    /** Changes a contact whole from the version the form loaded; its partner stays. */
    public CrmContactResponse changeContact(String contactId, CrmContactRequest request) {
        CrmContact opened = contacts.findById(contactId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(opened.getProjectId());
        if (request == null) {
            throw Fields.bad("Send the contact.");
        }
        String userId = user.requireId();
        partnerNames(opened.getProjectId());
        CrmContact saved = transaction.execute(status -> {
            CrmContact contact = contacts.findForUpdate(contactId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (request.expectedVersion() == null || request.expectedVersion() != contact.getVersion()) {
                throw conflict("The contact changed since it was opened; reload it and try again.");
            }
            merges.requireNotMerged(contactId);
            fill(contact, request);
            if (request.active() != null) {
                contact.setActive(request.active());
            }
            contact.setVersion(contact.getVersion() + 1);
            contact.setUpdatedBy(userId);
            contact.setUpdatedAt(now());
            return contacts.saveAndFlush(contact);
        });
        return contact(saved, partnerNames(saved.getProjectId()), null);
    }

    private void fill(CrmContact contact, CrmContactRequest request) {
        String name = Fields.text(request.contactName(), "contactName", 50);
        if (name == null) {
            throw Fields.bad("Name the contact.");
        }
        String phone = Fields.phone(request.phone());
        String email = Fields.email(request.email());
        contact.setContactName(name);
        contact.setJobTitle(Fields.text(request.jobTitle(), "jobTitle", 50));
        contact.setPhone(phone);
        contact.setEmail(email);
        contact.setNote(Fields.text(request.note(), "note", 500));
    }

    // Activities and follow-ups (decisions 3 and 6).

    /** What happened, newest first; a partner or an opportunity keeps only theirs. With a limit, that many of them from a page on, from 0. */
    public List<CrmActivityResponse> activities(String projectId, String partnerId, String opportunityId, Integer limit, Integer page) {
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("projectId", project);
        wanted.put("partnerId", Fields.blank(partnerId) ? null : partnerId.trim());
        wanted.put("opportunityId", Fields.blank(opportunityId) ? null : opportunityId.trim());
        int at = page == null ? 0 : page;
        if (limit == null ? page != null : limit < 1 || limit > MAX_ACTIVITIES || at < 0 || at > 100_000) {
            throw Fields.bad("limit is 1 to " + MAX_ACTIVITIES + ", and page is 0 or more with a limit.");
        }
        Specification<CrmActivity> theirs = (root, query, cb) -> ListPredicates.equal(cb, root, wanted);
        return activityResponses(project, limit == null ? activities.findAll(theirs, NEWEST_FIRST)
            : activities.findBy(theirs, query -> query.slice(PageRequest.of(at, limit, NEWEST_FIRST))).getContent());
    }

    /** Next steps not done yet, the earliest date first and those with no date last. */
    public List<CrmActivityResponse> followUps(String projectId) {
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        return activityResponses(project, activities.findAllByProjectIdAndNextStepIsNotNullAndNextStepDoneAtIsNull(project).stream()
            .sorted(Comparator.comparing(CrmActivity::getNextStepOn, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(CrmActivity::getCreatedAt))
            .toList());
    }

    public CrmActivityResponse log(CrmActivityRequest request) {
        if (request == null) {
            throw Fields.bad("Send the activity.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        PartnerView partner = partner(project, Fields.required(request.partnerId(), "partnerId"));
        CrmActivity made = activity(project, partner, request, request.opportunityId(), user.requireId());
        partnerNames(project);
        String activityId = requests.once(project, request.requestId(), "activity", request, () -> {
            partners.hold(made.getPartnerId());
            holdContact(made);
            return activities.saveAndFlush(made).getActivityId();
        });
        return activityResponses(project, List.of(activities.findById(activityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND)))).get(0);
    }

    /** Keeps the activity's contact from being merged away until the activity is saved, and refuses one that was. Before any activity is locked. */
    private void holdContact(CrmActivity made) {
        if (made != null && made.getContactId() != null) {
            contacts.findForUpdate(made.getContactId());
            merges.requireNotMerged(made.getContactId());
        }
    }

    /** The activity the request asks for, checked but not saved. */
    private CrmActivity activity(String project, PartnerView partner, CrmActivityRequest request, String opportunityId, String userId) {
        String kind = request.kind() == null ? null : request.kind().trim().toLowerCase(Locale.ROOT);
        if (kind == null || !KINDS.contains(kind)) {
            throw Fields.bad("kind is call, meeting, email, visit or note.");
        }
        if (request.happenedOn() == null) {
            throw Fields.bad("happenedOn is required.");
        }
        String summary = Fields.text(request.summary(), "summary", 500);
        if (summary == null) {
            throw Fields.bad("Say what happened.");
        }
        String nextStep = Fields.text(request.nextStep(), "nextStep", 200);
        if (nextStep == null && request.nextStepOn() != null) {
            throw Fields.bad("Say what the next step is, or leave its date out.");
        }
        if (!Fields.blank(request.contactId())) {
            CrmContact contact = contacts.findById(request.contactId().trim()).orElse(null);
            if (contact == null || !contact.getProjectId().equals(project) || !contact.getPartnerId().equals(partner.partnerId())) {
                throw Fields.bad("Choose a contact at " + partner.partnerName() + ".");
            }
        }
        if (!Fields.blank(opportunityId)) {
            Opportunity opportunity = opportunities.findById(opportunityId.trim()).orElse(null);
            if (opportunity == null || !opportunity.getProjectId().equals(project) || !opportunity.getPartnerId().equals(partner.partnerId())) {
                throw Fields.bad("Choose an opportunity with " + partner.partnerName() + ".");
            }
        }
        CrmActivity activity = new CrmActivity();
        activity.setActivityId(ids.generate());
        activity.setProjectId(project);
        activity.setPartnerId(partner.partnerId());
        activity.setContactId(Fields.blank(request.contactId()) ? null : request.contactId().trim());
        activity.setOpportunityId(Fields.blank(opportunityId) ? null : opportunityId.trim());
        activity.setKind(kind);
        activity.setHappenedOn(request.happenedOn());
        activity.setSummary(summary);
        activity.setNextStep(nextStep);
        activity.setNextStepOn(request.nextStepOn());
        String every = StepRepeats.every(request.repeatEvery());
        if (every != null && nextStep == null) {
            throw Fields.bad("Say what the next step is, or leave its repeating out.");
        }
        StepRepeats.set(activity, every);
        activity.setCreatedBy(userId);
        activity.setCreatedAt(now());
        return activity;
    }

    /**
     * Marks an activity's next step done; again, it stays as it is. With a follow-up, what came of it is logged with the same partner
     * and opportunity, both or neither; sent again, that is refused, so nothing is logged twice. A step that repeats leaves its next
     * turn behind, one however often it is finished: see {@link #comeAgain}.
     */
    public CrmActivityResponse done(String activityId, CrmActivityRequest followUp) {
        CrmActivity opened = openedStep(activityId);
        String project = opened.getProjectId();
        CrmActivity next = followUp == null ? null
            : activity(project, partner(project, opened.getPartnerId()), followUp, opened.getOpportunityId(), user.requireId());
        String userId = user.requireId();
        CrmActivity saved = transaction.execute(status -> {
            partners.hold(opened.getPartnerId());
            // In the order of their ids, as a merge locks them; the next turn may point at the finished step's contact.
            Stream.of(opened.getContactId(), next == null ? null : next.getContactId()).filter(Objects::nonNull).distinct().sorted()
                .forEach(contacts::findForUpdate);
            holdContact(next);
            CrmActivity activity = activities.findForUpdate(activityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (activity.getNextStepDoneAt() == null) {
                if (!Objects.equals(activity.getContactId(), opened.getContactId())) {
                    throw conflict("This record was changed; reload it and try again.");
                }
                activity.setNextStepDoneAt(now());
                activities.saveAndFlush(activity);
                if (activity.getRepeatEvery() != null) {
                    comeAgain(activity, next, userId);
                }
            } else if (next != null) {
                throw conflict("This next step is done already.");
            }
            if (next != null) {
                activities.saveAndFlush(next);
            }
            return activity;
        });
        return activityResponses(project, List.of(saved)).get(0);
    }

    /**
     * The next turn of a step just finished. It hangs on what came of this one; where nothing was written of that, or that has a next
     * step of its own, on a note that this one was finished.
     */
    private void comeAgain(CrmActivity done, CrmActivity followUp, String userId) {
        CrmActivity on = followUp;
        if (followUp == null || followUp.getNextStep() != null) {
            on = new CrmActivity();
            on.setActivityId(ids.generate());
            on.setProjectId(done.getProjectId());
            on.setPartnerId(done.getPartnerId());
            on.setContactId(done.getContactId());
            on.setOpportunityId(done.getOpportunityId());
            on.setKind("note");
            on.setHappenedOn(StepRepeats.today());
            on.setSummary(done.getNextStep() + (followUp == null ? " 끝냄" : " 되풀이"));
            on.setCreatedBy(userId);
            on.setCreatedAt(now());
        }
        int turn = StepRepeats.nextTurn(done, StepRepeats.today());
        on.setNextStep(done.getNextStep());
        on.setNextStepOn(StepRepeats.on(done, turn));
        on.setRepeatEvery(done.getRepeatEvery());
        on.setRepeatFrom(done.getRepeatFrom());
        on.setRepeatTurn(turn);
        activities.saveAndFlush(on);
    }

    /** Makes a next step not done yet repeat from its day on, or ends that; the step itself stays. */
    public CrmActivityResponse repeat(String activityId, StepRepeatRequest request) {
        String project = openedStep(activityId).getProjectId();
        if (request == null) {
            throw Fields.bad("Say how often it repeats, or null to end that.");
        }
        String every = StepRepeats.every(request.repeatEvery());
        CrmActivity saved = transaction.execute(status -> {
            CrmActivity activity = activities.findForUpdate(activityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (activity.getNextStepDoneAt() != null) {
                throw conflict("This next step is done already.");
            }
            StepRepeats.set(activity, every);
            return activities.saveAndFlush(activity);
        });
        return activityResponses(project, List.of(saved)).get(0);
    }

    /** Moves a next step not done yet to another day, or to none. One that repeats comes again when it would have. */
    public CrmActivityResponse reschedule(String activityId, StepDateRequest request) {
        String project = openedStep(activityId).getProjectId();
        if (request == null) {
            throw Fields.bad("Send the new date.");
        }
        CrmActivity saved = transaction.execute(status -> {
            CrmActivity activity = activities.findForUpdate(activityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (activity.getNextStepDoneAt() != null) {
                throw conflict("This next step is done already.");
            }
            activity.setNextStepOn(request.nextStepOn());
            return activities.saveAndFlush(activity);
        });
        return activityResponses(project, List.of(saved)).get(0);
    }

    /** An activity the signed-in user may change, with a next step. */
    private CrmActivity openedStep(String activityId) {
        CrmActivity activity = activities.findById(activityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(activity.getProjectId());
        if (activity.getNextStep() == null) {
            throw conflict("This activity has no next step.");
        }
        partnerNames(activity.getProjectId());
        return activity;
    }

    // Opportunities (decisions 4 and 5).

    /** The project's opportunities, newest number first; a stage keeps only those at it, and open only those neither won nor lost. */
    public List<OpportunityResponse> opportunities(String projectId, String stage, boolean open) {
        String project = Fields.required(projectId, "projectId");
        access.requireProjectReadAccess(project);
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("projectId", project);
        wanted.put("stage", Fields.blank(stage) ? null : stage.trim());
        return responses(project, opportunities.findAll((root, query, cb) -> open
                ? cb.and(ListPredicates.equal(cb, root, wanted), cb.not(root.get("stage").in(Opportunity.WON, Opportunity.LOST)))
                : ListPredicates.equal(cb, root, wanted)).stream()
            .sorted(Comparator.comparing(Opportunity::getOpportunityNumber, DocumentNumbers.ORDER).reversed()).toList());
    }

    List<OpportunityResponse> responses(String project, List<Opportunity> found) {
        Map<String, String> names = partnerNames(project);
        Map<String, List<OpportunityLineResponse>> linesOf = lineResponses(project, found.stream().map(Opportunity::getOpportunityId).toList());
        Map<String, LocalDate> lastOn = lastActivities(project, found.stream().map(Opportunity::getOpportunityId).toList());
        Map<String, OffsetDateTime> since = stagesSince(found.stream().map(Opportunity::getOpportunityId).toList());
        return found.stream().map(one -> opportunity(one, names, linesOf, lastOn, since)).toList();
    }

    public OpportunityResponse opportunity(String opportunityId) {
        Opportunity found = opportunities.findById(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectReadAccess(found.getProjectId());
        return opportunity(found);
    }

    public OpportunityResponse open(OpportunityRequest request) {
        if (request == null) {
            throw Fields.bad("Send the opportunity.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        Opportunity opportunity = new Opportunity();
        opportunity.setOpportunityId(ids.generate());
        opportunity.setProjectId(project);
        opportunity.setVersion(0);
        String userId = user.requireId();
        String owner = owner(project, request, userId);
        opportunity.setOwnerId(owner);
        opportunity.setCreatedBy(userId);
        opportunity.setCreatedAt(now());
        PartnerView partner = partner(project, Fields.required(request.partnerId(), "partnerId"));
        Map<String, ItemView> known = itemsOf(project, request);
        partnerNames(project);
        String opportunityId = requests.once(project, request.requestId(), "opportunity", request, () -> {
            partners.hold(partner.partnerId());
            List<OpportunityLine> built = fill(opportunity, request, true, partner, known);
            opportunities.lockKey(KEY + project);
            opportunity.setOpportunityNumber(String.format(Locale.ROOT, "OPP-%04d", opportunities.countByProjectId(project) + 1));
            opportunities.saveAndFlush(opportunity);
            saveLines(opportunity, built);
            return opportunity.getOpportunityId();
        });
        return opportunity(opportunities.findById(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND)));
    }

    /** Changes an opportunity whole from the version the form loaded; its customer stays once a quote is linked. */
    public OpportunityResponse change(String opportunityId, OpportunityRequest request) {
        Opportunity opened = opportunities.findById(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        String project = opened.getProjectId();
        access.requireProjectWriteAccess(project);
        if (request == null) {
            throw Fields.bad("Send the opportunity.");
        }
        requireVersion(opened, request);
        String userId = user.requireId();
        PartnerView partner = partner(project, Fields.required(request.partnerId(), "partnerId"));
        Map<String, ItemView> known = itemsOf(project, request);
        String owner = owner(project, request, opened.getOwnerId());
        askForAnswer(opened);
        Opportunity saved = transaction.execute(status -> {
            partners.hold(partner.partnerId());
            Opportunity opportunity = opportunities.findForUpdate(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            requireVersion(opportunity, request);
            Map<String, String> before = tracked(opportunity);
            opportunity.setOwnerId(owner);
            String partnerBefore = opportunity.getPartnerId();
            List<OpportunityLine> built = fill(opportunity, request, false, partner, known);
            if (opportunity.getSalesOrderId() != null && !partnerBefore.equals(opportunity.getPartnerId())) {
                throw conflict(opportunity.getOpportunityNumber() + " has a quote for its customer; the customer stays.");
            }
            touch(opportunity, userId, before);
            if (built != null) {
                lines.deleteAllOfOpportunity(opportunity.getOpportunityId());
                saveLines(opportunity, built);
            }
            return opportunity;
        });
        return opportunity(saved);
    }

    /**
     * Gives many deals to another owner, or moves their expected close: all of them, or none when one changed since it was read. Each is
     * kept in its own history. Says how many it changed; those that were so already stay as they are.
     */
    public int changeMany(BulkChangeRequest request) {
        if (request == null) {
            throw Fields.bad("Send the change.");
        }
        String project = Fields.required(request.projectId(), "projectId");
        access.requireProjectWriteAccess(project);
        List<BulkChangeRequest.Deal> sent = request.deals() == null ? List.of() : request.deals();
        if (sent.isEmpty() || sent.size() > MAX_BULK) {
            throw Fields.bad("Choose 1 to " + MAX_BULK + " opportunities.");
        }
        Map<String, Long> versions = new LinkedHashMap<>();
        for (BulkChangeRequest.Deal one : sent) {
            if (one == null || one.expectedVersion() == null || versions.put(Fields.required(one.opportunityId(), "opportunityId"), one.expectedVersion()) != null) {
                throw Fields.bad("Send each opportunity once, with the version it was read at.");
            }
        }
        Consumer<Opportunity> change = switch (request.change() == null ? "" : request.change()) {
            case "owner" -> {
                String owner = member(project, Fields.required(request.ownerId(), "ownerId"));
                yield one -> one.setOwnerId(owner);
            }
            case "closeOn" -> one -> one.setExpectedCloseOn(request.expectedCloseOn());
            default -> throw Fields.bad("change is owner or closeOn.");
        };
        String userId = user.requireId();
        return transaction.execute(status -> {
            List<Opportunity> found = opportunities.findAllForUpdate(versions.keySet());
            if (found.size() < versions.size() || found.stream().anyMatch(one -> !one.getProjectId().equals(project))) {
                throw Fields.bad("Choose opportunities of this project.");
            }
            String late = found.stream().filter(one -> one.getVersion() != versions.get(one.getOpportunityId())).map(Opportunity::getOpportunityNumber)
                .sorted(DocumentNumbers.ORDER).collect(Collectors.joining(", "));
            if (!late.isEmpty()) {
                throw conflict("Nothing was changed, as these changed since the list was read: " + late);
            }
            int changed = 0;
            for (Opportunity one : found) {
                Map<String, String> before = tracked(one);
                change.accept(one);
                if (!before.equals(tracked(one))) {
                    touch(one, userId, before);
                    changed++;
                }
            }
            return changed;
        });
    }

    /** Who the deal goes to: a member of the project, or whom it has when the request names no one or the same, even if they have left. */
    private String owner(String project, OpportunityRequest request, String now) {
        String wanted = Fields.text(request.ownerId(), "ownerId", 50);
        if (wanted == null || wanted.equals(now)) {
            return now;
        }
        return member(project, wanted);
    }

    private String member(String project, String wanted) {
        if (access.members(project).stream().noneMatch(one -> one.userId().equals(wanted))) {
            throw Fields.bad("Choose a member of this project as the owner.");
        }
        return wanted;
    }

    /** Asks FlowMat for what the answer says of this deal, before it is saved (see the class). */
    private void askForAnswer(Opportunity opened) {
        partnerNames(opened.getProjectId());
        lineResponses(opened.getProjectId(), List.of(opened.getOpportunityId()));
        if (opened.getSalesOrderId() != null) {
            salesOrders.find(opened.getProjectId(), opened.getSalesOrderId());
        }
    }

    private static void requireVersion(Opportunity opportunity, OpportunityRequest request) {
        if (request.expectedVersion() == null || request.expectedVersion() != opportunity.getVersion()) {
            throw conflict("The opportunity changed since it was opened; reload it and try again.");
        }
    }

    /** Saves the change, and what it changed of the fields {@link #tracked} keeps. */
    private void touch(Opportunity opportunity, String userId, Map<String, String> before) {
        opportunity.setVersion(opportunity.getVersion() + 1);
        opportunity.setUpdatedBy(userId);
        opportunity.setUpdatedAt(now());
        opportunities.saveAndFlush(opportunity);
        tracked(opportunity).forEach((field, value) -> {
            if (!Objects.equals(before.get(field), value)) {
                OpportunityChange change = new OpportunityChange();
                change.setChangeId(ids.generate());
                change.setOpportunityId(opportunity.getOpportunityId());
                change.setField(field);
                change.setOldValue(before.get(field));
                change.setNewValue(value);
                change.setChangedBy(userId);
                change.setChangedAt(opportunity.getUpdatedAt());
                changes.save(change);
            }
        });
    }

    /** The fields whose changes are kept, as the API writes them. */
    private static Map<String, String> tracked(Opportunity one) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("stage", one.getStage());
        values.put("amount", one.getExpectedAmount() == null ? null : one.getExpectedAmount().toPlainString());
        values.put("closeOn", one.getExpectedCloseOn() == null ? null : one.getExpectedCloseOn().toString());
        values.put("owner", one.getOwnerId());
        return values;
    }

    /** What changed on an opportunity, newest first. */
    public List<OpportunityChangeResponse> changes(String opportunityId) {
        Opportunity found = opportunities.findById(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectReadAccess(found.getProjectId());
        return changes.findAllByOpportunityIdOrderByChangedAtDescFieldAsc(opportunityId).stream().map(one -> new OpportunityChangeResponse(
            one.getField(), one.getOldValue(), one.getNewValue(), one.getChangedBy(), one.getChangedAt())).toList();
    }

    /** The items the request's lines name, as FlowMat has them now; those it does not know are left out, and {@link #lines} refuses them. */
    private Map<String, ItemView> itemsOf(String project, OpportunityRequest request) {
        return request.lines() == null ? Map.of() : items.findAll(project, request.lines().stream()
            .filter(line -> line != null && !Fields.blank(line.itemId())).map(line -> line.itemId().trim()).distinct().toList());
    }

    /**
     * Links the quote the opportunity led to (decision 5): a quote of the same customer in the project, one per opportunity and one
     * opportunity per quote. An opportunity before the proposal stage moves to it. The same quote again changes nothing.
     */
    public OpportunityResponse linkQuote(String opportunityId, String salesOrderId) {
        Opportunity opened = opportunities.findById(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        access.requireProjectWriteAccess(opened.getProjectId());
        String orderId = Fields.required(salesOrderId, "salesOrderId");
        if (alreadyLinked(opened, orderId)) {
            return opportunity(opened);
        }
        String userId = user.requireId();
        SalesOrderView order = salesOrders.find(opened.getProjectId(), orderId)
            .orElseThrow(() -> Fields.bad("Choose a quote of this project."));
        askForAnswer(opened);
        Opportunity saved = transaction.execute(status -> {
            Opportunity opportunity = opportunities.findForUpdate(opportunityId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
            if (alreadyLinked(opportunity, orderId)) {
                return opportunity;
            }
            if (!opportunity.getPartnerId().equals(order.partnerId())) {
                throw Fields.bad(order.orderNumber() + " is for another customer.");
            }
            opportunities.lockKey("quote|" + orderId);
            opportunities.findBySalesOrderId(orderId).ifPresent(other -> {
                throw conflict(order.orderNumber() + " belongs to " + other.getOpportunityNumber() + ".");
            });
            Map<String, String> before = tracked(opportunity);
            opportunity.setSalesOrderId(orderId);
            if (STAGES.indexOf(opportunity.getStage()) < STAGES.indexOf(Opportunity.PROPOSAL)) {
                opportunity.setStage(Opportunity.PROPOSAL);
            }
            touch(opportunity, userId, before);
            return opportunity;
        });
        return opportunity(saved);
    }

    /** Whether it has this quote; refused when it has another. */
    private static boolean alreadyLinked(Opportunity opportunity, String orderId) {
        if (opportunity.getSalesOrderId() != null && !opportunity.getSalesOrderId().equals(orderId)) {
            throw conflict(opportunity.getOpportunityNumber() + " has a quote already.");
        }
        return opportunity.getSalesOrderId() != null;
    }

    /**
     * Fills the opportunity from the request and returns the lines to save in place of its own, or null when the request keeps them
     * (decision 8). With lines the expected amount is their total in whole won, rounded half up.
     */
    private List<OpportunityLine> fill(Opportunity opportunity, OpportunityRequest request, boolean opening, PartnerView partner,
                                       Map<String, ItemView> known) {
        if (!partner.customer()) {
            throw Fields.bad(partner.partnerName() + " is not a customer.");
        }
        String title = Fields.text(request.title(), "title", 100);
        if (title == null) {
            throw Fields.bad("Give the opportunity a title.");
        }
        String stage = request.stage() == null || request.stage().isBlank() ? (opening ? Opportunity.LEAD : null)
            : request.stage().trim().toLowerCase(Locale.ROOT);
        if (stage == null || !STAGES.contains(stage)) {
            throw Fields.bad("stage is lead, qualified, proposal, won or lost.");
        }
        String lostReason = Fields.text(request.lostReason(), "lostReason", 500);
        if (Opportunity.LOST.equals(stage) && lostReason == null) {
            throw Fields.bad("Say why the opportunity was lost.");
        }
        String category = Fields.blank(request.lostCategory()) ? opportunity.getLostCategory() : request.lostCategory().trim().toLowerCase(Locale.ROOT);
        if (category != null && !LOST_CATEGORIES.contains(category)) {
            throw Fields.bad("lostCategory is price, delivery, spec, competitor, customer or other.");
        }
        BigDecimal amount = request.expectedAmount();
        if (amount != null && (amount.signum() < 0 || amount.setScale(0, RoundingMode.DOWN).compareTo(amount) != 0
            || amount.compareTo(new BigDecimal("999999999999999")) > 0)) {
            throw Fields.bad("expectedAmount is whole won, 0 or more.");
        }
        Integer probability = request.probability();
        if (probability != null && (probability < 0 || probability > 100)) {
            throw Fields.bad("probability is a whole percent from 0 to 100.");
        }
        List<OpportunityLine> built = request.lines() == null ? (opening ? List.of() : null)
            : lines(opportunity, request.lines(), known);
        BigDecimal total = built == null ? (lineTotal(lines.findAllByOpportunityIdInOrderByLineNo(
            List.of(opportunity.getOpportunityId())))) : lineTotal(built);
        if (total != null) {
            if (amount != null && amount.compareTo(total) != 0) {
                throw Fields.bad("With lines the expected amount is their total, " + total.toPlainString() + "; leave it out.");
            }
            amount = total;
        }
        opportunity.setPartnerId(partner.partnerId());
        opportunity.setTitle(title);
        opportunity.setStage(stage);
        opportunity.setLostReason(Opportunity.LOST.equals(stage) ? lostReason : null);
        opportunity.setLostCategory(Opportunity.LOST.equals(stage) ? category : null);
        opportunity.setExpectedAmount(amount == null ? null : amount.setScale(0, RoundingMode.DOWN));
        opportunity.setProbability(probability);
        opportunity.setExpectedCloseOn(request.expectedCloseOn());
        opportunity.setNote(Fields.text(request.note(), "note", 500));
        return built;
    }

    /**
     * The lines as sent: each an item of the opportunity's project that is not deleted (FlowMat answers; nothing holds the item there
     * meanwhile, docs/adr/ADR-001 decision 3), more than 0 of it at 0 or more each, to four decimals and ten whole digits like a quote line (FlowMat ADR-053 decision 3).
     */
    private List<OpportunityLine> lines(Opportunity opportunity, List<OpportunityLineRequest> sent, Map<String, ItemView> known) {
        if (sent.size() > MAX_LINES) {
            throw Fields.bad("An opportunity has at most " + MAX_LINES + " lines.");
        }
        List<OpportunityLine> built = new ArrayList<>();
        for (int i = 0; i < sent.size(); i++) {
            OpportunityLineRequest line = sent.get(i);
            if (line == null) {
                throw Fields.bad("A line is empty.");
            }
            String itemId = Fields.required(line.itemId(), "itemId");
            ItemView item = known.get(itemId);
            if (item == null) {
                throw Fields.bad("Line " + (i + 1) + ": choose an item of this project.");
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
            throw Fields.bad(where + " is required.");
        }
        if (zeroAllowed ? value.signum() < 0 : value.signum() <= 0) {
            throw Fields.bad(where + (zeroAllowed ? " cannot be below 0." : " must be more than 0."));
        }
        BigDecimal plain = value.stripTrailingZeros();
        if (plain.scale() > SCALE) {
            throw Fields.bad(where + " has more than four decimals.");
        }
        if (plain.precision() - plain.scale() > MAX_INTEGER_DIGITS) {
            throw Fields.bad(where + " has more than " + MAX_INTEGER_DIGITS + " digits before the decimal point.");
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
        Map<String, Opportunity> deals = opportunities.findAllById(found.stream().map(CrmActivity::getOpportunityId)
            .filter(Objects::nonNull).distinct().toList()).stream()
            .collect(Collectors.toMap(Opportunity::getOpportunityId, one -> one));
        return found.stream().map(one -> activityResponse(one, names, contactNames, deals.get(one.getOpportunityId()))).toList();
    }

    private static CrmActivityResponse activityResponse(CrmActivity one, Map<String, String> names, Map<String, String> contactNames,
                                                        Opportunity deal) {
        return new CrmActivityResponse(one.getActivityId(), one.getProjectId(), one.getPartnerId(),
            names.get(one.getPartnerId()), one.getContactId(), contactNames.get(one.getContactId()), one.getOpportunityId(),
            deal == null ? null : deal.getOpportunityNumber(), one.getKind(), one.getHappenedOn(), one.getSummary(), one.getNextStep(),
            one.getNextStepOn(), one.getNextStepDoneAt() != null, one.getNextStepDoneAt(), one.getCreatedBy(), one.getCreatedAt(),
            deal == null || deal.getOwnerId() == null ? one.getCreatedBy() : deal.getOwnerId(), one.getRepeatEvery(),
            one.getRepeatEvery() == null || one.getNextStepDoneAt() != null ? null : StepRepeats.on(one, StepRepeats.nextTurn(one, StepRepeats.today())));
    }

    private OpportunityResponse opportunity(Opportunity one) {
        return opportunity(one, partnerNames(one.getProjectId()), lineResponses(one.getProjectId(), List.of(one.getOpportunityId())),
            lastActivities(one.getProjectId(), List.of(one.getOpportunityId())), stagesSince(List.of(one.getOpportunityId())));
    }

    private Map<String, OffsetDateTime> stagesSince(List<String> opportunityIds) {
        return opportunityIds.isEmpty() ? Map.of() : changes.stagesSince(opportunityIds).stream()
            .collect(Collectors.toMap(OpportunityChangeRepository.StageSince::getOpportunityId, OpportunityChangeRepository.StageSince::getSince));
    }

    Map<String, LocalDate> lastActivities(String project, List<String> opportunityIds) {
        return opportunityIds.isEmpty() ? Map.of() : activities.lastActivities(project, opportunityIds).stream()
            .collect(Collectors.toMap(CrmActivityRepository.LastActivity::getOpportunityId, CrmActivityRepository.LastActivity::getLastOn));
    }

    /** Each opportunity's lines, by opportunity id, with the items as they are now; a deleted item's has the code and name it had, when FlowMat says. */
    private Map<String, List<OpportunityLineResponse>> lineResponses(String project, Collection<String> opportunityIds) {
        if (opportunityIds.isEmpty()) {
            return Map.of();
        }
        List<OpportunityLine> found = lines.findAllByOpportunityIdInOrderByLineNo(opportunityIds);
        Map<String, ItemView> itemsNow = items.names(project, found.stream().map(OpportunityLine::getItemId).distinct().toList());
        return found.stream().collect(Collectors.groupingBy(OpportunityLine::getOpportunityId, Collectors.mapping(line -> {
            ItemView item = itemsNow.get(line.getItemId());
            return new OpportunityLineResponse(line.getLineNo(), line.getItemId(), item == null ? null : item.itemCode(),
                item == null ? null : item.itemName(), item == null ? null : item.unitCode(), line.getQuantity(), line.getUnitPrice(),
                line.getQuantity().multiply(line.getUnitPrice()).setScale(SCALE, RoundingMode.HALF_UP));
        }, Collectors.toList())));
    }

    private OpportunityResponse opportunity(Opportunity one, Map<String, String> names, Map<String, List<OpportunityLineResponse>> linesOf,
                                            Map<String, LocalDate> lastOn, Map<String, OffsetDateTime> since) {
        SalesOrderView order = one.getSalesOrderId() == null ? null : salesOrders.find(one.getProjectId(), one.getSalesOrderId()).orElse(null);
        return new OpportunityResponse(one.getOpportunityId(), one.getProjectId(), one.getOpportunityNumber(), one.getPartnerId(),
            names.get(one.getPartnerId()), one.getTitle(), one.getStage(), one.getExpectedAmount(), one.getProbability(),
            weighted(one), one.getExpectedCloseOn(), one.getOwnerId(), one.getLostReason(), one.getNote(), one.getSalesOrderId(),
            order == null ? null : order.orderNumber(), order == null ? null : order.status(),
            linesOf.getOrDefault(one.getOpportunityId(), List.of()), lastOn.get(one.getOpportunityId()), one.getLostCategory(), since.get(one.getOpportunityId()),
            one.getVersion(), one.getCreatedBy(), one.getCreatedAt(), one.getUpdatedBy(),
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

    private static CrmContactResponse contact(CrmContact one, Map<String, String> names, String mergedInto) {
        return new CrmContactResponse(one.getContactId(), one.getProjectId(), one.getPartnerId(), names.get(one.getPartnerId()),
            one.getContactName(), one.getJobTitle(), one.getPhone(), one.getEmail(), one.getNote(), one.isActive(), one.getVersion(),
            one.getCreatedBy(), one.getCreatedAt(), one.getUpdatedBy(), one.getUpdatedAt(), mergedInto);
    }

    Map<String, String> partnerNames(String project) {
        return partners.list(project).stream().collect(Collectors.toMap(PartnerView::partnerId, PartnerView::partnerName, (a, b) -> a));
    }

    private PartnerView partner(String project, String partnerId) {
        return partners.find(project, partnerId).orElseThrow(() -> Fields.bad("Choose a partner of this project."));
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static BusinessException conflict(String message) {
        return new BusinessException(ErrorCode.CONFLICT, message);
    }
}
