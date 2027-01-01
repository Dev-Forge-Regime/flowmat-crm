package org.myweb.flowmat.crm.application;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.api.dto.response.OpportunityPageResponse;
import org.myweb.flowmat.crm.api.dto.response.OpportunityStageTotals;
import org.myweb.flowmat.crm.domain.entity.Opportunity;
import org.myweb.flowmat.crm.repository.OpportunityRepository;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.global.paging.KeysetCursor;
import org.myweb.flowmat.crm.global.paging.ListPredicates;
import org.myweb.flowmat.crm.global.StorableText;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** Opportunities a page at a time, newest first, and what each stage adds up to (FlowMat ADR-103). FlowMat is asked for
 * names between the reads, so they share no transaction. */
@Service
@RequiredArgsConstructor
public class OpportunitySearchService {

    /** More partner ids than this are not sent in one statement; the text says too little then. */
    private static final int MAX_PARTNERS = 10_000;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("opportunityId"));

    private final OpportunityRepository opportunities;
    private final CrmService crm;
    private final EntityManager entities;
    private final ProjectAccess access;

    /** @param text in the number, the title or the partner's name, ignoring case
     * @param ownerId only the deals this user works on; null for everyone's */
    public OpportunityPageResponse search(String projectId, String stage, String text, String ownerId, Integer limit, String cursor) {
        String project = readable(projectId);
        int size = KeysetCursor.limit(limit);
        KeysetCursor after = KeysetCursor.decode(cursor);
        String wanted = trimToNull(stage);
        if (wanted != null && !CrmService.STAGES.contains(wanted)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "stage is one of " + String.join(", ", CrmService.STAGES) + ".");
        }
        Specification<Opportunity> matching = matching(project, text, ownerId);
        Specification<Opportunity> spec = (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            where.add(matching.toPredicate(root, query, cb));
            if (wanted != null) {
                where.add(cb.equal(root.get("stage"), wanted));
            }
            if (after != null) {
                where.add(ListPredicates.after(cb, root, "createdAt", "opportunityId", after));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        KeysetCursor.Page<Opportunity> page = KeysetCursor.page(
            opportunities.findBy(spec, found -> found.sortBy(NEWEST_FIRST).limit(size + 1).all()),
            size, one -> new KeysetCursor(one.getCreatedAt(), one.getOpportunityId()));
        return new OpportunityPageResponse(crm.responses(project, page.rows()), page.nextCursor());
    }

    /**
     * Every stage in the order deals go through them, those with nothing at them too; an amount by its probability is rounded down to
     * whole won, one deal at a time.
     *
     * @param text only the deals {@link #search} finds with it
     */
    public List<OpportunityStageTotals> totals(String projectId, String text, String ownerId) {
        Specification<Opportunity> matching = matching(readable(projectId), text, ownerId);
        CriteriaBuilder cb = entities.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Opportunity> root = query.from(Opportunity.class);
        Expression<BigDecimal> amount = root.get("expectedAmount");
        Expression<BigDecimal> weighted = cb.function("trunc", BigDecimal.class,
            cb.quot(cb.prod(amount, root.<Integer>get("probability")), new BigDecimal(100)));
        query.select(cb.tuple(root.get("stage"), cb.count(root), cb.sum(amount), cb.sum(weighted), cb.count(weighted)))
            .where(matching.toPredicate(root, query, cb)).groupBy(root.get("stage"));
        Map<String, OpportunityStageTotals> found = entities.createQuery(query).getResultList().stream()
            .map(one -> new OpportunityStageTotals(one.get(0, String.class), one.get(1, Long.class), orZero(one.get(2, BigDecimal.class)),
                orZero(one.get(3, BigDecimal.class)), one.get(1, Long.class) - one.get(4, Long.class)))
            .collect(Collectors.toMap(OpportunityStageTotals::stage, one -> one));
        return CrmService.STAGES.stream()
            .map(stage -> found.getOrDefault(stage, new OpportunityStageTotals(stage, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0))).toList();
    }

    /** The project's deals with the text in the number, the title or the partner's name; all of them without a text. An owner keeps
     * only theirs. */
    private Specification<Opportunity> matching(String project, String text, String ownerId) {
        String needle = trimToNull(text);
        StorableText.require(needle, "q");
        String owner = trimToNull(ownerId);
        StorableText.require(owner, "ownerId");
        List<String> partners = needle == null ? List.of() : crm.partnerNames(project).entrySet().stream()
            .filter(one -> one.getValue().toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT))).map(Map.Entry::getKey).toList();
        if (partners.size() > MAX_PARTNERS) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Too many partners match; type more of the name.");
        }
        return (root, query, cb) -> {
            Predicate mine = owner == null ? cb.conjunction() : cb.equal(root.get("ownerId"), owner);
            Predicate here = cb.and(cb.equal(root.get("projectId"), project), mine);
            if (needle == null) {
                return here;
            }
            Predicate named = ListPredicates.contains(cb, root, needle, "opportunityNumber", "title");
            return cb.and(here, partners.isEmpty() ? named : cb.or(named, root.get("partnerId").in(partners)));
        };
    }

    private static BigDecimal orZero(BigDecimal sum) {
        return sum == null ? BigDecimal.ZERO : sum;
    }

    private String readable(String projectId) {
        String project = trimToNull(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "projectId is required.");
        }
        access.requireProjectReadAccess(project);
        return project;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
