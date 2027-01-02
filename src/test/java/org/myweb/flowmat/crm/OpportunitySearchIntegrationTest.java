package org.myweb.flowmat.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myweb.flowmat.crm.support.FakeFlowMat;
import org.myweb.flowmat.crm.support.IntegrationTestSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Opportunities a page at a time and what each stage adds up to (FlowMat ADR-103), carried over from FlowMat's
 * RunDealSearchIntegrationTest: the pages and the sums against the whole list sorted out here, in a project of its own.
 */
@AutoConfigureMockMvc
class OpportunitySearchIntegrationTest extends IntegrationTestSupport {

    private static final String OWNER = "search-owner";
    private static final int ROWS = 230;
    private static final Set<String> CLOSED = Set.of("won", "lost");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FakeFlowMat flowMat;

    private String project;

    /**
     * 230 deals with five partners in all five stages, ten to an instant, some with no amount or no probability, and activities on them
     * with next steps done and not.
     */
    @BeforeEach
    void records() {
        project = "prj-" + UUID.randomUUID().toString().substring(0, 12);
        flowMat.project(project, OWNER);
        for (int g = 0; g < 5; g++) {
            flowMat.partner(project, project + "-c" + g, "Bakery " + g + "%", true);
        }
        run("""
            insert into opportunity(opportunity_id, project_id, opportunity_number, partner_id, title, stage, expected_amount, probability, lost_reason,
                version, created_by, created_at)
            select '{p}-d' || g, '{p}', 'OPP-' || lpad(g::text, 4, '0'), '{p}-c' || g % 5, 'Bread_' || g, stage, case when g % 7 <> 0 then 1000 + g * 37 end,
                case when g % 6 <> 0 then g % 101 end, case when stage = 'lost' then 'Price' end, 0, 'demo-owner', {at}
            from generate_series(1, 230) g, lateral (select (array['lead', 'qualified', 'proposal', 'won', 'lost'])[1 + g / 5 % 5] stage) s
            """);
        run("""
            insert into crm_activity(activity_id, project_id, partner_id, opportunity_id, kind, happened_on, summary, next_step, next_step_on, next_step_done_at,
                created_by, created_at)
            select '{p}-a' || g, '{p}', '{p}-c' || g % 5, case when g % 2 = 0 then '{p}-d' || g % 5 + 5 end, 'call', date '2026-01-01' + g % 40, 'Called ' || g,
                case when g % 3 <> 0 then 'Call again' end, case when g % 3 = 1 then date '2026-02-01' + g % 9 end, case when g % 4 = 0 and g % 3 <> 0 then now() end,
                'demo-owner', {at} from generate_series(1, 100) g
            """);
    }

    @Test
    void theDealsPageAndAreFound() throws Exception {
        pages("/opportunities", "opportunityId", one -> OffsetDateTime.parse(one.path("createdAt").asText()), "projectId", project);
        List<JsonNode> deals = rows("/opportunities", "projectId", project);
        same(rows("/opportunities", "projectId", project, "open", "true"), deals, one -> !CLOSED.contains(one.path("stage").asText()));
        same(rows("/opportunities", "projectId", project, "stage", "won"), deals, one -> one.path("stage").asText().equals("won"));
        same(walk("/opportunities", "projectId", project, "stage", "lost", "limit", "9"), deals, one -> one.path("stage").asText().equals("lost"));
        same(walk("/opportunities", "projectId", project, "stage", "won", "q", "bakery 3%", "limit", "4"), deals,
            one -> one.path("stage").asText().equals("won") && one.path("partnerName").asText().equals("Bakery 3%"));
        same(walk("/opportunities", "projectId", project, "q", "bread_22"), deals, one -> one.path("title").asText().startsWith("Bread_22"));
        same(walk("/opportunities", "projectId", project, "q", "opp-0007"), deals, one -> one.path("opportunityNumber").asText().equals("OPP-0007"));
    }

    @Test
    void eachStageAddsUpToWhatTheBoardWorkedOut() throws Exception {
        List<JsonNode> deals = rows("/opportunities", "projectId", project);
        addUp(rows("/opportunities/totals", "projectId", project), deals, 40);
        List<JsonNode> found = walk("/opportunities", "projectId", project, "q", "bakery 3%");
        assertThat(found).hasSizeLessThan(deals.size());
        addUp(rows("/opportunities/totals", "projectId", project, "q", "bakery 3%"), found, 0);
        jdbc.update("delete from crm_activity where project_id = ?", project);
        jdbc.update("delete from opportunity where project_id = ?", project);
        assertThat(rows("/opportunities/totals", "projectId", project)).hasSize(5).allMatch(one -> one.path("count").asInt() == 0 && one.path("amount").asInt() == 0);
    }

    /** Each stage's sums are those of the deals at it, of which there are more than {@code least}. */
    private void addUp(List<JsonNode> totals, List<JsonNode> deals, int least) {
        assertThat(totals).extracting(one -> one.path("stage").asText()).containsExactly("lead", "qualified", "proposal", "won", "lost");
        for (JsonNode total : totals) {
            List<JsonNode> there = deals.stream().filter(one -> one.path("stage").equals(total.path("stage"))).toList();
            assertThat(there).hasSizeGreaterThan(least);
            assertThat(total.path("count").asInt()).isEqualTo(there.size());
            assertThat(total.path("amount").decimalValue()).isPositive().isEqualByComparingTo(sum(there, "expectedAmount"));
            assertThat(total.path("weighted").decimalValue()).isPositive().isEqualByComparingTo(sum(there, "weightedAmount"));
            assertThat(total.path("unjudged").asLong()).isPositive().isEqualTo(there.stream().filter(one -> one.path("weightedAmount").isNull()).count());
        }
    }

    @Test
    void theActivitiesOfADealAndTheNextStepsAreParts() throws Exception {
        List<JsonNode> all = rows("/crm-activities", "projectId", project);
        assertThat(all).hasSize(100);
        assertThat(rows("/crm-activities", "projectId", project, "opportunityId", project + "-d5")).isNotEmpty()
            .containsExactlyElementsOf(all.stream().filter(one -> one.path("opportunityId").asText().equals(project + "-d5")).toList());
        assertThat(rows("/crm-activities", "projectId", project, "partnerId", project + "-c2")).hasSize(20)
            .containsExactlyElementsOf(all.stream().filter(one -> one.path("partnerId").asText().equals(project + "-c2")).toList());
        same(rows("/crm-follow-ups", "projectId", project), all, one -> !one.path("nextStep").isNull() && !one.path("nextStepDone").asBoolean());
    }

    @Test
    void oneSearchLooksEverywhere() throws Exception {
        run("""
            insert into crm_contact(contact_id, project_id, partner_id, contact_name, job_title, phone, active, version, created_by, created_at) values
                ('{p}-k1', '{p}', '{p}-c1', 'Kim Minji', 'Buyer', '+82 10-1234-5678', true, 0, 'demo-owner', now()),
                ('{p}-k2', '{p}', '{p}-c2', 'Lee Doyun', null, '(051) 999-1234', false, 0, 'demo-owner', now()),
                ('{p}-k3', '{p}-other', '{p}-c1', 'Kim Elsewhere', null, '010-1234-5678', true, 0, 'demo-owner', now())
            """);
        run("update crm_activity set summary = 'Wants 50% off_now', contact_id = '{p}-k1' where activity_id = '{p}-a6'");

        // A caller, however the number is written: who it is and what is open with them.
        for (String number : new String[] {"01012345678", "010-1234-5678", "+82 10 1234 5678", "+82 (0)10-1234-5678", "345-678"}) {
            JsonNode found = data("/crm-search", "projectId", project, "q", number);
            assertThat(ids(found, "contacts", "contactId")).as(number).containsExactly(project + "-k1");
            JsonNode open = found.path("openDeals").path(project + "-c1");
            assertThat(open).as(number).hasSize(3).allMatch(one -> !CLOSED.contains(one.path("stage").asText()));
        }
        assertThat(ids(data("/crm-search", "projectId", project, "q", "1234"), "contacts", "contactId")).containsExactly(project + "-k1", project + "-k2");

        // Every word, in the row or its partner's name; % and _ stand for themselves.
        JsonNode bakery = data("/crm-search", "projectId", project, "q", "BAKERY 3% bread_10");
        assertThat(ids(bakery, "deals", "opportunityId")).contains(project + "-d103", project + "-d108").hasSize(2);
        assertThat(bakery.path("partners")).isEmpty();
        assertThat(ids(data("/crm-search", "projectId", project, "q", "minji bakery"), "contacts", "contactId")).containsExactly(project + "-k1");
        JsonNode noted = data("/crm-search", "projectId", project, "q", "50% kim off_");
        assertThat(ids(noted, "activities", "activityId")).containsExactly(project + "-a6");
        assertThat(noted.path("activities").get(0).path("opportunityId").asText()).isNotEmpty();

        // Ten of a kind at most, open deals first, and it says when there are more.
        JsonNode many = data("/crm-search", "projectId", project, "q", "bread");
        assertThat(many.path("deals")).hasSize(10).allMatch(one -> !CLOSED.contains(one.path("stage").asText()));
        assertThat(many.path("more")).extracting(JsonNode::asText).containsExactly("deals");
        JsonNode partner = data("/crm-search", "projectId", project, "q", "bakery 2%");
        assertThat(ids(partner, "partners", "partnerId")).containsExactly(project + "-c2");
        // A partner's name alone does not bring every call with them.
        assertThat(partner.path("activities")).isEmpty();

        assertThat(status(request("/crm-search", "projectId", project, "q", "k"), OWNER)).isEqualTo(400);
        assertThat(status(request("/crm-search", "projectId", project), OWNER)).isEqualTo(400);
        assertThat(status(request("/crm-search", "projectId", project, "q", "a\0b"), OWNER)).isEqualTo(400);
        assertThat(status(request("/crm-search", "projectId", project, "q", "bread"), "outsider")).isEqualTo(403);
    }

    @Test
    void theListIsFilteredSortedAndAddedUp() throws Exception {
        run("update opportunity set expected_close_on = date '2027-01-01' + right(opportunity_number, 4)::int % 60 where project_id = '{p}' and "
            + "right(opportunity_number, 4)::int % 4 <> 0");
        List<JsonNode> all = rows("/opportunities", "projectId", project);
        JsonNode whole = data("/opportunities/list", "projectId", project, "limit", "5000", "sort", "expectedCloseOn");
        assertThat(ids(whole, "items", "opportunityId")).containsExactlyInAnyOrderElementsOf(all.stream().map(one -> one.path("opportunityId").asText()).toList());
        assertThat(whole.path("count").asInt()).isEqualTo(ROWS);
        assertThat(whole.path("amount").decimalValue()).isEqualByComparingTo(sum(all, "expectedAmount"));
        List<String> days = ids(whole, "items", "expectedCloseOn");
        List<String> dated = days.stream().filter(one -> !one.equals("null")).toList();
        assertThat(dated).isSorted().hasSize(ROWS - ROWS / 4);
        // Those without a date come last, either way round.
        assertThat(days.subList(dated.size(), ROWS)).containsOnly("null");
        List<String> back = ids(data("/opportunities/list", "projectId", project, "limit", "5000", "sort", "-expectedCloseOn"), "items", "expectedCloseOn");
        assertThat(back.subList(0, dated.size())).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(back.get(ROWS - 1)).isEqualTo("null");

        // The pages are the whole list cut up.
        List<String> walked = new ArrayList<>();
        for (int page = 0; page < 5; page++) {
            walked.addAll(ids(data("/opportunities/list", "projectId", project, "sort", "expectedCloseOn", "page", "" + page), "items", "opportunityId"));
        }
        assertThat(walked).containsExactlyElementsOf(ids(whole, "items", "opportunityId"));

        JsonNode january = data("/opportunities/list", "projectId", project, "stage", "open", "closeFrom", "2027-01-10", "closeTo", "2027-01-12", "q", "bakery 1%");
        List<String> expected = all.stream().filter(one -> !CLOSED.contains(one.path("stage").asText()) && one.path("partnerName").asText().equals("Bakery 1%")
            && List.of("2027-01-10", "2027-01-11", "2027-01-12").contains(one.path("expectedCloseOn").asText())).map(one -> one.path("opportunityId").asText()).toList();
        assertThat(ids(january, "items", "opportunityId")).isNotEmpty().containsExactlyInAnyOrderElementsOf(expected);
        assertThat(data("/opportunities/list", "projectId", project, "undated", "true", "stage", "won").path("items")).isNotEmpty()
            .allMatch(one -> one.path("expectedCloseOn").isNull() && one.path("stage").asText().equals("won"));

        // One customer's only: every one of them, open and closed; another project's customer has none here.
        String customer = all.get(0).path("partnerId").asText();
        List<JsonNode> theirs = all.stream().filter(one -> one.path("partnerId").asText().equals(customer)).toList();
        JsonNode one = data("/opportunities/list", "projectId", project, "partnerId", customer, "limit", "5000");
        assertThat(ids(one, "items", "opportunityId")).hasSizeLessThan(ROWS)
            .containsExactlyInAnyOrderElementsOf(theirs.stream().map(deal -> deal.path("opportunityId").asText()).toList());
        assertThat(one.path("amount").decimalValue()).isEqualByComparingTo(sum(theirs, "expectedAmount"));
        assertThat(data("/opportunities/list", "projectId", project, "partnerId", "elsewhere-c1").path("items")).isEmpty();
        assertThat(status(request("/opportunities/list", "projectId", project, "partnerId", customer), "outsider")).isEqualTo(403);
        for (String path : List.of("/crm-activities", "/crm-contacts", "/crm-partners", "/crm-follow-ups")) {
            assertThat(status(request(path, "projectId", project, "partnerId", customer), "outsider")).as(path).isEqualTo(403);
        }
        assertThat(status(request("/crm-activities", "projectId", project, "partnerId", customer, "limit", "20"), "outsider")).isEqualTo(403);

        for (String[] bad : new String[][] {{"sort", "note"}, {"limit", "5001"}, {"page", "-1"}, {"stage", "maybe"}, {"closeFrom", "soon"}}) {
            assertThat(status(request("/opportunities/list", "projectId", project, bad[0], bad[1]), OWNER)).as(bad[0]).isEqualTo(400);
        }
        assertThat(status(request("/opportunities/list", "projectId", project), "outsider")).isEqualTo(403);
    }

    private static List<String> ids(JsonNode found, String kind, String id) {
        return StreamSupport.stream(found.path(kind).spliterator(), false).map(one -> one.path(id).asText()).toList();
    }

    @Test
    void badRequestsAndOutsidersAreRefused() throws Exception {
        for (String[] list : new String[][] {{"/opportunities/search", "projectId", project}, {"/opportunities/totals", "projectId", project}}) {
            assertThat(status(request(list[0], list[1], list[2]), "outsider")).as(list[0]).isEqualTo(403);
            assertThat(status(get(list[0]), OWNER)).as(list[0]).isEqualTo(400);
            if (list[0].endsWith("/search")) {
                assertThat(status(request(list[0], list[1], list[2], "limit", "0"), OWNER)).as(list[0]).isEqualTo(400);
                assertThat(status(request(list[0], list[1], list[2], "cursor", "nonsense"), OWNER)).as(list[0]).isEqualTo(400);
            }
            assertThat(status(request(list[0], list[1], list[2], "q", "a\0b"), OWNER)).as(list[0]).isEqualTo(400);
        }
        assertThat(status(request("/opportunities/search", "projectId", project, "stage", "maybe"), OWNER)).isEqualTo(400);
        assertThat(status(request("/opportunities", "projectId", project, "stage", "a\0b"), OWNER)).isEqualTo(400);
        assertThat(status(request("/crm-activities", "projectId", project, "opportunityId", "a\0b"), OWNER)).isEqualTo(400);
    }

    /** Every row of the whole list once, by the time and then the id; the whole list leaves rows of one instant in any order. */
    private void pages(String path, String id, Function<JsonNode, OffsetDateTime> time, String... params) throws Exception {
        List<JsonNode> whole = rows(path, params);
        assertThat(whole).as(path).hasSize(ROWS);
        List<String> asked = new ArrayList<>(List.of(params));
        asked.addAll(List.of("limit", "7"));
        assertThat(walk(path, asked.toArray(String[]::new))).as(path).containsExactlyElementsOf(whole.stream().sorted(Comparator
            .comparing(time).thenComparing(one -> one.path(id).asText()).reversed()).toList());
        assertThat(data(path + "/search", params).path("items")).hasSize(100);
    }

    private static void same(List<JsonNode> found, List<JsonNode> whole, Predicate<JsonNode> kept) {
        assertThat(found).isNotEmpty().containsExactlyInAnyOrderElementsOf(whole.stream().filter(kept).toList());
    }

    private static BigDecimal sum(List<JsonNode> deals, String field) {
        return deals.stream().map(one -> one.path(field)).filter(one -> !one.isNull()).map(JsonNode::decimalValue).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void run(String sql) {
        jdbc.execute(sql.replace("{p}", project).replace("{at}", "timestamptz '2026-01-01 00:00Z' + (g / 10) * interval '1 hour'"));
    }

    /** Every row of the search from the first page to the last. */
    private List<JsonNode> walk(String path, String... params) throws Exception {
        List<JsonNode> found = new ArrayList<>();
        String cursor = null;
        do {
            List<String> asked = new ArrayList<>(List.of(params));
            if (cursor != null) {
                asked.addAll(List.of("cursor", cursor));
            }
            JsonNode page = data(path + "/search", asked.toArray(String[]::new));
            page.path("items").forEach(found::add);
            cursor = page.path("nextCursor").isNull() ? null : page.path("nextCursor").asText();
            assertThat(found).hasSizeLessThanOrEqualTo(ROWS);
        } while (cursor != null);
        return found;
    }

    private List<JsonNode> rows(String path, String... params) throws Exception {
        return StreamSupport.stream(data(path, params).spliterator(), false).toList();
    }

    private JsonNode data(String path, String... params) throws Exception {
        var response = mvc.perform(request(path, params).header("Authorization", "Bearer " + OWNER)).andReturn().getResponse();
        assertThat(response.getStatus()).as(path + " " + response.getContentAsString()).isEqualTo(200);
        return mapper.readTree(response.getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    private int status(MockHttpServletRequestBuilder request, String user) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + user)).andReturn().getResponse().getStatus();
    }

    private static MockHttpServletRequestBuilder request(String path, String... params) {
        MockHttpServletRequestBuilder request = get(path);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return request;
    }
}
