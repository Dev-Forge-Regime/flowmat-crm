package org.myweb.flowmat.crm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * What was saved is answered as saved, though FlowMat goes away the moment it is: the stand-in answers over HTTP until the database
 * holds something new, and fails from then on. A failure here would have the person save the same thing twice.
 */
@AutoConfigureMockMvc
@SpringBootTest
class SavedAnswerTest {
    private static final String PARTNER = "{\"partnerId\":\"a\",\"projectId\":\"p\",\"partnerName\":\"Bakery\",\"customer\":true,\"active\":true}";
    private static final Map<String, String> ANSWERS = Map.of("/users/me", "{\"userId\":\"kim\"}", "/projects/p/edition", "{\"erp\":true}",
        "/project-members?projectId=p", "[{\"userId\":\"kim\",\"projectRole\":\"owner\",\"memberStatus\":\"active\"}]",
        "/partners/a", PARTNER, "/partners?projectId=p&includeInactive=true", "[" + PARTNER + "]",
        "/units?includeInactive=true", "[{\"unitId\":\"u\",\"unitCode\":\"EA\"}]",
        "/items?projectId=p", "[{\"itemId\":\"i\",\"projectId\":\"p\",\"itemCode\":\"BREAD\",\"itemName\":\"Bread\",\"unitId\":\"u\"}]",
        "/sales-orders/s", "{\"salesOrderId\":\"s\",\"projectId\":\"p\",\"orderNumber\":\"SO-0001\",\"status\":\"quote\",\"partnerId\":\"a\"}");
    /** Changes with every save there is. */
    private static final String STATE = "select (select count(*) from crm_contact) + (select count(*) from crm_activity) + (select count(*) from opportunity) "
        + "+ (select coalesce(sum(version), 0) from crm_contact) + (select coalesce(sum(version), 0) from opportunity) "
        + "+ (select count(next_step_done_at) + count(next_step_on) from crm_activity)";
    private static volatile long before = -1;

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void flowMat(DynamicPropertyRegistry registry) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", SavedAnswerTest::answer);
        server.start();
        registry.add("flowmat.api.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    @Test
    void everySaveIsAnsweredWithoutAskingFlowMatAgain() throws Exception {
        JsonNode contact = save(post("/crm-contacts"), Map.of("projectId", "p", "partnerId", "a", "contactName", "Kim"));
        assertThat(contact.path("partnerName").asText()).isEqualTo("Bakery");
        save(put("/crm-contacts/" + contact.path("contactId").asText()), Map.of("contactName", "Kim M", "expectedVersion", 0));

        JsonNode deal = save(post("/opportunities"), Map.of("projectId", "p", "partnerId", "a", "title", "Bread",
            "lines", List.of(Map.of("itemId", "i", "quantity", 2, "unitPrice", 3))));
        assertThat(deal.path("lines").get(0).path("itemCode").asText()).isEqualTo("BREAD");
        String path = "/opportunities/" + deal.path("opportunityId").asText();
        // Without lines in the request it keeps its own, and the answer still names their items.
        assertThat(save(put(path), Map.of("partnerId", "a", "title", "Rye", "stage", "lead", "expectedVersion", 0)).path("lines").get(0)
            .path("unitCode").asText()).isEqualTo("EA");
        assertThat(save(post(path + "/quote"), Map.of("salesOrderId", "s")).path("orderNumber").asText()).isEqualTo("SO-0001");
        assertThat(save(put(path), Map.of("partnerId", "a", "title", "Rye", "stage", "won", "expectedVersion", 2)).path("orderStatus").asText())
            .isEqualTo("quote");

        JsonNode call = save(post("/crm-activities"), Map.of("projectId", "p", "partnerId", "a", "kind", "call", "happenedOn", "2027-01-01",
            "summary", "Called", "nextStep", "Call again"));
        String step = "/crm-activities/" + call.path("activityId").asText();
        save(post(step + "/reschedule"), Map.of("nextStepOn", "2027-01-05"));
        save(post(step + "/done"), Map.of("followUp", Map.of("kind", "call", "happenedOn", "2027-01-05", "summary", "Called again")));
    }

    private JsonNode save(MockHttpServletRequestBuilder request, Object body) throws Exception {
        before = state();
        var response = mvc.perform(request.header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsBytes(body))).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        assertThat(state()).as("something was saved").isNotEqualTo(before);
        return mapper.readTree(response.getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    private static long state() throws Exception {
        try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var rows = connection.createStatement().executeQuery(STATE)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        String data;
        try {
            data = state() == before ? ANSWERS.get(exchange.getRequestURI().toString()) : null;
        } catch (Exception e) {
            data = null;
        }
        byte[] body = ("{\"success\":" + (data != null) + ",\"data\":" + data + "}").getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(data == null ? 503 : 200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
