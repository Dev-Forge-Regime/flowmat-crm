package org.myweb.flowmat.crm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.myweb.flowmat.crm.support.FakeFlowMat;
import org.myweb.flowmat.crm.support.IntegrationTestSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CRM-lite (FlowMat ADR-060), carried over from FlowMat's CrmIntegrationTest: contacts at a partner, activities with next steps,
 * an opportunity through its stages, and the quote it led to, linked once and read back with its status. FlowMat's projects,
 * partners and quotes come from {@link FakeFlowMat}, as its API would answer them.
 */
@AutoConfigureMockMvc
class CrmIntegrationTest extends IntegrationTestSupport {
    private static final String OWNER = "owner-user";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private FakeFlowMat flowMat;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void anOpportunityGoesFromLeadToAQuoteAndIsWon() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "prj-" + tag;
        flowMat.project(project, OWNER);
        String bakery = "bakery-" + tag;
        String cafe = "cafe-" + tag;
        String mill = "mill-" + tag;
        flowMat.partner(project, bakery, "Bakery " + tag, true);
        flowMat.partner(project, cafe, "Cafe " + tag, true);
        flowMat.partner(project, mill, "Mill " + tag, false);
        String viewer = "viewer-" + tag;
        flowMat.member(project, viewer, "viewer");

        // Contacts: a bad e-mail is refused; a change from an old version is refused; switched off, not removed.
        call(OWNER, post("/crm-contacts"), contact(project, bakery, "Kim", "kim-at-bakery", null), 400);
        call(OWNER, post("/crm-contacts"), contact(project, "no-such-partner", "Kim", null, null), 400);
        JsonNode kim = call(OWNER, post("/crm-contacts"), contact(project, bakery, "Kim", "kim@bakery.test", null), 200);
        assertEquals("Bakery " + tag, kim.path("partnerName").asText());
        String kimPath = "/crm-contacts/" + kim.path("contactId").asText();
        call(OWNER, put(kimPath), contact(project, bakery, "Kim Minji", "kim@bakery.test", 3L), 409);
        JsonNode renamed = call(OWNER, put(kimPath), contact(project, bakery, "Kim Minji", "kim@bakery.test", 0L), 200);
        assertEquals("Kim Minji", renamed.path("contactName").asText());
        call(viewer, post("/crm-contacts"), contact(project, bakery, "Lee", null, null), 403);
        Map<String, Object> off = contact(project, bakery, "Kim Minji", "kim@bakery.test", 1L);
        off.put("active", false);
        assertFalse(call(OWNER, put(kimPath), off, 200).path("active").asBoolean());
        assertEquals(1, call(viewer, get("/crm-contacts").param("projectId", project).param("partnerId", bakery), null, 200).size());

        // Opportunities: for customers only, numbered, lost needs a reason.
        call(OWNER, post("/opportunities"), opportunity(project, mill, "Flour supply", null, "1000", null), 400);
        call(OWNER, post("/opportunities"), opportunity(project, bakery, "Bread", null, "10.5", null), 400);
        JsonNode opp = call(OWNER, post("/opportunities"), opportunity(project, bakery, "Weekly bread", null, "500000", null), 200);
        assertEquals("OPP-0001", opp.path("opportunityNumber").asText());
        assertEquals("lead", opp.path("stage").asText());
        assertEquals(OWNER, opp.path("ownerId").asText());
        String oppId = opp.path("opportunityId").asText();
        String oppPath = "/opportunities/" + oppId;
        call(OWNER, put(oppPath), opportunity(project, bakery, "Weekly bread", "lost", "500000", 0L), 400);
        call(OWNER, put(oppPath), opportunity(project, bakery, "Weekly bread", "qualified", "480000", 5L), 409);
        JsonNode qualified = call(OWNER, put(oppPath), opportunity(project, bakery, "Weekly bread", "qualified", "480000", 0L), 200);
        assertEquals(1, qualified.path("version").asLong());

        // Activities: a contact at another partner is refused; a next step shows in the follow-ups until done.
        Map<String, Object> elsewhere = activity(project, cafe, kim.path("contactId").asText(), null, "Called");
        call(OWNER, post("/crm-activities"), elsewhere, 400);
        Map<String, Object> noKind = activity(project, bakery, null, null, "Called");
        noKind.put("kind", "fax");
        call(OWNER, post("/crm-activities"), noKind, 400);
        Map<String, Object> call = activity(project, bakery, kim.path("contactId").asText(), oppId, "Asked for a price for 200 loaves a week");
        call.put("nextStep", "Send the quote");
        call.put("nextStepOn", LocalDate.now().plusDays(2).toString());
        JsonNode logged = call(OWNER, post("/crm-activities"), call, 200);
        assertEquals("Kim Minji", logged.path("contactName").asText());
        assertEquals("OPP-0001", logged.path("opportunityNumber").asText());
        assertEquals(1, call(viewer, get("/crm-follow-ups").param("projectId", project), null, 200).size());
        call(OWNER, post("/crm-activities"), activity(project, bakery, null, null, "Visited the shop"), 200);
        assertEquals(2, call(viewer, get("/crm-activities").param("projectId", project).param("partnerId", bakery), null, 200).size());
        assertEquals(1, call(viewer, get("/crm-activities").param("projectId", project).param("opportunityId", oppId), null, 200).size());

        // A deal says when it was last in touch, by the day it happened and not by when it was written down.
        Map<String, Object> earlier = activity(project, bakery, null, oppId, "Met at the fair");
        earlier.put("happenedOn", LocalDate.now().minusDays(20).toString());
        call(OWNER, post("/crm-activities"), earlier, 200);
        assertEquals(LocalDate.now().toString(), call(viewer, get(oppPath), null, 200).path("lastActivityOn").asText());

        // The quote it led to: another customer's is refused; the bakery's is linked once and moves it to proposal.
        String cafeQuote = "so-cafe-" + tag;
        String bakeryQuote = "so-bakery-" + tag;
        flowMat.order(project, cafeQuote, "SO-0001", "quote", cafe);
        flowMat.order(project, bakeryQuote, "SO-0002", "quote", bakery);
        call(OWNER, post(oppPath + "/quote"), Map.of("salesOrderId", cafeQuote), 400);
        call(OWNER, post(oppPath + "/quote"), Map.of("salesOrderId", "no-such-quote"), 400);
        JsonNode linked = call(OWNER, post(oppPath + "/quote"), Map.of("salesOrderId", bakeryQuote), 200);
        assertEquals("proposal", linked.path("stage").asText());
        assertEquals("quote", linked.path("orderStatus").asText());
        assertEquals("SO-0002", linked.path("orderNumber").asText());
        assertEquals(bakeryQuote, call(OWNER, post(oppPath + "/quote"), Map.of("salesOrderId", bakeryQuote), 200).path("salesOrderId").asText());
        JsonNode second = call(OWNER, post("/opportunities"), opportunity(project, bakery, "Cakes", null, null, null), 200);
        assertEquals("OPP-0002", second.path("opportunityNumber").asText());
        assertTrue(second.path("lastActivityOn").isNull());
        call(OWNER, post("/opportunities/" + second.path("opportunityId").asText() + "/quote"), Map.of("salesOrderId", bakeryQuote), 409);
        call(OWNER, put(oppPath), opportunity(project, cafe, "Weekly bread", "proposal", "480000", linked.path("version").asLong()), 409);

        // The quote is confirmed in FlowMat: the opportunity reads it so, and is closed as won.
        flowMat.order(project, bakeryQuote, "SO-0002", "confirmed", bakery);
        JsonNode now = call(viewer, get(oppPath), null, 200);
        assertEquals("confirmed", now.path("orderStatus").asText());
        JsonNode won = call(OWNER, put(oppPath), opportunity(project, bakery, "Weekly bread", "won", "480000", now.path("version").asLong()), 200);
        assertEquals("won", won.path("stage").asText());
        assertTrue(won.path("lostReason").isNull());
        call(OWNER, post("/crm-activities/" + logged.path("activityId").asText() + "/done"), null, 200);
        assertEquals(0, call(viewer, get("/crm-follow-ups").param("projectId", project), null, 200).size());
        assertFalse(call(viewer, get("/opportunities").param("projectId", project).param("stage", "won"), null, 200).isEmpty());
        assertEquals(2, call(viewer, get("/opportunities").param("projectId", project), null, 200).size());

        // Refusals as FlowMat answers them: a stranger, no sign-in, an unknown project, unknown rows.
        call("unrelated-user", get("/opportunities").param("projectId", project), null, 403);
        call(null, get("/opportunities").param("projectId", project), null, 401);
        call(OWNER, get("/opportunities").param("projectId", "no-such-project"), null, 404);
        call(OWNER, get("/opportunities"), null, 400);
        call(OWNER, get("/opportunities/no-such-opportunity"), null, 404);
        call(OWNER, post("/crm-activities/no-such-activity/done"), null, 404);
        mvc.perform(post("/opportunities").header("Authorization", "Bearer " + OWNER).contentType(MediaType.APPLICATION_JSON)
            .content("{\"expectedCloseOn\":\"not a date\"}")).andExpect(result -> assertEquals(400, result.getResponse().getStatus()));

        // With an ERP its partners are listed here, and are changed there.
        assertEquals("erp", call(OWNER, get("/crm-settings"), null, 200).path("master").asText());
        assertEquals(3, call(viewer, get("/crm-partners").param("projectId", project), null, 200).size());
        call("unrelated-user", get("/crm-partners").param("projectId", project), null, 403);
        call(OWNER, get("/crm-customers").param("projectId", project), null, 409);
        call(OWNER, post("/crm-customers"), Map.of("projectId", project, "customerName", "New"), 409);
        call(OWNER, post("/crm-customers/merge"), Map.of("keptId", bakery, "keptVersion", 0, "mergedId", cafe, "mergedVersion", 0), 409);
        call(OWNER, get("/crm-customers/" + bakery + "/merges"), null, 409);
        call(OWNER, get("/crm-customers/" + bakery + "/holdings"), null, 409);

        // Only FlowMat's ids are kept: no foreign key leaves the CRM's own tables.
        assertEquals(8, jdbc.queryForObject("select count(*) from pg_constraint where contype = 'f'", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from pg_constraint where contype = 'f' "
            + "and confrelid::regclass::text not in ('crm_contact', 'opportunity', 'crm_customer')", Integer.class));
    }

    /**
     * The items a deal is for and how likely it is (FlowMat ADR-060 decision 8): the lines' total is its expected amount, the weighted amount
     * is that × the probability, an item of another project is refused, a request without lines keeps them, and an empty list takes
     * them off so the amount is typed again.
     */
    @Test
    void anOpportunityKeepsItemLinesAndAProbability() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String project = "lines-" + tag;
        String other = "other-" + tag;
        flowMat.project(project, OWNER);
        flowMat.project(other, OWNER);
        String bakery = "bakery-l-" + tag;
        flowMat.partner(project, bakery, "Bakery " + tag, true);
        String bread = "bread-" + tag;
        String cake = "cake-" + tag;
        String elsewhere = "elsewhere-" + tag;
        flowMat.item(project, bread, "CRM-L-BREAD-" + tag);
        flowMat.item(project, cake, "CRM-L-CAKE-" + tag);
        flowMat.item(other, elsewhere, "CRM-L-OTHER-" + tag);

        Map<String, Object> foreign = opportunity(project, bakery, "Weekly bread", null, null, null);
        foreign.put("lines", List.of(line(bread, "200", "2400"), line(elsewhere, "1", "100")));
        call(OWNER, post("/opportunities"), foreign, 400);
        Map<String, Object> wrongTotal = opportunity(project, bakery, "Weekly bread", null, "1000", null);
        wrongTotal.put("lines", List.of(line(bread, "200", "2400")));
        call(OWNER, post("/opportunities"), wrongTotal, 400);
        Map<String, Object> unlikely = opportunity(project, bakery, "Weekly bread", null, null, null);
        unlikely.put("probability", 101);
        call(OWNER, post("/opportunities"), unlikely, 400);
        assertEquals(0, jdbc.queryForObject("select count(*) from opportunity where project_id = ?", Integer.class, project));

        Map<String, Object> body = opportunity(project, bakery, "Weekly bread", null, null, null);
        body.put("probability", 40);
        body.put("lines", List.of(line(bread, "200", "2400"), line(cake, "2.5", "10000.25")));
        JsonNode opp = call(OWNER, post("/opportunities"), body, 200);
        assertEquals(0, new BigDecimal("505001").compareTo(opp.path("expectedAmount").decimalValue()));
        assertEquals(40, opp.path("probability").asInt());
        assertEquals(0, new BigDecimal("202000").compareTo(opp.path("weightedAmount").decimalValue()));
        assertEquals(2, opp.path("lines").size());
        assertEquals("CRM-L-CAKE-" + tag, opp.path("lines").get(1).path("itemCode").asText());
        assertEquals(0, new BigDecimal("25000.625").compareTo(opp.path("lines").get(1).path("lineValue").decimalValue()));
        String oppPath = "/opportunities/" + opp.path("opportunityId").asText();

        // A stage change that leaves the lines out keeps them, and its amount is still their total.
        Map<String, Object> qualified = opportunity(project, bakery, "Weekly bread", "qualified", "505001", 0L);
        qualified.put("probability", 60);
        JsonNode kept = call(OWNER, put(oppPath), qualified, 200);
        assertEquals(2, kept.path("lines").size());
        assertEquals(0, new BigDecimal("303000").compareTo(kept.path("weightedAmount").decimalValue()));
        Map<String, Object> moved = opportunity(project, bakery, "Weekly bread", "qualified", null, 1L);
        moved.put("lines", List.of(line(elsewhere, "1", "100")));
        call(OWNER, put(oppPath), moved, 400);
        assertEquals(2, call(OWNER, get(oppPath), null, 200).path("lines").size());

        // The list carries the lines and the weighted amount; no probability means no weighted amount.
        JsonNode listed = call(OWNER, get("/opportunities").param("projectId", project), null, 200);
        assertEquals(1, listed.size());
        assertEquals(bread, listed.get(0).path("lines").get(0).path("itemId").asText());

        // An item deleted in FlowMat leaves its line with the code and name it had (docs/adr/ADR-001 decision 3), and goes on no new one.
        flowMat.deleteItem(cake);
        JsonNode gone = call(OWNER, get(oppPath), null, 200).path("lines").get(1);
        assertEquals(cake, gone.path("itemId").asText());
        assertEquals("CRM-L-CAKE-" + tag, gone.path("itemCode").asText());
        assertEquals(("crm-l-cake-" + tag).toLowerCase(), gone.path("itemName").asText());
        assertTrue(gone.path("unitCode").isNull());
        Map<String, Object> again = opportunity(project, bakery, "Weekly bread", "qualified", null, 1L);
        again.put("lines", List.of(line(cake, "1", "1")));
        call(OWNER, put(oppPath), again, 400);

        for (List<?> wrong : List.of(List.of(line(bread, "0", "1")), List.of(line(bread, "1", "-1")), List.of(line(bread, "1.00001", "1")),
            List.of(line(bread, "12345678901", "1")), java.util.Collections.nCopies(201, line(bread, "1", "1")),
            List.of(Map.of("itemId", bread, "quantity", 1)), java.util.Collections.singletonList(null))) {
            Map<String, Object> refused = opportunity(project, bakery, "Weekly bread", "qualified", null, 1L);
            refused.put("lines", wrong);
            call(OWNER, put(oppPath), refused, 400);
        }
        Map<String, Object> cleared = opportunity(project, bakery, "Weekly bread", "qualified", "480000", 1L);
        cleared.put("lines", List.of());
        JsonNode none = call(OWNER, put(oppPath), cleared, 200);
        assertEquals(0, none.path("lines").size());
        assertEquals(0, new BigDecimal("480000").compareTo(none.path("expectedAmount").decimalValue()));
        assertTrue(none.path("weightedAmount").isNull());
    }

    private static Map<String, Object> line(String item, String quantity, String unitPrice) {
        return Map.of("itemId", item, "quantity", new BigDecimal(quantity), "unitPrice", new BigDecimal(unitPrice));
    }

    /** Each save keeps what it changed of the stage, amount, close date and owner; a refused or empty one keeps nothing. */
    @Test
    void aDealKeepsWhatChangedOnIt() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "history-" + tag;
        String partner = "bakery-h-" + tag;
        flowMat.project(project, OWNER);
        flowMat.partner(project, partner, "Bakery", true);
        flowMat.order(project, "so-h-" + tag, "SO-0001", "quote", partner);
        String path = "/opportunities/" + call(OWNER, post("/opportunities"), opportunity(project, partner, "Bread", null, "1000", null), 200)
            .path("opportunityId").asText();
        assertEquals(0, call(OWNER, get(path + "/changes"), null, 200).size());

        Map<String, Object> body = opportunity(project, partner, "Bread", "qualified", "1500", 0L);
        body.put("expectedCloseOn", "2027-03-01");
        call(OWNER, put(path), body, 200);
        JsonNode first = call(OWNER, get(path + "/changes"), null, 200);
        assertEquals(List.of("amount 1000 1500", "closeOn null 2027-03-01", "stage lead qualified"), java.util.stream.StreamSupport
            .stream(first.spliterator(), false).map(one -> one.path("field").asText() + " " + one.path("from").asText() + " " + one.path("to").asText()).toList());
        assertEquals(OWNER, first.get(0).path("changedBy").asText());

        call(OWNER, put(path), body, 409);
        body.put("expectedVersion", 1L);
        body.put("title", "Rye bread");
        call(OWNER, put(path), body, 200);
        assertEquals(3, call(OWNER, get(path + "/changes"), null, 200).size());
        // Linking a quote moves the stage, and that is kept too.
        call(OWNER, post(path + "/quote"), Map.of("salesOrderId", "so-h-" + tag), 200);
        assertEquals("proposal", call(OWNER, get(path + "/changes"), null, 200).get(0).path("to").asText());
        call("unrelated-user", get(path + "/changes"), null, 403);

        // Since when it is at its stage, by what was kept: the last time it came there, which a change of anything else does not move.
        java.time.OffsetDateTime came = since(path);
        assertEquals(came.toInstant(), java.time.Instant.parse(call(OWNER, get(path + "/changes"), null, 200).get(0).path("changedAt").asText()));
        Map<String, Object> next = opportunity(project, partner, "Rye", "proposal", "1700", 3L);
        call(OWNER, put(path), next, 200);
        assertEquals(came, since(path));
        for (String stage : List.of("qualified", "proposal")) {
            next.put("stage", stage);
            next.put("expectedVersion", call(OWNER, get(path), null, 200).path("version").asLong());
            call(OWNER, put(path), next, 200);
        }
        assertTrue(since(path).isAfter(came));
        // Made at its stage, nothing was kept of it, and nothing is guessed.
        JsonNode made = call(OWNER, post("/opportunities"), opportunity(project, partner, "Cakes", "proposal", null, null), 200);
        assertTrue(made.has("stageSince") && made.path("stageSince").isNull());
        JsonNode listed = call(OWNER, get("/opportunities").param("projectId", project).param("open", "true"), null, 200);
        assertEquals(2, listed.size());
        listed.forEach(one -> assertEquals(one.path("title").asText().equals("Cakes"), one.path("stageSince").isNull()));
        call(OWNER, get("/opportunities/none/changes"), null, 404);
    }

    private java.time.OffsetDateTime since(String path) throws Exception {
        return java.time.OffsetDateTime.parse(call(OWNER, get(path), null, 200).path("stageSince").asText());
    }

    /** A file of contacts is saved whole or not at all; rows that are here already are skipped, so sending it again adds nothing. */
    @Test
    void contactsAreImportedAllOrNone() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "import-" + tag;
        flowMat.project(project, OWNER);
        flowMat.member(project, "viewer-" + tag, "viewer");
        flowMat.partner(project, "bakery-i-" + tag, "Bakery", true);
        call(OWNER, post("/crm-contacts"), contact(project, "bakery-i-" + tag, "Kim", "kim@bakery.test", null), 200);
        Map<String, String> kim = Map.of("partnerName", "BAKERY", "contactName", "kim", "phone", "01012345678");
        Map<String, String> otherKim = Map.of("partnerName", "Bakery", "contactName", "Kim", "phone", "010-9999-0000");
        Map<String, String> lee = Map.of("partnerName", "Bakery", "contactName", "Lee", "email", "lee@bakery.test", "jobTitle", "Buyer");
        List<Object> rows = new java.util.ArrayList<>(List.of(kim, otherKim, lee, lee, Map.of("partnerName", "Mill", "contactName", "Park"),
            Map.of("partnerName", "Bakery"), Map.of("partnerName", "Bakery", "contactName", "Choi", "email", "nope")));
        rows.add(null);
        JsonNode refused = call(OWNER, post("/crm-contacts/import"), Map.of("projectId", project, "rows", rows), 200);
        assertFalse(refused.path("saved").asBoolean());
        assertEquals("same new new same problem problem problem problem", java.util.stream.StreamSupport.stream(refused.path("rows").spliterator(), false)
            .map(one -> one.path("status").asText()).collect(java.util.stream.Collectors.joining(" ")));
        assertEquals("No partner in use is called Mill.", refused.path("rows").get(4).path("message").asText());
        assertEquals(1, call(OWNER, get("/crm-contacts").param("projectId", project), null, 200).size());

        List<Object> good = rows.subList(0, 4);
        assertFalse(call(OWNER, post("/crm-contacts/import"), Map.of("projectId", project, "rows", good, "dryRun", true), 200).path("saved").asBoolean());
        JsonNode saved = call(OWNER, post("/crm-contacts/import"), Map.of("projectId", project, "rows", good), 200);
        assertTrue(saved.path("saved").asBoolean());
        assertEquals(2, saved.path("created").asInt());
        assertEquals(0, call(OWNER, post("/crm-contacts/import"), Map.of("projectId", project, "rows", good), 200).path("created").asInt());
        assertEquals(3, call(OWNER, get("/crm-contacts").param("projectId", project), null, 200).size());
        call("viewer-" + tag, post("/crm-contacts/import"), Map.of("projectId", project, "rows", good), 403);
        call(OWNER, post("/crm-contacts/import"), Map.of("projectId", project, "rows", List.of()), 400);
        call(OWNER, post("/crm-contacts/import"), Map.of("projectId", project, "rows", java.util.Collections.nCopies(1001, lee)), 400);
        call(OWNER, post("/crm-customers/import"), Map.of("projectId", project, "rows", List.of(Map.of("customerName", "New"))), 409);
    }

    /** The same request sent again answers what it made the first time; its id with other content, or for another kind, is refused. */
    @Test
    void aRequestSentAgainMakesNothingTwice() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "again-" + tag;
        String partner = "bakery-r-" + tag;
        flowMat.project(project, OWNER);
        flowMat.partner(project, partner, "Bakery", true);
        flowMat.project(project + "-2", OWNER);
        flowMat.partner(project + "-2", partner + "-2", "Bakery", true);
        Map<String, Map<String, Object>> creates = Map.of("/opportunities", opportunity(project, partner, "Bread", null, "1000", null),
            "/crm-contacts", contact(project, partner, "Kim", null, null), "/crm-activities", activity(project, partner, null, null, "Called"));
        for (Map.Entry<String, Map<String, Object>> one : creates.entrySet()) {
            Map<String, Object> body = one.getValue();
            String request = one.getKey() + tag;
            body.put("requestId", request);
            JsonNode first = call(OWNER, post(one.getKey()), body, 200);
            assertEquals(first, call(OWNER, post(one.getKey()), body, 200));
            body.put(one.getKey().equals("/opportunities") ? "title" : one.getKey().equals("/crm-contacts") ? "contactName" : "summary", "Other");
            call(OWNER, post(one.getKey()), body, 409);
            body.put("requestId", request + "-2");
            call(OWNER, post(one.getKey()), body, 200);
            assertEquals(2, call(OWNER, get(one.getKey()).param("projectId", project), null, 200).size(), one.getKey());
        }
        // For another kind the id is refused; in another project it is another request; without one each makes its own.
        Map<String, Object> deal = opportunity(project, partner, "Cake", null, null, null);
        deal.put("requestId", "/crm-contacts" + tag);
        call(OWNER, post("/opportunities"), deal, 409);
        Map<String, Object> elsewhere = contact(project + "-2", partner + "-2", "Kim", null, null);
        elsewhere.put("requestId", "/crm-contacts" + tag);
        call(OWNER, post("/crm-contacts"), elsewhere, 200);
        deal.put("requestId", "x".repeat(101));
        call(OWNER, post("/opportunities"), deal, 400);
        // One that was refused made nothing, so it may be put right and sent with the same id.
        deal.put("requestId", "right-" + tag);
        deal.put("expectedAmount", -1);
        call(OWNER, post("/opportunities"), deal, 400);
        deal.put("expectedAmount", 1);
        call(OWNER, post("/opportunities"), deal, 200);

        // At the same moment: one is made, and both are answered with it.
        deal.put("requestId", "race-" + tag);
        List<java.util.concurrent.Callable<String>> both = java.util.Collections.nCopies(6,
            () -> call(OWNER, post("/opportunities"), deal, 200).path("opportunityNumber").asText());
        java.util.Set<String> numbers = new java.util.HashSet<>();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(6)) {
            for (var one : pool.invokeAll(both)) {
                numbers.add(one.get());
            }
        }
        assertEquals(java.util.Set.of("OPP-0004"), numbers);
    }

    /** A lost deal keeps the kind of reason until it is opened again, and the kinds are counted. */
    @Test
    void lostDealsAreCountedByTheirReason() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "lost-" + tag;
        String partner = "bakery-x-" + tag;
        flowMat.project(project, OWNER);
        flowMat.partner(project, partner, "Bakery", true);
        Map<String, Object> body = opportunity(project, partner, "Bread", "lost", "1000", null);
        body.put("lostReason", "Too dear");
        body.put("lostCategory", "weather");
        call(OWNER, post("/opportunities"), body, 400);
        body.put("lostCategory", "price");
        JsonNode lost = call(OWNER, post("/opportunities"), body, 200);
        assertEquals("price", lost.path("lostCategory").asText());
        call(OWNER, post("/opportunities"), body, 200);
        // Saved again by a client that does not know the kinds, it keeps its own; one lost by such a client has none.
        String path = "/opportunities/" + lost.path("opportunityId").asText();
        body.remove("lostCategory");
        body.put("expectedVersion", 0L);
        assertEquals("price", call(OWNER, put(path), body, 200).path("lostCategory").asText());
        body.put("expectedAmount", 70);
        call(OWNER, post("/opportunities"), body, 200);
        JsonNode counted = call(OWNER, get("/opportunities/lost-reasons").param("projectId", project), null, 200);
        assertEquals(2, counted.size());
        assertEquals("price 2 2000", counted.get(0).path("category").asText() + " " + counted.get(0).path("count").asText() + " " + counted.get(0).path("amount").asText());
        assertTrue(counted.get(1).path("category").isNull());
        // A deal lost long ago is left out, and one opened again is not lost.
        jdbc.update("update opportunity set created_at = now() - interval '2 years', updated_at = null where project_id = ? and lost_category is null", project);
        call(OWNER, put(path), opportunity(project, partner, "Bread", "proposal", "1000", 1L), 200);
        counted = call(OWNER, get("/opportunities/lost-reasons").param("projectId", project), null, 200);
        assertEquals(1, counted.size());
        assertEquals(1, counted.get(0).path("count").asInt());
        assertTrue(call(OWNER, get(path), null, 200).path("lostCategory").isNull());
        call("unrelated-user", get("/opportunities/lost-reasons").param("projectId", project), null, 403);
    }

    /** Open deals count in the month they are to close, late and undated ones apart; won ones in the month they were won. */
    @Test
    void dealsAddUpByMonth() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "months-" + tag;
        String partner = "bakery-m-" + tag;
        flowMat.project(project, OWNER);
        flowMat.partner(project, partner, "Bakery", true);
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        String thisMonth = java.time.YearMonth.from(today).toString();
        String lastMonth = java.time.YearMonth.from(today).minusMonths(1).toString();
        forecastDeal(project, partner, "1001", 50, today, null);
        forecastDeal(project, partner, "300", null, today, null);
        forecastDeal(project, partner, "70", 100, today.minusDays(1), null);
        forecastDeal(project, partner, null, 10, null, null);
        forecastDeal(project, partner, "9", 100, LocalDate.of(2099, 12, 31), null);
        forecastDeal(project, partner, "5000", 100, today, "lost");
        // Won just now, though it was to close long ago; made as won with no change kept, by its expected close; too long ago.
        String won = forecastDeal(project, partner, "2000", null, LocalDate.of(2020, 1, 1), null);
        Map<String, Object> close = opportunity(project, partner, "Deal", "won", "2000", 0L);
        call(OWNER, put("/opportunities/" + won), close, 200);
        forecastDeal(project, partner, "400", null, LocalDate.parse(lastMonth + "-15"), "won");
        forecastDeal(project, partner, "800", null, LocalDate.of(2020, 1, 1), "won");

        JsonNode forecast = call(OWNER, get("/opportunities/forecast").param("projectId", project), null, 200);
        assertEquals(today.toString(), forecast.path("today").asText());
        assertEquals(6, forecast.path("months").size());
        JsonNode now = forecast.path("months").get(2);
        assertEquals(thisMonth + " 2 1301 500 1 1 2000", month(now));
        assertEquals(lastMonth + " 0 0 0 0 1 400", month(forecast.path("months").get(1)));
        assertEquals("2099-12 1 9 9 0 0 0", month(forecast.path("months").get(5)));
        assertEquals("1 70 70 0", open(forecast.path("late")));
        assertEquals("1 0 0 1", open(forecast.path("undated")));

        JsonNode none = call(OWNER, get("/opportunities/forecast").param("projectId", project).param("ownerId", "lee").param("zone", "America/New_York"), null, 200);
        assertEquals(5, none.path("months").size());
        assertEquals("0 0 0 0", open(none.path("late")));
        for (String zone : List.of("Mars/Base", "+09:00", "UTC+9")) {
            call(OWNER, get("/opportunities/forecast").param("projectId", project).param("zone", zone), null, 400);
        }
        call(OWNER, get("/opportunities/forecast"), null, 400);
        call("unrelated-user", get("/opportunities/forecast").param("projectId", project), null, 403);
    }

    private String forecastDeal(String project, String partner, String amount, Integer probability, LocalDate closeOn, String stage) throws Exception {
        Map<String, Object> body = opportunity(project, partner, "Deal", stage, amount, null);
        body.put("probability", probability);
        body.put("expectedCloseOn", closeOn == null ? null : closeOn.toString());
        body.put("lostReason", "Price");
        return call(OWNER, post("/opportunities"), body, 200).path("opportunityId").asText();
    }

    private static String month(JsonNode one) {
        return one.path("month").asText() + " " + open(one.path("open")) + " " + one.path("wonCount").asText() + " " + one.path("wonAmount").asText();
    }

    private static String open(JsonNode one) {
        return one.path("count").asText() + " " + one.path("amount").asText() + " " + one.path("weighted").asText() + " " + one.path("unjudged").asText();
    }

    /** A deal is given to another member, its next steps go with it, and each can ask for only theirs. */
    @Test
    void aDealIsGivenToAnotherMember() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "owners-" + tag;
        String lee = "lee-" + tag;
        flowMat.project(project, OWNER);
        flowMat.member(project, lee, "editor");
        flowMat.partner(project, "bakery-o-" + tag, "Bakery", true);
        Map<String, Object> body = opportunity(project, "bakery-o-" + tag, "Bread", null, "1000", null);
        body.put("ownerId", "stranger");
        call(OWNER, post("/opportunities"), body, 400);
        body.put("ownerId", lee);
        assertEquals(lee, call(OWNER, post("/opportunities"), body, 200).path("ownerId").asText());
        JsonNode mine = call(OWNER, post("/opportunities"), opportunity(project, "bakery-o-" + tag, "Cake", null, "500", null), 200);
        assertEquals(OWNER, mine.path("ownerId").asText());
        String path = "/opportunities/" + mine.path("opportunityId").asText();
        Map<String, Object> step = activity(project, "bakery-o-" + tag, null, mine.path("opportunityId").asText(), "Called");
        step.put("nextStep", "Call again");
        call(OWNER, post("/crm-activities"), step, 200);
        step.put("opportunityId", null);
        call(lee, post("/crm-activities"), step, 200);

        // A change that names no owner, as FlowMat's screens send it, keeps the one it has.
        assertEquals(OWNER, call(lee, put(path), opportunity(project, "bakery-o-" + tag, "Cake", "qualified", "500", 0L), 200).path("ownerId").asText());
        Map<String, Object> given = opportunity(project, "bakery-o-" + tag, "Cake", "qualified", "500", 1L);
        given.put("ownerId", lee);
        assertEquals(lee, call(OWNER, put(path), given, 200).path("ownerId").asText());
        for (JsonNode one : call(OWNER, get("/crm-follow-ups").param("projectId", project), null, 200)) {
            assertEquals(lee, one.path("ownerId").asText());
        }
        assertEquals(2, call(OWNER, get("/opportunities/search").param("projectId", project).param("ownerId", lee), null, 200).path("items").size());
        assertEquals(0, call(OWNER, get("/opportunities/search").param("projectId", project).param("ownerId", OWNER), null, 200).path("items").size());
        assertEquals(1, call(OWNER, get("/opportunities/totals").param("projectId", project).param("ownerId", lee), null, 200).get(1).path("count").asInt());
        assertEquals(2, call(lee, get("/crm-members").param("projectId", project), null, 200).size());
        call("unrelated-user", get("/crm-members").param("projectId", project), null, 403);
    }

    /** Many deals change at once or none does, and each keeps the change in its own history. */
    @Test
    void manyDealsChangeAtOnceOrNotAtAll() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "bulk-" + tag;
        String elsewhere = "bulk-other-" + tag;
        String lee = "lee-" + tag;
        flowMat.project(project, OWNER);
        flowMat.project(elsewhere, OWNER);
        flowMat.member(project, lee, "viewer");
        flowMat.partner(project, "b-" + tag, "Bakery", true);
        flowMat.partner(elsewhere, "e-" + tag, "Bakery", true);
        List<String> made = new java.util.ArrayList<>();
        for (String title : List.of("Bread", "Cake", "Pie")) {
            made.add(call(OWNER, post("/opportunities"), opportunity(project, "b-" + tag, title, null, "1000", null), 200).path("opportunityId").asText());
        }
        String other = call(OWNER, post("/opportunities"), opportunity(elsewhere, "e-" + tag, "Bun", null, "1", null), 200).path("opportunityId").asText();
        Map<String, Object> body = new HashMap<>(Map.of("projectId", project, "change", "closeOn", "expectedCloseOn", "2027-03-31"));

        // One of another project, one read before it changed, one sent twice, or none: nothing changes.
        body.put("deals", List.of(deal(made.get(0), 0), deal(other, 0)));
        call(OWNER, post("/opportunities/bulk"), body, 400);
        body.put("deals", List.of(deal(made.get(0), 0), deal(made.get(1), 7)));
        call(OWNER, post("/opportunities/bulk"), body, 409);
        body.put("deals", List.of(deal(made.get(0), 0), deal(made.get(0), 0)));
        call(OWNER, post("/opportunities/bulk"), body, 400);
        body.put("deals", List.of());
        call(OWNER, post("/opportunities/bulk"), body, 400);
        body.put("deals", made.stream().map(one -> deal(one, 0)).toList());
        call(lee, post("/opportunities/bulk"), body, 403);
        body.put("change", "stage");
        call(OWNER, post("/opportunities/bulk"), body, 400);
        for (String one : made) {
            JsonNode still = call(OWNER, get("/opportunities/" + one), null, 200);
            assertEquals(0, still.path("version").asInt());
            assertTrue(still.path("expectedCloseOn").isNull());
        }

        body.put("change", "closeOn");
        assertEquals(3, call(OWNER, post("/opportunities/bulk"), body, 200).asInt());
        call(OWNER, post("/opportunities/bulk"), body, 409);
        // Those that are so already are left alone, and only the field asked for changes.
        body.put("deals", made.stream().map(one -> deal(one, 1)).toList());
        assertEquals(0, call(OWNER, post("/opportunities/bulk"), body, 200).asInt());
        body.put("change", "owner");
        call(OWNER, post("/opportunities/bulk"), body, 400);
        body.put("ownerId", "stranger");
        call(OWNER, post("/opportunities/bulk"), body, 400);
        body.put("ownerId", lee);
        body.remove("expectedCloseOn");
        assertEquals(3, call(OWNER, post("/opportunities/bulk"), body, 200).asInt());
        for (String one : made) {
            JsonNode now = call(OWNER, get("/opportunities/" + one), null, 200);
            assertEquals(lee, now.path("ownerId").asText());
            assertEquals("2027-03-31", now.path("expectedCloseOn").asText());
            assertEquals(2, now.path("version").asInt());
            JsonNode changes = call(OWNER, get("/opportunities/" + one + "/changes"), null, 200);
            assertEquals(2, changes.size());
            assertEquals("owner", changes.get(0).path("field").asText());
            assertEquals("2027-03-31", changes.get(1).path("to").asText());
        }
    }

    private static Map<String, Object> deal(String id, long version) {
        return Map.of("opportunityId", id, "expectedVersion", version);
    }

    /** A next step is moved to another day, and finished with what came of it in one go: both are kept, or neither. */
    @Test
    void aNextStepIsMovedAndFinishedWithWhatComesNext() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "steps-" + tag;
        flowMat.project(project, OWNER);
        flowMat.member(project, "viewer-" + tag, "viewer");
        flowMat.partner(project, "bakery-s-" + tag, "Bakery", true);
        String deal = call(OWNER, post("/opportunities"), opportunity(project, "bakery-s-" + tag, "Bread", null, null, null), 200)
            .path("opportunityId").asText();
        Map<String, Object> first = activity(project, "bakery-s-" + tag, null, deal, "Asked for a price");
        call(OWNER, post("/crm-activities/" + call(OWNER, post("/crm-activities"), first, 200).path("activityId").asText() + "/reschedule"),
            Map.of("nextStepOn", "2027-02-01"), 409);
        first.put("nextStep", "Send the quote");
        first.put("nextStepOn", "2027-01-05");
        String path = "/crm-activities/" + call(OWNER, post("/crm-activities"), first, 200).path("activityId").asText();

        call("viewer-" + tag, post(path + "/reschedule"), Map.of("nextStepOn", "2027-01-08"), 403);
        call(OWNER, post(path + "/reschedule"), null, 400);
        call(OWNER, post(path + "/reschedule"), Map.of("nextStepOn", "soon"), 400);
        assertEquals("2027-01-08", call(OWNER, post(path + "/reschedule"), Map.of("nextStepOn", "2027-01-08"), 200).path("nextStepOn").asText());
        Map<String, Object> noDay = new HashMap<>();
        noDay.put("nextStepOn", null);
        assertTrue(call(OWNER, post(path + "/reschedule"), noDay, 200).path("nextStepOn").isNull());

        Map<String, Object> followUp = new HashMap<>(Map.of("kind", "email", "happenedOn", "2027-01-08", "nextStepOn", "2027-01-15"));
        call(OWNER, post(path + "/done"), Map.of("followUp", followUp), 400);
        assertEquals(1, call(OWNER, get("/crm-follow-ups").param("projectId", project), null, 200).size());
        followUp.put("summary", "Sent the quote");
        followUp.put("nextStep", "Ask what they think");
        assertTrue(call(OWNER, post(path + "/done"), Map.of("followUp", followUp), 200).path("nextStepDone").asBoolean());
        JsonNode left = call(OWNER, get("/crm-follow-ups").param("projectId", project), null, 200);
        assertEquals(1, left.size());
        assertEquals("Ask what they think", left.get(0).path("nextStep").asText());
        assertEquals(deal, left.get(0).path("opportunityId").asText());

        // Sent again, the plain one changes nothing and the one with a follow-up logs nothing twice.
        call(OWNER, post(path + "/done"), Map.of("followUp", followUp), 409);
        call(OWNER, post(path + "/done"), null, 200);
        call(OWNER, post(path + "/reschedule"), Map.of("nextStepOn", "2027-01-20"), 409);
        assertEquals(3, call(OWNER, get("/crm-activities").param("projectId", project), null, 200).size());
    }

    /** A step that repeats leaves exactly one next turn, whoever finishes it and however often, on the day counted from where it began. */
    @Test
    void aRepeatingStepComesAgainOnce() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "repeat-" + tag;
        String partner = "bakery-r-" + tag;
        flowMat.project(project, OWNER);
        flowMat.member(project, "viewer-" + tag, "viewer");
        flowMat.member(project, "editor-" + tag, "editor");
        flowMat.partner(project, partner, "Bakery", true);
        String kim = call(OWNER, post("/crm-contacts"), contact(project, partner, "Kim", null, null), 200).path("contactId").asText();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        // The 31st of a January to come, so that nothing here depends on the day it runs.
        LocalDate january = LocalDate.of(today.getYear() + 2, 1, 31);
        Map<String, Object> first = activity(project, partner, kim, null, "Met");
        first.put("repeatEvery", "month");
        call(OWNER, post("/crm-activities"), first, 400);
        first.put("nextStep", "Monthly call");
        call(OWNER, post("/crm-activities"), first, 400);
        first.put("nextStepOn", january.toString());
        first.put("repeatEvery", "daily");
        call(OWNER, post("/crm-activities"), first, 400);
        first.put("repeatEvery", "month");
        JsonNode step = call(OWNER, post("/crm-activities"), first, 200);
        LocalDate february = january.plusMonths(1);
        assertEquals("month", step.path("repeatEvery").asText());
        assertEquals(february.toString(), step.path("nextTurnOn").asText());

        // Moved a few days, as the week plan does, it alone moves. Finished as FlowMat's screens do, with no body, by two at once and again.
        String path = "/crm-activities/" + step.path("activityId").asText();
        call(OWNER, post(path + "/reschedule"), Map.of("nextStepOn", january.plusDays(3).toString()), 200);
        try (var two = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            List<java.util.concurrent.Callable<JsonNode>> presses = new java.util.ArrayList<>();
            for (String user : List.of(OWNER, "editor-" + tag, OWNER, "editor-" + tag)) {
                presses.add(() -> call(user, post(path + "/done"), null, 200));
            }
            for (var press : two.invokeAll(presses)) {
                assertTrue(press.get().path("nextStepDone").asBoolean());
            }
        }
        JsonNode next = onlyStep(project);
        assertEquals("Monthly call " + february + " month", next.path("nextStep").asText() + " " + next.path("nextStepOn").asText() + " " + next.path("repeatEvery").asText());
        assertEquals("note Monthly call 끝냄", next.path("kind").asText() + " " + next.path("summary").asText());
        assertEquals(kim, next.path("contactId").asText());
        assertEquals(today.toString(), next.path("happenedOn").asText());

        // What came of it carries the next turn, back on the 31st; sent again it is refused and makes nothing.
        String second = "/crm-activities/" + next.path("activityId").asText() + "/done";
        Map<String, Object> spoke = Map.of("followUp", Map.of("kind", "call", "happenedOn", today.toString(), "summary", "Spoke"));
        call(OWNER, post(second), spoke, 200);
        call(OWNER, post(second), spoke, 409);
        next = onlyStep(project);
        assertEquals("Spoke " + january.plusMonths(2), next.path("summary").asText() + " " + next.path("nextStepOn").asText());
        assertEquals(31, january.plusMonths(2).getDayOfMonth());

        // A next step of its own is another one: both are left.
        call(OWNER, post("/crm-activities/" + next.path("activityId").asText() + "/done"), Map.of("followUp", Map.of("kind", "call", "happenedOn", today.toString(),
            "summary", "Wants a quote", "nextStep", "Send the quote", "nextStepOn", today.toString())), 200);
        JsonNode both = call(OWNER, get("/crm-follow-ups").param("projectId", project), null, 200);
        assertEquals(2, both.size());
        assertEquals("Send the quote", both.get(0).path("nextStep").asText());
        assertTrue(both.get(0).path("repeatEvery").isNull());
        assertEquals(january.plusMonths(3).toString(), both.get(1).path("nextStepOn").asText());
        call(OWNER, post("/crm-activities/" + both.get(0).path("activityId").asText() + "/done"), null, 200);

        // Ending it keeps the step, which then is finished for good.
        String last = "/crm-activities/" + both.get(1).path("activityId").asText();
        Map<String, Object> end = new HashMap<>();
        end.put("repeatEvery", null);
        call("viewer-" + tag, post(last + "/repeat"), end, 403);
        call("unrelated-user", post(last + "/repeat"), end, 403);
        call(OWNER, post(last + "/repeat"), null, 400);
        JsonNode ended = call(OWNER, post(last + "/repeat"), end, 200);
        assertTrue(ended.path("repeatEvery").isNull() && ended.path("nextTurnOn").isNull() && !ended.path("nextStepDone").asBoolean());
        assertEquals(both.get(1).path("nextStepOn"), ended.path("nextStepOn"));

        // Begun again from an overdue day: what was missed is not caught up on, and the weekday stays.
        LocalDate late = today.minusDays(17);
        call(OWNER, post(last + "/reschedule"), Map.of("nextStepOn", late.toString()), 200);
        call(OWNER, post(last + "/repeat"), Map.of("repeatEvery", "week"), 200);
        call(OWNER, post(last + "/done"), null, 200);
        JsonNode weekly = onlyStep(project);
        assertEquals(late.plusDays(21).toString(), weekly.path("nextStepOn").asText());
        call(OWNER, post(last + "/repeat"), end, 409);
        String weeklyPath = "/crm-activities/" + weekly.path("activityId").asText();
        call(OWNER, post(weeklyPath + "/repeat"), end, 200);
        call(OWNER, post(weeklyPath + "/done"), null, 200);
        assertEquals(0, call(OWNER, get("/crm-follow-ups").param("projectId", project), null, 200).size());
    }

    private JsonNode onlyStep(String project) throws Exception {
        JsonNode steps = call(OWNER, get("/crm-follow-ups").param("projectId", project), null, 200);
        assertEquals(1, steps.size());
        return steps.get(0);
    }

    /** Two contacts become one: activities move, nothing is overwritten unasked, and what was there before stays readable. */
    @Test
    void twoContactsAreMergedIntoOne() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String project = "merge-" + tag;
        String partner = "bakery-m-" + tag;
        flowMat.project(project, OWNER);
        flowMat.member(project, "viewer-" + tag, "viewer");
        flowMat.partner(project, partner, "Bakery", true);
        flowMat.partner(project, partner + "-2", "Mill", true);
        Map<String, Object> first = contact(project, partner, "Kim", "kim@example.com", null);
        first.put("jobTitle", null);
        String kept = call(OWNER, post("/crm-contacts"), first, 200).path("contactId").asText();
        Map<String, Object> second = contact(project, partner, "Kim", "old@example.com", null);
        second.put("note", "Calls after three");
        String merged = call(OWNER, post("/crm-contacts"), second, 200).path("contactId").asText();
        String third = call(OWNER, post("/crm-contacts"), contact(project, partner, "Lee", null, null), 200).path("contactId").asText();
        String elsewhere = call(OWNER, post("/crm-contacts"), contact(project, partner + "-2", "Kim", null, null), 200).path("contactId").asText();
        String mine = call(OWNER, post("/crm-activities"), activity(project, partner, kept, null, "Mine"), 200).path("activityId").asText();
        String moved = call(OWNER, post("/crm-activities"), activity(project, partner, merged, null, "Moved"), 200).path("activityId").asText();

        Map<String, Object> body = new HashMap<>(Map.of("keptId", kept, "keptVersion", 0, "mergedId", merged, "mergedVersion", 0));
        // Both have an e-mail: nobody's is overwritten unasked.
        call(OWNER, post("/crm-contacts/merge"), body, 400);
        body.put("choices", Map.of("email", "merged"));
        call("viewer-" + tag, post("/crm-contacts/merge"), body, 403);
        for (Map<String, Object> wrong : List.of(Map.<String, Object>of("mergedId", elsewhere), Map.<String, Object>of("mergedId", kept), Map.<String, Object>of("mergedId", "none"))) {
            Map<String, Object> bad = new HashMap<>(body);
            bad.putAll(wrong);
            call(OWNER, post("/crm-contacts/merge"), bad, 400);
        }
        Map<String, Object> stale = new HashMap<>(body);
        stale.put("mergedVersion", 3);
        call(OWNER, post("/crm-contacts/merge"), stale, 409);
        assertEquals(0, call(OWNER, get("/crm-contacts/" + kept + "/merges"), null, 200).size());

        body.put("requestId", "merge-" + tag);
        JsonNode one = call(OWNER, post("/crm-contacts/merge"), body, 200);
        assertEquals("old@example.com", one.path("email").asText());
        assertEquals("Buyer", one.path("jobTitle").asText());
        assertEquals("Calls after three", one.path("note").asText());
        // Sent again it changes nothing more, and another try is refused.
        assertEquals(one, call(OWNER, post("/crm-contacts/merge"), body, 200));
        body.put("requestId", null);
        call(OWNER, post("/crm-contacts/merge"), body, 409);

        for (JsonNode activity : call(OWNER, get("/crm-activities").param("projectId", project), null, 200)) {
            assertEquals(kept, activity.path("contactId").asText());
        }
        JsonNode record = call("viewer-" + tag, get("/crm-contacts/" + kept + "/merges"), null, 200);
        assertEquals(1, record.size());
        assertEquals("kim@example.com", record.get(0).path("kept").path("email").asText());
        assertEquals("old@example.com", record.get(0).path("merged").path("email").asText());
        assertTrue(record.get(0).path("merged").path("active").asBoolean());
        assertEquals(1, record.get(0).path("activities").size());
        assertEquals(moved, record.get(0).path("activities").get(0).path("activityId").asText());
        assertTrue(!mine.equals(moved));
        assertEquals(OWNER, record.get(0).path("mergedBy").asText());
        call("unrelated-user", get("/crm-contacts/" + kept + "/merges"), null, 403);

        // The merged one is still there, switched off and pointing at the other; it is changed no more, and nothing new is written to it.
        for (JsonNode contact : call(OWNER, get("/crm-contacts").param("projectId", project), null, 200)) {
            boolean gone = contact.path("contactId").asText().equals(merged);
            assertEquals(!gone, contact.path("active").asBoolean());
            assertEquals(gone ? kept : "null", contact.path("mergedInto").asText());
        }
        call(OWNER, put("/crm-contacts/" + merged), contact(project, partner, "Kim", null, 1L), 409);
        call(OWNER, post("/crm-activities"), activity(project, partner, merged, null, "Late"), 409);

        // No chains: not from or into a merged one, nor one that took another in.
        Map<String, Object> chain = new HashMap<>(Map.of("choices", Map.of("contactName", "kept", "email", "kept", "note", "kept", "phone", "kept", "jobTitle", "kept")));
        for (String[] pair : new String[][] {{third, merged}, {merged, third}, {third, kept}}) {
            chain.putAll(Map.of("keptId", pair[0], "keptVersion", pair[0].equals(third) ? 0 : 1, "mergedId", pair[1], "mergedVersion", pair[1].equals(third) ? 0 : 1));
            call(OWNER, post("/crm-contacts/merge"), chain, 409);
        }

        // The same two both ways at once: one goes through, the other finds it done.
        String left = call(OWNER, post("/crm-contacts"), contact(project, partner, "Park", null, null), 200).path("contactId").asText();
        String right = call(OWNER, post("/crm-contacts"), contact(project, partner, "Park", null, null), 200).path("contactId").asText();
        java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
        List<java.util.concurrent.Callable<Integer>> both = List.of(List.of(left, right), List.of(right, left)).stream()
            .<java.util.concurrent.Callable<Integer>>map(pair -> () -> {
                int status = mvc.perform(post("/crm-contacts/merge").header("Authorization", "Bearer " + OWNER).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsBytes(Map.of("keptId", pair.get(0), "keptVersion", 0, "mergedId", pair.get(1), "mergedVersion", 0))))
                    .andReturn().getResponse().getStatus();
                return status == 200 ? done.incrementAndGet() : status;
            }).toList();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            List<Integer> answers = new java.util.ArrayList<>();
            for (var answer : pool.invokeAll(both)) {
                answers.add(answer.get());
            }
            assertTrue(answers.containsAll(List.of(1, 409)), answers.toString());
        }

        chain.putAll(Map.of("keptId", kept, "keptVersion", 1, "mergedId", third, "mergedVersion", 0));
        assertEquals("Kim", call(OWNER, post("/crm-contacts/merge"), chain, 200).path("contactName").asText());
        assertEquals(2, call(OWNER, get("/crm-contacts/" + kept + "/merges"), null, 200).size());
    }

    private static Map<String, Object> contact(String project, String partner, String name, String email, Long expectedVersion) {
        Map<String, Object> body = new HashMap<>(Map.of("projectId", project, "partnerId", partner, "contactName", name));
        body.put("email", email);
        body.put("jobTitle", "Buyer");
        body.put("phone", "010-1234-5678");
        body.put("expectedVersion", expectedVersion);
        return body;
    }

    private static Map<String, Object> opportunity(String project, String partner, String title, String stage, String amount, Long version) {
        Map<String, Object> body = new HashMap<>(Map.of("projectId", project, "partnerId", partner, "title", title));
        body.put("stage", stage);
        body.put("expectedAmount", amount == null ? null : new BigDecimal(amount));
        body.put("expectedVersion", version);
        if ("lost".equals(stage)) {
            body.put("lostReason", null);
        }
        return body;
    }

    private static Map<String, Object> activity(String project, String partner, String contact, String opportunity, String summary) {
        Map<String, Object> body = new HashMap<>(Map.of("projectId", project, "partnerId", partner, "kind", "call",
            "happenedOn", LocalDate.now().toString(), "summary", summary));
        body.put("contactId", contact);
        body.put("opportunityId", opportunity);
        return body;
    }

    private JsonNode call(String user, MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        if (user != null) request.header("Authorization", "Bearer " + user);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        var response = mvc.perform(request).andReturn().getResponse();
        String content = response.getContentAsString();
        JsonNode parsed = content.isBlank() ? mapper.createObjectNode() : mapper.readTree(content);
        assertEquals(expected, response.getStatus(), parsed.path("message").asText());
        return parsed.path("data");
    }
}
