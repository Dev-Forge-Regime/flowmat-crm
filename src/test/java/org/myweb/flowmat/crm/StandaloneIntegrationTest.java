package org.myweb.flowmat.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
