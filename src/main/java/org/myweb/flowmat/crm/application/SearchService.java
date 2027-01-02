package org.myweb.flowmat.crm.application;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.api.dto.response.SearchResponse;
import org.myweb.flowmat.crm.api.dto.response.SearchResponse.Activity;
import org.myweb.flowmat.crm.api.dto.response.SearchResponse.Contact;
import org.myweb.flowmat.crm.api.dto.response.SearchResponse.Deal;
import org.myweb.flowmat.crm.api.dto.response.SearchResponse.Partner;
import org.myweb.flowmat.crm.flowmat.PartnerQuery;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.global.Fields;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * One search over a project's deals, contacts, customers and activities. Every word must be somewhere in a row or in its partner's name;
 * digits are also looked for in phone numbers, however those are written. Names are FlowMat's, so it is asked before the database.
 */
@Service
@RequiredArgsConstructor
public class SearchService {
    private static final int SHOWN = 10;
    private static final int SHOWN_DEALS_OF_ONE = 3;
    private static final int MIN_LENGTH = 2;
    private static final int MIN_DIGITS = 3;

    /** Digits only, with +82 as the 0 that stands for it at home: what a phone shows and what was typed are often not alike. */
    private static final String ABROAD = "^\\s*\\+82[\\s()-]*0?\\)?";
    private static final String DIGITS = "regexp_replace(regexp_replace(%s, '" + ABROAD + "', '0'), '\\D', '', 'g')";
    private static final String DEAL = "select o.opportunity_id, o.opportunity_number, o.title, o.stage, o.partner_id from opportunity o";

    private final ProjectAccess access;
    private final PartnerQuery partners;
    private final CrmMaster master;
    private final JdbcClient jdbc;

    public SearchResponse search(String projectId, String text) {
        String project = Fields.required(projectId, "projectId");
        String wanted = Fields.text(text, "q", 100);
        if (wanted == null || wanted.length() < MIN_LENGTH) {
            throw Fields.bad("q is at least " + MIN_LENGTH + " characters.");
        }
        access.requireProjectReadAccess(project);
        Map<String, PartnerView> known = partners.list(project).stream()
            .collect(Collectors.toMap(PartnerView::partnerId, Function.identity(), (a, b) -> a));
        Words words = new Words(project, wanted, known.values());

        List<String> more = new ArrayList<>();
        List<Deal> deals = shown("deals", more, words.query(DEAL + " where o.project_id = :project and "
            + words.inAll("o.partner_id", "o.title", "o.opportunity_number", "o.note")
            + " order by o.stage in ('won', 'lost'), coalesce(o.updated_at, o.created_at) desc, o.opportunity_id limit :limit", deal(known)));
        List<Contact> contacts = shown("contacts", more, words.query("select * from crm_contact c where c.project_id = :project and ("
            + words.inAll("c.partner_id", "c.contact_name", "c.job_title", "c.email", "c.note") + words.orDigits("c.phone")
            + ") order by c.active desc, c.contact_name, c.contact_id limit :limit", (row, at) -> new Contact(row.getString("contact_id"),
                row.getString("contact_name"), row.getString("job_title"), row.getString("phone"), row.getString("partner_id"),
                name(known, row.getString("partner_id")), row.getBoolean("active"))));
        List<Partner> found = shown("partners", more, master.local()
            // One merged into another is not found itself: what it was called and its numbers find the one that took its place.
            ? words.query("select * from crm_customer c where c.project_id = :project and not exists (select 1 from crm_customer_merge g "
                + "where g.merged_id = c.customer_id) and (" + words.inAll(null, "c.customer_name", "c.email")
                + words.orDigits("c.phone", "c.business_number") + " or exists (select 1 from crm_customer_merge g join crm_customer m "
                + "on m.customer_id = g.merged_id where g.kept_id = c.customer_id and (" + words.inAll(null, "m.customer_name", "m.email")
                + words.orDigits("m.phone", "m.business_number") + "))) order by c.active desc, c.customer_name limit :limit", (row, at) -> new Partner(row.getString("customer_id"),
                    row.getString("customer_name"), row.getString("phone"), row.getBoolean("active")))
            : words.partners());
        List<Activity> activities = shown("activities", more, words.query("""
            select a.*, c.contact_name, o.opportunity_number from crm_activity a
                left join crm_contact c on c.contact_id = a.contact_id left join opportunity o on o.opportunity_id = a.opportunity_id
            where a.project_id = :project and %s and %s
            order by a.happened_on desc, a.created_at desc, a.activity_id limit :limit
            """.formatted(words.inAll("a.partner_id", "a.summary", "a.next_step", "c.contact_name"), words.inAny("a.summary", "a.next_step")),
            (row, at) -> new Activity(row.getString("activity_id"), row.getString("kind"), row.getObject("happened_on", LocalDate.class),
                row.getString("summary"), row.getString("next_step"), name(known, row.getString("partner_id")), row.getString("contact_name"),
                row.getString("opportunity_id"), row.getString("opportunity_number"))));

        return new SearchResponse(deals, contacts, found, activities, openDeals(project, known,
            Stream.concat(contacts.stream().map(Contact::partnerId), found.stream().map(Partner::partnerId)).distinct().toList()), more);
    }

    private Map<String, List<Deal>> openDeals(String project, Map<String, PartnerView> known, List<String> partnerIds) {
        if (partnerIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("""
                select * from (select o.*, row_number() over (partition by o.partner_id order by coalesce(o.updated_at, o.created_at) desc) as place
                    from opportunity o where o.project_id = :project and o.partner_id in (:partners) and o.stage not in ('won', 'lost')) ranked
                where place <= :limit order by place
                """)
            .param("project", project).param("partners", partnerIds).param("limit", SHOWN_DEALS_OF_ONE).query(deal(known)).list().stream()
            .collect(Collectors.groupingBy(Deal::partnerId, LinkedHashMap::new, Collectors.toList()));
    }

    private static RowMapper<Deal> deal(Map<String, PartnerView> known) {
        return (row, at) -> new Deal(row.getString("opportunity_id"), row.getString("opportunity_number"), row.getString("title"),
            row.getString("stage"), row.getString("partner_id"), name(known, row.getString("partner_id")));
    }

    private static String name(Map<String, PartnerView> known, String partnerId) {
        PartnerView partner = known.get(partnerId);
        return partner == null ? null : partner.partnerName();
    }

    private static <T> List<T> shown(String kind, List<String> more, List<T> found) {
        if (found.size() > SHOWN) {
            more.add(kind);
        }
        return found.stream().limit(SHOWN).toList();
    }

    /** What was typed, as conditions on columns; the columns are this class's own, what was typed is only ever a parameter. */
    private final class Words {
        private final Map<String, Object> params = new HashMap<>();
        private final Collection<PartnerView> known;
        private final List<String> words;
        private final boolean digits;

        Words(String project, String text, Collection<PartnerView> known) {
            this.known = known;
            this.words = Arrays.stream(text.toLowerCase(Locale.ROOT).split("\\s+")).distinct().toList();
            String number = text.replaceFirst(ABROAD, "0").replaceAll("\\D", "");
            this.digits = text.matches("[0-9+()\\-.\\s]+") && number.length() >= MIN_DIGITS;
            params.put("project", project);
            params.put("limit", SHOWN + 1);
            if (digits) {
                params.put("digits", "%" + number + "%");
            }
            for (int i = 0; i < words.size(); i++) {
                String word = words.get(i);
                params.put("word" + i, "%" + word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
                params.put("named" + i, known.stream().filter(one -> has(one, word)).map(PartnerView::partnerId).toArray(String[]::new));
            }
        }

        /** Each word in one of the columns, or in the name of the partner that {@code partnerId} says. */
        String inAll(String partnerId, String... columns) {
            List<String> all = new ArrayList<>();
            for (int i = 0; i < words.size(); i++) {
                all.add("(" + in(i, columns) + (partnerId == null ? "" : " or " + partnerId + " = any(cast(:named" + i + " as varchar[]))") + ")");
            }
            return "(" + String.join(" and ", all) + ")";
        }

        String inAny(String... columns) {
            List<String> any = new ArrayList<>();
            for (int i = 0; i < words.size(); i++) {
                any.add(in(i, columns));
            }
            return "(" + String.join(" or ", any) + ")";
        }

        String orDigits(String... columns) {
            return !digits ? "" : Arrays.stream(columns).map(one -> " or " + DIGITS.formatted(one) + " like :digits").collect(Collectors.joining());
        }

        List<Partner> partners() {
            return known.stream().filter(one -> words.stream().allMatch(word -> has(one, word)))
                .sorted(Comparator.comparing(PartnerView::active).reversed().thenComparing(PartnerView::partnerName))
                .map(one -> new Partner(one.partnerId(), one.partnerName(), null, one.active())).limit(SHOWN + 1).toList();
        }

        <T> List<T> query(String sql, RowMapper<T> row) {
            return jdbc.sql(sql).params(params).query(row).list();
        }

        private static String in(int word, String... columns) {
            return Arrays.stream(columns).map(one -> "lower(" + one + ") like :word" + word).collect(Collectors.joining(" or "));
        }

        private static boolean has(PartnerView partner, String word) {
            return partner.partnerName().toLowerCase(Locale.ROOT).contains(word);
        }
    }
}
