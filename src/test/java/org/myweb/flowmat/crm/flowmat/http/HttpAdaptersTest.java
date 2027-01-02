package org.myweb.flowmat.crm.flowmat.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myweb.flowmat.crm.access.MemberView;
import org.myweb.flowmat.crm.access.ProjectView;
import org.myweb.flowmat.crm.flowmat.ItemView;
import org.myweb.flowmat.crm.flowmat.PartnerView;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.myweb.flowmat.crm.local.CrmMaster;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The adapters against a stand-in for FlowMat's HTTP API that answers as FlowMat does ({@code {success, data, message}}): the
 * caller's token is passed on, and FlowMat's refusals, failures and silence come back as this service's errors.
 */
class HttpAdaptersTest {
    private static final String TOKEN = "Bearer token-of-kim";

    private final Map<String, Answer> answers = new ConcurrentHashMap<>();
    private final List<String> asked = new CopyOnWriteArrayList<>();
    private final List<String> tokens = new CopyOnWriteArrayList<>();
    private final ObjectMapper mapper = new ObjectMapper();
    private HttpServer server;
    private FlowMatClient client;

    record Answer(int status, String body) {
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::answer);
        server.start();
        client = client("http://127.0.0.1:" + server.getAddress().getPort());
        signIn(TOKEN);
        answers.put("/users/me", ok("{\"userId\":\"kim\",\"userName\":\"Kim\"}"));
        answers.put("/projects/p1/edition", ok("{\"projectId\":\"p1\",\"erp\":true,\"mes\":false,\"flow\":true}"));
        answers.put("/project-members?projectId=p1", ok("[{\"userId\":\"lee\",\"projectRole\":\"owner\"},"
            + "{\"userId\":\"kim\",\"projectRole\":\"editor\"}]"));
    }

    @AfterEach
    void stop() {
        server.stop(0);
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void projectAccessAsksFlowMatAsTheCallerAndRemembersForTheRequest() {
        HttpProjectAccess access = access(CrmMaster.ERP);
        FlowMatCurrentUser user = new FlowMatCurrentUser(client);
        assertEquals("kim", user.requireId());
        assertEquals("kim", user.requireId());
        access.requireProjectWriteAccess("p1");
        access.requireProjectReadAccess("p1");
        assertEquals(List.of("/users/me", "/projects/p1/edition", "/project-members?projectId=p1"), asked);
        assertTrue(tokens.stream().allMatch(TOKEN::equals));
    }

    @Test
    void aViewerReadsButDoesNotWrite() {
        answers.put("/project-members?projectId=p1", ok("[{\"userId\":\"kim\",\"projectRole\":\"viewer\"}]"));
        HttpProjectAccess access = access(CrmMaster.ERP);
        access.requireProjectReadAccess("p1");
        assertEquals(ErrorCode.FORBIDDEN, refusal(() -> access.requireProjectWriteAccess("p1")).getErrorCode());
    }

    @Test
    void aProjectWhoseEditionLeavesOutErpIsRefused() {
        answers.put("/projects/p4/edition", ok("{\"projectId\":\"p4\",\"erp\":false,\"mes\":true,\"flow\":true}"));
        BusinessException refused = refusal(() -> access(CrmMaster.ERP).requireProjectReadAccess("p4"));
        assertEquals(ErrorCode.FORBIDDEN, refused.getErrorCode());
        assertTrue(refused.getMessage().contains("leaves out ERP"));
        // Standing alone, the service needs the project but not its ERP.
        access(CrmMaster.LOCAL).requireProjectReadAccess("p4");
    }

    @Test
    void flowMatsRefusalsComeBackWithTheirMessages() {
        answers.put("/projects/p2/edition", new Answer(403, "{\"success\":false,\"data\":null,\"message\":\"Not a member of this project.\"}"));
        answers.put("/projects/p3/edition", new Answer(404, "{\"success\":false,\"data\":null,\"message\":null}"));
        HttpProjectAccess access = access(CrmMaster.ERP);
        BusinessException forbidden = refusal(() -> access.requireProjectReadAccess("p2"));
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getErrorCode());
        assertEquals("Not a member of this project.", forbidden.getMessage());
        assertEquals(ErrorCode.NOT_FOUND, refusal(() -> access.requireProjectReadAccess("p3")).getErrorCode());
        answers.put("/users/me", new Answer(401, "{\"success\":false,\"message\":\"Sign in again.\"}"));
        assertEquals(ErrorCode.UNAUTHORIZED, refusal(() -> new FlowMatCurrentUser(client).requireId()).getErrorCode());
    }

    @Test
    void withoutASignInNothingIsAsked() {
        signIn(null);
        assertEquals(ErrorCode.UNAUTHORIZED, refusal(() -> access(CrmMaster.ERP).requireProjectReadAccess("p1")).getErrorCode());
        RequestContextHolder.resetRequestAttributes();
        assertEquals(ErrorCode.UNAUTHORIZED, refusal(() -> client.get("/users/me")).getErrorCode());
        assertTrue(asked.isEmpty());
    }

    @Test
    void aFailingOrSilentFlowMatIsABadGateway() throws IOException {
        answers.put("/projects/p1/edition", new Answer(500, "{\"success\":false}"));
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> access(CrmMaster.ERP).requireProjectReadAccess("p1")).getErrorCode());
        answers.put("/users/me", new Answer(200, "<html>a proxy page</html>"));
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> client.get("/users/me")).getErrorCode());
        answers.put("/users/me", new Answer(200, "{\"success\":true}"));
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> client.get("/users/me")).getErrorCode());
        int closed;
        try (ServerSocket socket = new ServerSocket(0)) {
            closed = socket.getLocalPort();
        }
        FlowMatClient nowhere = client("http://127.0.0.1:" + closed);
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> nowhere.get("/users/me")).getErrorCode());
    }

    @Test
    void partnersAreReadInTheirProjectOnly() {
        answers.put("/partners/a", ok(partner("a", "p1", "Bakery", true)));
        answers.put("/partners/b", ok(partner("b", "p2", "Elsewhere", true)));
        answers.put("/partners/c", new Answer(404, "{\"success\":false}"));
        answers.put("/partners/d", new Answer(403, "{\"success\":false}"));
        answers.put("/partners/e", new Answer(503, "{\"success\":false}"));
        answers.put("/partners?projectId=p1&includeInactive=true", ok("[" + partner("a", "p1", "Bakery", true) + "," + partner("m", "p1", "Mill", false) + "]"));
        HttpPartnerQuery partners = new HttpPartnerQuery(client);
        assertEquals(new PartnerView("a", "p1", "Bakery", true, true), partners.find("p1", "a").orElseThrow());
        assertTrue(partners.find("p1", "b").isEmpty());
        assertTrue(partners.find("p1", "c").isEmpty());
        assertTrue(partners.find("p1", "d").isEmpty());
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> partners.find("p1", "e")).getErrorCode());
        assertEquals(2, partners.list("p1").size());
        assertEquals(2, partners.list("p1").size());
        assertEquals(1, asked.stream().filter("/partners?projectId=p1&includeInactive=true"::equals).count());
    }

    @Test
    void itemsAreReadOnceWithTheirUnits() {
        answers.put("/units?includeInactive=true", ok("[{\"unitId\":\"u1\",\"unitCode\":\"EA\"}]"));
        answers.put("/items?projectId=p1", ok("[{\"itemId\":\"i1\",\"projectId\":\"p1\",\"itemCode\":\"BREAD\",\"itemName\":\"Bread\","
            + "\"unitId\":\"u1\"},{\"itemId\":\"i2\",\"projectId\":\"p1\",\"itemCode\":\"CAKE\",\"itemName\":\"Cake\",\"unitId\":null}]"));
        HttpItemQuery items = new HttpItemQuery(client);
        assertTrue(items.findAll("p1", List.of()).isEmpty());
        assertTrue(asked.isEmpty());
        assertEquals(new ItemView("i1", "p1", "BREAD", "Bread", "EA"), items.find("p1", "i1").orElseThrow());
        assertTrue(items.find("p1", "deleted").isEmpty());
        assertEquals(Map.of("i2", new ItemView("i2", "p1", "CAKE", "Cake", null)), items.findAll("p1", List.of("i2", "deleted")));
        assertEquals(List.of("/units?includeInactive=true", "/items?projectId=p1"), asked);

        // Names of deleted ones are asked for apart, once for the request; an older FlowMat knows no such path.
        answers.put("/items/lookup?projectId=p1&itemIds=gone%2Cold", ok("[{\"itemId\":\"old\",\"itemCode\":\"PIE\",\"itemName\":\"Pie\",\"deleted\":true}]"));
        for (int i = 0; i < 2; i++) {
            assertEquals(Map.of("i1", new ItemView("i1", "p1", "BREAD", "Bread", "EA"), "old", new ItemView("old", "p1", "PIE", "Pie", null)),
                items.names("p1", List.of("old", "i1", "gone", "old")));
        }
        assertEquals(3, asked.size());
        assertEquals(Map.of("i2", new ItemView("i2", "p1", "CAKE", "Cake", null)), items.names("p1", List.of("i2")));
        answers.put("/items/lookup?projectId=p1&itemIds=x", new Answer(404, "{\"success\":false}"));
        assertTrue(items.names("p1", List.of("x")).isEmpty());
        answers.put("/items/lookup?projectId=p1&itemIds=y", new Answer(500, "{\"success\":false}"));
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> items.names("p1", List.of("y"))).getErrorCode());
        answers.put("/items?projectId=p2", new Answer(500, "{\"success\":false}"));
        assertEquals(ErrorCode.BAD_GATEWAY, refusal(() -> items.find("p2", "i1")).getErrorCode());
    }

    @Test
    void salesOrdersAreReadInTheirProjectOnly() {
        answers.put("/sales-orders/s1", ok("{\"salesOrderId\":\"s1\",\"projectId\":\"p1\",\"orderNumber\":\"SO-0001\","
            + "\"status\":\"confirmed\",\"partnerId\":\"a\",\"lines\":[]}"));
        answers.put("/sales-orders/s2", ok("{\"salesOrderId\":\"s2\",\"projectId\":\"p2\",\"orderNumber\":\"SO-0009\","
            + "\"status\":\"quote\",\"partnerId\":\"b\"}"));
        answers.put("/sales-orders/s3", new Answer(404, "{\"success\":false}"));
        answers.put("/sales-orders/s4", new Answer(401, "{\"success\":false}"));
        HttpSalesOrderQuery orders = new HttpSalesOrderQuery(client);
        assertEquals("confirmed", orders.find("p1", "s1").orElseThrow().status());
        assertTrue(orders.find("p1", "s2").isEmpty());
        assertTrue(orders.find("p1", "s3").isEmpty());
        assertEquals(ErrorCode.UNAUTHORIZED, refusal(() -> orders.find("p1", "s4")).getErrorCode());
    }

    @Test
    void onlyActiveMembersCount() {
        answers.put("/project-members?projectId=p1", ok("[{\"userId\":\"kim\",\"projectRole\":\"editor\",\"memberStatus\":\"removed\"},"
            + "{\"userId\":\"lee\",\"projectRole\":\"OWNER\",\"memberStatus\":\"active\"},"
            + "{\"userId\":\"park\",\"userName\":\"Park\",\"projectRole\":\"viewer\",\"memberStatus\":\"active\"}]"));
        assertEquals(List.of(new MemberView("lee", null, "owner"), new MemberView("park", "Park", "viewer")), access(CrmMaster.ERP).members("p1"));
        assertEquals(ErrorCode.FORBIDDEN, refusal(() -> access(CrmMaster.ERP).requireProjectWriteAccess("p1")).getErrorCode());
    }

    @Test
    void theCallersProjectsAreListed() {
        answers.put("/projects", ok("[{\"projectId\":\"p1\",\"projectName\":\"Plant\",\"projectStatus\":\"active\"}]"));
        assertEquals(List.of(new ProjectView("p1", "Plant")), access(CrmMaster.ERP).projects());
    }

    private HttpProjectAccess access(String master) {
        return new HttpProjectAccess(client, new FlowMatCurrentUser(client), new CrmMaster(master));
    }

    private FlowMatClient client(String baseUrl) {
        return new FlowMatClient(RestClient.builder(), mapper, baseUrl, Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    private static void signIn(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static String partner(String id, String project, String name, boolean customer) {
        return "{\"partnerId\":\"" + id + "\",\"projectId\":\"" + project + "\",\"partnerName\":\"" + name + "\",\"customer\":" + customer
            + ",\"supplier\":false,\"active\":true}";
    }

    private static Answer ok(String data) {
        return new Answer(200, "{\"success\":true,\"data\":" + data + ",\"message\":null}");
    }

    private static BusinessException refusal(Runnable call) {
        return assertThrows(BusinessException.class, call::run);
    }

    private void answer(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().toString();
        asked.add(path);
        String token = exchange.getRequestHeaders().getFirst("Authorization");
        if (token != null) {
            tokens.add(token);
        }
        Answer answer = answers.getOrDefault(path, new Answer(404, "{\"success\":false,\"message\":\"Resource not found.\"}"));
        byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(answer.status(), body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
