package org.myweb.flowmat.crm.global.paging;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import org.myweb.flowmat.crm.global.StorableText;

/** The conditions paged lists share (FlowMat ADR-103). */
public final class ListPredicates {

    private ListPredicates() {
    }

    /** Each field is its value; a field without one is not looked at. Refused with a character the database cannot hold. */
    public static Predicate equal(CriteriaBuilder cb, Root<?> root, Map<String, String> wanted) {
        return cb.and(wanted.entrySet().stream().filter(one -> one.getValue() != null).map(one -> {
            StorableText.require(one.getValue(), one.getKey());
            return cb.equal(root.get(one.getKey()), one.getValue());
        }).toArray(Predicate[]::new));
    }

    /** What comes after the cursor in a list read newest first by a time and an id. */
    public static Predicate after(CriteriaBuilder cb, Root<?> root, String time, String id, KeysetCursor cursor) {
        Expression<OffsetDateTime> at = root.get(time);
        // The first condition follows from the second; an index can start from it, and could not from the "or".
        return cb.and(cb.lessThanOrEqualTo(at, cursor.at()),
            cb.or(cb.lessThan(at, cursor.at()), cb.lessThan(root.get(id), cursor.id())));
    }

    /** The text in any of the fields, ignoring case; % and _ stand for themselves. Refused with a character the database cannot hold. */
    public static Predicate contains(CriteriaBuilder cb, Root<?> root, String text, String... fields) {
        StorableText.require(text, "q");
        String pattern = "%" + text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return cb.or(Arrays.stream(fields).map(field -> cb.like(cb.lower(root.get(field)), pattern, '\\')).toArray(Predicate[]::new));
    }
}
