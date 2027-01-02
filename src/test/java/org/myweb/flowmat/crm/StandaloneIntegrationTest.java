package org.myweb.flowmat.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.myweb.flowmat.crm.access.CurrentUser;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.myweb.flowmat.crm.local.MasterCheck;
import org.myweb.flowmat.crm.support.FakeFlowMat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The service without an ERP (docs/adr/ADR-003-standalone.md), on a database of its own: only sign-in and projects are FlowMat's (made
 * up here); customers are kept in the service, and deals, contacts and activities go as they do with an ERP.
 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {"crm.master=local", "spring.jpa.hibernate.ddl-auto=validate", "flowmat.api.base-url=http://127.0.0.1:9"})
class StandaloneIntegrationTest {
    private static final String PROJECT = "alone";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FakeFlowMat flowMat;

    @TestConfiguration
    static class SignIn {
        @Bean
        FakeFlowMat fakeFlowMat() {
            return new FakeFlowMat();
        }

        @Bean
        @Primary
        CurrentUser fakeCurrentUser(FakeFlowMat flowMat) {
            return flowMat.currentUser;
        }

        @Bean
        @Primary
        ProjectAccess fakeProjectAccess(FakeFlowMat flowMat) {
            return flowMat.projectAccess;
        }
    }

    @Test
    void aDealIsWonWithACustomerKeptHere() throws Exception {
        flowMat.project(PROJECT, "kim");
        flowMat.member(PROJECT, "viewer", "viewer");
        flowMat.project("other", "kim");
        assertThat(call("kim", get("/crm-settings"), null, 200).path("master").asText()).isEqualTo("local");
        assertThat(call("viewer", get("/crm-projects"), null, 200)).hasSize(1);

        // A name is needed and taken once whatever its case; the business number must pass its check digit.
        call("kim", post("/crm-customers"), customer(null, null), 400);
        call("kim", post("/crm-customers"), customer("한빛기계", "123-45-67890"), 400);
        call("kim", post("/crm-customers"), customer("한빛기계", "12345"), 400);
        call("viewer", post("/crm-customers"), customer("한빛기계", null), 403);
        JsonNode made = call("kim", post("/crm-customers"), customer("Hanbit", "1234567891"), 200);
        assertThat(made.path("businessNumber").asText()).isEqualTo("123-45-67891");
        call("kim", post("/crm-customers"), customer("HANBIT", null), 409);
        JsonNode second = call("kim", post("/crm-customers"), customer("Hanbit Busan", "123-45-67891"), 200);
        Map<String, Object> again = customer("Hanbit Daegu", null);
        again.put("requestId", "r-1");
        JsonNode daegu = call("kim", post("/crm-customers"), again, 200);
        assertThat(call("kim", post("/crm-customers"), again, 200)).isEqualTo(daegu);
        jdbc.update("delete from crm_customer where customer_id = ?", daegu.path("customerId").asText());
        String id = made.path("customerId").asText();
        String path = "/crm-customers/" + id;
        Map<String, Object> change = customer("Hanbit Busan", null);
        change.put("expectedVersion", 0);
        call("kim", put(path), change, 409);
        change.put("customerName", "한빛기계");
        change.put("phone", "전화 없음");
        call("kim", put(path), change, 400);
        change.put("phone", "02-000-1234");
        assertThat(call("kim", put(path), change, 200).path("version").asInt()).isEqualTo(1);
        call("kim", put(path), change, 409);
        call("kim", put("/crm-customers/none"), change, 404);

        // Contacts, deals and activities point at it as they would at an ERP's partner; another project does not see it.
        call("kim", post("/crm-contacts"), Map.of("projectId", PROJECT, "partnerId", id, "contactName", "김민지"), 200);
        call("kim", post("/opportunities"), Map.of("projectId", "other", "partnerId", id, "title", "브래킷"), 400);
        JsonNode deal = call("kim", post("/opportunities"), Map.of("projectId", PROJECT, "partnerId", id, "title", "브래킷", "expectedAmount", 1000), 200);
        assertThat(deal.path("partnerName").asText()).isEqualTo("한빛기계");
        String dealPath = "/opportunities/" + deal.path("opportunityId").asText();
        call("kim", post("/crm-activities"), Map.of("projectId", PROJECT, "partnerId", id, "kind", "call", "happenedOn", "2027-01-01", "summary", "통화"), 200);
        assertThat(call("viewer", get("/opportunities/search").param("projectId", PROJECT).param("q", "한빛"), null, 200).path("items")).hasSize(1);
        for (String text : List.of("020001234", "+82 2-000", "한빛")) {
            JsonNode found = call("viewer", get("/crm-search").param("projectId", PROJECT).param("q", text), null, 200);
            assertThat(found.path("partners").path(0).path("partnerId").asText()).as(text).isEqualTo(id);
            assertThat(found.path("openDeals").path(id)).as(text).hasSize(1);
        }
        assertThat(call("viewer", get("/crm-search").param("projectId", PROJECT).param("q", "123-45-6"), null, 200).path("partners").path(0)
            .path("partnerName").asText()).isEqualTo("Hanbit Busan");

        // All there is of one customer: its deals, and a contact that was for none of them. Another project does not see them.
        assertThat(call("viewer", get("/opportunities/list").param("projectId", PROJECT).param("partnerId", id), null, 200).path("count").asInt()).isEqualTo(1);
        assertThat(call("viewer", get("/crm-activities").param("projectId", PROJECT).param("partnerId", id), null, 200)).hasSize(1);
        assertThat(call("kim", get("/opportunities/list").param("projectId", "other").param("partnerId", id), null, 200).path("count").asInt()).isZero();
        for (String list : List.of("/crm-activities", "/crm-contacts")) {
            assertThat(call("kim", get(list).param("projectId", "other").param("partnerId", id), null, 200)).as(list).isEmpty();
            call("viewer", get(list).param("projectId", "other").param("partnerId", id), null, 403);
        }

        // What was written down is read in parts that are the whole cut up, those of one day by when they were written.
        for (int i = 0; i < 4; i++) {
            call("kim", post("/crm-activities"), Map.of("projectId", PROJECT, "partnerId", id, "kind", "call", "happenedOn", i < 2 ? "2026-12-01" : "2027-01-01",
                "summary", "통화 " + i), 200);
        }
        JsonNode whole = call("viewer", get("/crm-activities").param("projectId", PROJECT).param("partnerId", id), null, 200);
        assertThat(whole).extracting(one -> one.path("summary").asText()).containsExactly("통화 3", "통화 2", "통화", "통화 1", "통화 0");
        List<JsonNode> parts = new java.util.ArrayList<>();
        for (String page : List.of("0", "1", "2")) {
            call("viewer", get("/crm-activities").param("projectId", PROJECT).param("partnerId", id).param("limit", "2").param("page", page), null, 200).forEach(parts::add);
        }
        assertThat(parts).containsExactlyElementsOf(whole);
        for (String[] bad : new String[][] {{"limit", "0"}, {"limit", "201"}, {"page", "1"}}) {
            call("viewer", get("/crm-activities").param("projectId", PROJECT).param(bad[0], bad[1]), null, 400);
        }
        call("viewer", get("/opportunities/list").param("projectId", "other").param("partnerId", id), null, 403);

        // There are no items or quotes to point at.
        call("kim", post("/opportunities"), Map.of("projectId", PROJECT, "partnerId", id, "title", "품목", "lines",
            List.of(Map.of("itemId", "any", "quantity", 1, "unitPrice", 1))), 400);
        call("kim", post(dealPath + "/quote"), Map.of("salesOrderId", "any"), 400);
        assertThat(call("kim", put(dealPath), Map.of("partnerId", id, "title", "브래킷", "stage", "won", "expectedVersion", 0), 200).path("stage").asText())
            .isEqualTo("won");

        // Many at once: a name that is here is skipped, a shared business number is pointed out, and one bad row keeps all out.
        List<Map<String, String>> file = List.of(Map.of("customerName", "hanbit BUSAN"), Map.of("customerName", "다온전자", "businessNumber", "1234567891"),
            Map.of("customerName", "새벽산업"), Map.of("customerName", "새벽산업"));
        List<Map<String, String>> bad = new java.util.ArrayList<>(file);
        bad.add(Map.of("customerName", "틀린번호", "businessNumber", "123-45-67890"));
        assertThat(call("kim", post("/crm-customers/import"), Map.of("projectId", PROJECT, "rows", bad), 200).path("saved").asBoolean()).isFalse();
        JsonNode imported = call("kim", post("/crm-customers/import"), Map.of("projectId", PROJECT, "rows", file), 200);
        assertThat(imported.path("rows")).extracting(one -> one.path("status").asText()).containsExactly("same", "new", "new", "same");
        assertThat(imported.path("rows").get(1).path("message").asText()).endsWith("has the same business number.");
        assertThat(call("kim", post("/crm-customers/import"), Map.of("projectId", PROJECT, "rows", file), 200).path("created").asInt()).isZero();
        jdbc.update("delete from crm_customer where customer_name in ('다온전자', '새벽산업')");

        // Switched off, it stays for the deals that point at it.
        Map<String, Object> off = customer("Hanbit Busan", null);
        off.put("active", false);
        off.put("expectedVersion", 0);
        call("kim", put("/crm-customers/" + second.path("customerId").asText()), off, 200);
        assertThat(call("viewer", get("/crm-partners").param("projectId", PROJECT), null, 200)).extracting(one -> one.path("active").asBoolean())
            .containsExactly(false, true);
        assertThat(call("viewer", get("/crm-customers").param("projectId", PROJECT), null, 200)).hasSize(2);

        // The other master does not start on these records, nor this one on an ERP's.
        new MasterCheck(new CrmMaster("local"), jdbc).run(null);
        assertThatThrownBy(() -> new MasterCheck(new CrmMaster("erp"), jdbc).run(null)).hasMessageContaining("CRM_MASTER");
        jdbc.update("update crm_contact set partner_id = 'an-erp-partner'");
        assertThatThrownBy(() -> new MasterCheck(new CrmMaster("local"), jdbc).run(null)).hasMessageContaining("made with erp");
        assertThatThrownBy(() -> new CrmMaster("both")).hasMessageContaining("erp or local");
    }

    /** Two customers become one: everything moves, nothing is overwritten unasked, and the one merged stays known without coming back. */
    @Test
    void twoCustomersAreMergedIntoOne() throws Exception {
        String project = "merging";
        flowMat.project(project, "kim");
        flowMat.member(project, "viewer", "viewer");
        flowMat.project("elsewhere", "kim");
        JsonNode kept = add(project, "한빛기계", "123-45-67891", "02-111-2222");
        JsonNode merged = add(project, "(주)한빛기계", null, "031-333-4444");
        JsonNode third = add(project, "다온전자", null, null);
        JsonNode foreign = add("elsewhere", "한빛기계", null, null);
        String k = kept.path("customerId").asText();
        String m = merged.path("customerId").asText();
        for (String id : List.of(k, m)) {
            call("kim", post("/crm-contacts"), Map.of("projectId", project, "partnerId", id, "contactName", "김민지"), 200);
        }
        String deal = call("kim", post("/opportunities"), Map.of("projectId", project, "partnerId", m, "title", "브래킷", "stage", "won"), 200).path("opportunityId").asText();
        Object changedAt = jdbc.queryForList("select updated_at from opportunity where opportunity_id = ?", deal).get(0).get("updated_at");
        JsonNode step = call("kim", post("/crm-activities"), Map.of("projectId", project, "partnerId", m, "kind", "call", "happenedOn", "2027-01-01", "summary", "통화",
            "nextStep", "안부 전화", "nextStepOn", "2027-02-01", "repeatEvery", "month"), 200);
        assertThat(call("viewer", get("/crm-customers/" + m + "/holdings"), null, 200).toString()).isEqualTo("{\"deals\":1,\"contacts\":1,\"activities\":1}");

        // Refused: no right, another project's, itself, an old version, and a difference nobody decided.
        Map<String, Object> merge = new HashMap<>(Map.of("keptId", k, "keptVersion", 0, "mergedId", m, "mergedVersion", 0, "requestId", "m-1",
            "choices", Map.of("customerName", "merged", "phone", "kept")));
        for (String who : List.of("viewer", "stranger")) {
            call(who, post("/crm-customers/merge"), merge, 403);
        }
        for (String path : List.of("/merges", "/holdings")) {
            call("stranger", get("/crm-customers/" + k + path), null, 403);
            call("kim", get("/crm-customers/none" + path), null, 404);
        }
        call("kim", post("/crm-customers/merge"), null, 400);
        call("kim", post("/crm-customers/merge"), with(merge, "mergedId", foreign.path("customerId").asText()), 400);
        call("kim", post("/crm-customers/merge"), with(merge, "mergedId", k), 400);
        call("kim", post("/crm-customers/merge"), with(merge, "mergedVersion", 4), 409);
        call("kim", post("/crm-customers/merge"), with(merge, "choices", Map.of("phone", "kept")), 400);
        assertThat(left(m)).isEqualTo(3);

        JsonNode done = call("kim", post("/crm-customers/merge"), merge, 200);
        assertThat(List.of(done.path("customerName").asText(), done.path("businessNumber").asText(), done.path("phone").asText()))
            .containsExactly("(주)한빛기계", "123-45-67891", "02-111-2222");
        // Sent again it answers the same and moves nothing more.
        assertThat(call("kim", post("/crm-customers/merge"), merge, 200)).isEqualTo(done);
        assertThat(left(m)).isZero();
        assertThat(call("viewer", get("/opportunities/" + deal), null, 200).path("version").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForList("select updated_at from opportunity where opportunity_id = ?", deal).get(0).get("updated_at")).isEqualTo(changedAt);
        // The two contacts of one name stay two, and what each customer was is kept with what moved.
        assertThat(call("viewer", get("/crm-contacts").param("projectId", project).param("partnerId", k), null, 200)).hasSize(2);
        JsonNode record = call("viewer", get("/crm-customers/" + k + "/merges"), null, 200).get(0);
        assertThat(record.path("merged").path("phone").asText()).isEqualTo("031-333-4444");
        assertThat(record.path("kept").path("customerName").asText()).isEqualTo("한빛기계");
        assertThat(record.path("mergedBy").asText()).isEqualTo("kim");
        assertThat(List.of(record.path("deals").size(), record.path("contacts").size(), record.path("activities").size())).containsExactly(1, 1, 1);

        // It stays, off, pointing at the other, and takes nothing more.
        JsonNode gone = StreamSupport.stream(call("viewer", get("/crm-customers").param("projectId", project), null, 200).spliterator(), false)
            .filter(one -> one.path("customerId").asText().equals(m)).findFirst().orElseThrow();
        assertThat(List.of(gone.path("mergedInto").asText(), gone.path("active").asText(), gone.path("customerName").asText())).containsExactly(k, "false", "한빛기계");
        call("kim", put("/crm-customers/" + m), Map.of("customerName", "한빛기계", "active", true, "expectedVersion", 1), 409);
        call("kim", post("/crm-contacts"), Map.of("projectId", project, "partnerId", m, "contactName", "이"), 409);
        call("kim", post("/opportunities"), Map.of("projectId", project, "partnerId", m, "title", "새것"), 409);
        call("kim", put("/opportunities/" + deal), Map.of("partnerId", m, "title", "브래킷", "stage", "won", "expectedVersion", 1), 409);
        call("kim", post("/crm-activities"), Map.of("projectId", project, "partnerId", m, "kind", "call", "happenedOn", "2027-01-01", "summary", "통화"), 409);
        // Neither into a third, nor as the one a third goes into; the one that took it in is not merged away.
        String t = third.path("customerId").asText();
        for (String[] pair : new String[][] {{t, "0", m, "1"}, {m, "1", t, "0"}, {t, "0", k, "1"}}) {
            call("kim", post("/crm-customers/merge"), Map.of("keptId", pair[0], "keptVersion", Integer.parseInt(pair[1]), "mergedId", pair[2], "mergedVersion",
                Integer.parseInt(pair[3]), "choices", Map.of("customerName", "kept")), 409);
        }

        // Found by what either was called and by either number, as one.
        for (String text : List.of("한빛", "(주)한빛", "0313334444")) {
            JsonNode partners = call("viewer", get("/crm-search").param("projectId", project).param("q", text), null, 200).path("partners");
            assertThat(partners).as(text).extracting(one -> one.path("partnerId").asText()).containsExactly(k);
        }

        // A file that names either makes nobody, and one typed by hand is refused.
        JsonNode file = call("kim", post("/crm-customers/import"), Map.of("projectId", project, "rows", List.of(Map.of("customerName", "한빛기계"),
            Map.of("customerName", "(주)한빛기계"), Map.of("customerName", "한빛 부산", "businessNumber", "1234567891")), "dryRun", true), 200);
        assertThat(file.path("rows")).extracting(one -> one.path("status").asText()).containsExactly("same", "same", "new");
        assertThat(file.path("rows").get(2).path("message").asText()).startsWith("(주)한빛기계 has");
        call("kim", post("/crm-customers"), Map.of("projectId", project, "customerName", "한빛기계"), 409);
        // The name it gave up can be taken back by it alone.
        assertThat(call("kim", put("/crm-customers/" + k), Map.of("customerName", "한빛기계", "expectedVersion", 1), 200).path("customerName").asText()).isEqualTo("한빛기계");

        // The repeating step goes on with the other.
        call("kim", post("/crm-activities/" + step.path("activityId").asText() + "/done"), null, 200);
        assertThat(call("viewer", get("/crm-follow-ups").param("projectId", project), null, 200).path(0).path("partnerId").asText()).isEqualTo(k);
    }

    /** Whichever of the two has the lower id, and so is locked and written first, the kept one can take the other's name, and give it back. */
    @Test
    void theKeptCustomerTakesTheOthersName() throws Exception {
        flowMat.project("naming", "kim");
        for (boolean lowerKept : List.of(true, false)) {
            List<JsonNode> pair = java.util.stream.Stream.of(add("naming", "가 " + lowerKept, null, null), add("naming", "나 " + lowerKept, null, null))
                .sorted(java.util.Comparator.comparing(one -> one.path("customerId").asText())).toList();
            JsonNode kept = pair.get(lowerKept ? 0 : 1);
            JsonNode merged = pair.get(lowerKept ? 1 : 0);
            String id = kept.path("customerId").asText();
            assertThat(call("kim", post("/crm-customers/merge"), Map.of("keptId", id, "keptVersion", 0, "mergedId", merged.path("customerId").asText(), "mergedVersion", 0,
                "choices", Map.of("customerName", "merged")), 200).path("customerName")).isEqualTo(merged.path("customerName"));
            assertThat(call("kim", put("/crm-customers/" + id), Map.of("customerName", kept.path("customerName").asText(), "expectedVersion", 1), 200)
                .path("customerName")).isEqualTo(kept.path("customerName"));
        }
    }

    /** Written to the merged customer at the same moment, a record is moved or refused; none stays behind. */
    @Test
    void nothingIsLeftWithACustomerBeingMerged() throws Exception {
        String project = "racing";
        flowMat.project(project, "kim");
        String k = add(project, "남는 곳", null, null).path("customerId").asText();
        String m = add(project, "합칠 곳", null, null).path("customerId").asText();
        String step = call("kim", post("/crm-activities"), Map.of("projectId", project, "partnerId", m, "kind", "call", "happenedOn", "2027-01-01", "summary", "통화",
            "nextStep", "전화", "nextStepOn", "2027-02-01", "repeatEvery", "week"), 200).path("activityId").asText();
        String deal = call("kim", post("/opportunities"), Map.of("projectId", project, "partnerId", k, "title", "옮길 것"), 200).path("opportunityId").asText();
        Map<String, Object> merge = Map.of("keptId", k, "keptVersion", 0, "mergedId", m, "mergedVersion", 0, "choices", Map.of("customerName", "kept"));
        try (var pool = Executors.newFixedThreadPool(8); var one = jdbc.getDataSource().getConnection(); var two = jdbc.getDataSource().getConnection()) {
            // A writer that came first and has not finished: the merge waits for it, and then moves what it wrote.
            one.setAutoCommit(false);
            try (var sql = one.createStatement()) {
                sql.execute("select 1 from crm_customer where customer_id = '" + m + "' for share");
                sql.execute("insert into crm_activity (activity_id, project_id, partner_id, kind, happened_on, summary, created_by, created_at) values ('late-"
                    + project + "', '" + project + "', '" + m + "', 'call', '2027-01-01', '늦게 적은 것', 'kim', now())");
            }
            Future<JsonNode> merging = pool.submit(() -> call("kim", post("/crm-customers/merge"), merge, 200));
            waitFor(1);
            assertThat(merging.isDone()).isFalse();

            // Writers that come while the merge is under way; the second connection keeps it from finishing until all of them wait.
            two.setAutoCommit(false);
            try (var sql = two.createStatement()) {
                sql.execute("select 1 from crm_activity where activity_id = '" + step + "' for update");
            }
            one.commit();
            waitFor(1);
            List<MockHttpServletRequestBuilder> late = List.of(post("/crm-contacts"), post("/crm-activities"), post("/opportunities"), put("/opportunities/" + deal),
                post("/crm-contacts/import"), post("/crm-activities/" + step + "/done"));
            List<Map<String, Object>> bodies = List.of(Map.of("projectId", project, "partnerId", m, "contactName", "이"),
                Map.of("projectId", project, "partnerId", m, "kind", "call", "happenedOn", "2027-01-01", "summary", "통화"),
                Map.of("projectId", project, "partnerId", m, "title", "새것"), Map.of("partnerId", m, "title", "옮길 것", "stage", "lead", "expectedVersion", 0),
                Map.of("projectId", project, "rows", List.of(Map.of("partnerName", "합칠 곳", "contactName", "박"))), Map.of());
            List<Future<JsonNode>> writing = new ArrayList<>();
            for (int i = 0; i < late.size(); i++) {
                int at = i;
                writing.add(pool.submit(() -> call("kim", late.get(at), bodies.get(at), 409)));
            }
            waitFor(1 + late.size());
            two.commit();
            merging.get();
            for (Future<JsonNode> each : writing) {
                each.get();
            }
        }
        assertThat(left(m)).isZero();
        assertThat(jdbc.queryForObject("select partner_id from crm_activity where activity_id = 'late-racing'", String.class)).isEqualTo(k);
        assertThat(jdbc.queryForObject("select count(*) from crm_contact where project_id = ?", Integer.class, project)).isZero();
        // Refused once, the step is finished with the customer it has now.
        call("kim", post("/crm-activities/" + step + "/done"), null, 200);
        assertThat(left(m)).isZero();
    }

    /** Until this many of the database's connections wait for a lock. */
    private void waitFor(int waiting) throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            if (jdbc.queryForObject("select count(*) from pg_stat_activity where wait_event_type = 'Lock' and datname = current_database()", Integer.class) >= waiting) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Nothing waits: " + jdbc.queryForList("select state, wait_event_type, query from pg_stat_activity where datname = current_database()"));
    }

    private int left(String customerId) {
        return jdbc.queryForObject("select (select count(*) from opportunity where partner_id = :id) + (select count(*) from crm_contact where partner_id = :id) "
            .replace(":id", "'" + customerId + "'") + "+ (select count(*) from crm_activity where partner_id = '" + customerId + "')", Integer.class);
    }

    private JsonNode add(String project, String name, String number, String phone) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("projectId", project, "customerName", name));
        body.put("businessNumber", number);
        body.put("phone", phone);
        return call("kim", post("/crm-customers"), body, 200);
    }

    private static Map<String, Object> with(Map<String, Object> body, String key, Object value) {
        Map<String, Object> changed = new HashMap<>(body);
        changed.put(key, value);
        changed.remove("requestId");
        return changed;
    }

    private static Map<String, Object> customer(String name, String number) {
        Map<String, Object> body = new HashMap<>(Map.of("projectId", PROJECT));
        body.put("customerName", name);
        body.put("businessNumber", number);
        return body;
    }

    private JsonNode call(String user, MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        request.header("Authorization", "Bearer " + user);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        }
        var response = mvc.perform(request).andReturn().getResponse();
        JsonNode answer = mapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        assertThat(response.getStatus()).as(answer.path("message").asText()).isEqualTo(expected);
        return answer.path("data");
    }
}
