package org.myweb.flowmat.crm.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.myweb.flowmat.crm.migration.CrmDataMigration.Mode;
import org.myweb.flowmat.crm.migration.CrmDataMigration.Options;
import org.myweb.flowmat.crm.migration.CrmDataMigration.Report;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A rehearsal of moving the CRM's rows out of FlowMat (docs/migration.md), on two throwaway databases: one built from FlowMat's
 * own migrations of the CRM tables as the source, one built by this repository's Flyway migrations as the target. Never FlowMat's real databases.
 */
class MigrationRehearsalTest {
    private static final PostgreSQLContainer FLOWMAT = new PostgreSQLContainer("postgres:16-alpine");
    private static final PostgreSQLContainer CRM = new PostgreSQLContainer("postgres:16-alpine");
    private static final List<String> TABLES = List.of("crm_contact", "opportunity", "opportunity_line", "crm_activity");
    private static final OffsetDateTime T0 = OffsetDateTime.of(2026, 11, 30, 9, 15, 30, 123_456_000, ZoneOffset.ofHours(9));

    @BeforeAll
    static void start() throws Exception {
        FLOWMAT.start();
        CRM.start();
        try (Connection source = connect(FLOWMAT); Statement statement = source.createStatement()) {
            statement.execute("create table project (project_id varchar(50) primary key, project_name varchar(100) not null)");
            // V190 also indexes the runs.
            statement.execute("create table production_run (production_run_id varchar(50), workflow_id varchar(50), created_at timestamptz)");
            for (String migration : List.of("V152__crm.sql", "V169__opportunity_lines.sql", "V190__run_deal_page_indexes.sql")) {
                statement.execute(fixture(migration));
            }
        }
        Flyway.configure().dataSource(CRM.getJdbcUrl(), CRM.getUsername(), CRM.getPassword()).locations("classpath:db/migration")
            .load().migrate();
    }

    @AfterAll
    static void stop() {
        CRM.stop();
        FLOWMAT.stop();
    }

    @BeforeEach
    void seed() throws SQLException {
        for (PostgreSQLContainer db : List.of(CRM, FLOWMAT)) {
            try (Connection connection = connect(db); Statement statement = connection.createStatement()) {
                statement.execute("delete from crm_activity; delete from opportunity_line; delete from opportunity; delete from crm_contact");
                if (db == FLOWMAT) {
                    statement.execute("delete from project");
                }
            }
        }
        try (Connection source = connect(FLOWMAT)) {
            insert(source, "insert into project values (?, ?)", "prj-a", "공장 A");
            insert(source, "insert into project values (?, ?)", "prj-b", "Plant B");
            // More rows than one write batch (500), so batching is rehearsed too.
            for (int i = 0; i < 700; i++) {
                String project = i % 3 == 0 ? "prj-b" : "prj-a";
                insert(source, "insert into crm_contact values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)", "c-" + i, project, "partner-" + (i % 40),
                    i % 7 == 0 ? "김민지 " + i : "Contact " + i, i % 2 == 0 ? "구매 담당" : null, i % 5 == 0 ? null : "010-0000-" + (1000 + i),
                    i % 4 == 0 ? null : "c" + i + "@example.test", i % 9 == 0 ? "메모, \"따옴표\" | 줄\n바꿈" : null, i % 6 != 0, (long) (i % 4),
                    "user-1", T0.plusMinutes(i), i % 4 == 0 ? null : "user-2", i % 4 == 0 ? null : T0.plusDays(1).plusMinutes(i));
            }
            String[] stages = {"lead", "qualified", "proposal", "won", "lost"};
            for (int i = 0; i < 120; i++) {
                String stage = stages[i % stages.length];
                String project = i % 2 == 0 ? "prj-a" : "prj-b";
                insert(source, "insert into opportunity values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", "o-" + i, project,
                    String.format("OPP-%04d", i + 1), "partner-" + (i % 40), "기회 " + i, stage,
                    i % 5 == 1 ? null : new BigDecimal(1_000_000L + i * 12_345L), i % 3 == 0 ? null : LocalDate.of(2027, 1 + i % 12, 1 + i % 28),
                    "user-1", "lost".equals(stage) ? "가격" : null, i % 4 == 2 ? "so-" + i : null, null, (long) (i % 3), "user-1",
                    T0.plusHours(i), null, null, i % 4 == 0 ? null : i % 101);
                for (int line = 1; line <= i % 6; line++) {
                    insert(source, "insert into opportunity_line values (?,?,?,?,?,?)", "l-" + i + "-" + line, "o-" + i, line, "item-" + line,
                        new BigDecimal("2.5"), new BigDecimal("1000.1234"));
                }
            }
            String[] kinds = {"call", "meeting", "email", "visit", "note"};
            for (int i = 0; i < 900; i++) {
                String project = i % 3 == 0 ? "prj-b" : "prj-a";
                boolean withNext = i % 3 == 1;
                insert(source, "insert into crm_activity values (?,?,?,?,?,?,?,?,?,?,?,?,?)", "a-" + i, project, "partner-" + (i % 40),
                    i % 2 == 0 ? "c-" + (i % 700) : null, i % 5 == 0 ? "o-" + (i % 120) : null, kinds[i % kinds.length],
                    LocalDate.of(2026, 11, 1 + i % 28), "요약 " + i, withNext ? "견적 보내기" : null, withNext && i % 2 == 0 ? LocalDate.of(2026, 12, 10) : null,
                    withNext && i % 4 == 1 ? T0.plusDays(2) : null, "user-" + (i % 3), T0.plusSeconds(i));
            }
        }
    }

    @Test
    void theTargetSchemaIsFlowMatsLessItsForeignKeyToProject() throws SQLException {
        for (String table : TABLES) {
            // Less what this service has added since (V5, V8): four columns, with their checks.
            assertEquals(columns(FLOWMAT, table), columns(CRM, table).stream().filter(one -> !one.startsWith("lost_category ") && !one.startsWith("repeat_")).toList(), table);
            assertEquals(checks(FLOWMAT, table), checks(CRM, table).stream().filter(one -> !one.contains("lost_category") && !one.contains("repeat_")).toList(), table);
            assertEquals(indexes(FLOWMAT, table), indexes(CRM, table), table);
        }
        assertEquals(List.of("crm_activity -> crm_contact", "crm_activity -> opportunity", "crm_activity -> project",
            "crm_contact -> project", "opportunity -> project", "opportunity_line -> opportunity"), foreignKeys(FLOWMAT));
        assertEquals(List.of("crm_activity -> crm_contact", "crm_activity -> opportunity", "crm_contact_merge -> crm_contact",
            "crm_contact_merge -> crm_contact", "crm_customer_merge -> crm_customer", "crm_customer_merge -> crm_customer", "opportunity_change -> opportunity",
            "opportunity_line -> opportunity"), foreignKeys(CRM));
    }

    @Test
    void aCopyAgreesRunsAgainWithoutChangeAndOnlyReadsTheSource() throws SQLException {
        String sourceBefore = checksum(FLOWMAT);
        Report before = run(Mode.VERIFY);
        assertFalse(before.agrees());

        Report copied = run(Mode.COPY);
        assertEquals(Map.of("crm_contact", 700, "opportunity", 120, "opportunity_line", 300, "crm_activity", 900), copied.written());
        assertTrue(copied.agrees(), copied.checks().toString());
        assertEquals(checksum(FLOWMAT), checksum(CRM));
        assertEquals(sourceBefore, checksum(FLOWMAT));
        assertTrue(copied.checks().stream().anyMatch(check -> check.measure().equals("sum(expected_amount)")
            && check.source().equals(check.target()) && !check.source().equals("0")));

        Report again = run(Mode.COPY);
        assertEquals(Map.of("crm_contact", 0, "opportunity", 0, "opportunity_line", 0, "crm_activity", 0), again.written());
        assertTrue(again.agrees());

        // FlowMat keeps serving until cutover: what changes there meanwhile is carried by the next run.
        try (Connection source = connect(FLOWMAT); Statement statement = source.createStatement()) {
            statement.execute("update crm_activity set next_step_done_at = now() where activity_id = 'a-7'");
            statement.execute("update opportunity set stage = 'won', version = version + 1 where opportunity_id = 'o-0'");
            statement.execute("insert into crm_contact values ('c-new','prj-a','partner-1','새 담당자',null,null,null,null,true,0,'user-1',now(),null,null)");
        }
        // FlowMat writes an opportunity's lines anew under new ids: here three lines become two, and another's are taken off.
        try (Connection source = connect(FLOWMAT); Statement statement = source.createStatement()) {
            statement.execute("delete from opportunity_line where opportunity_id in ('o-3', 'o-5')");
            statement.execute("insert into opportunity_line values ('l-new-1','o-3',1,'item-9',1,1), ('l-new-2','o-3',2,'item-1',3,0)");
        }
        Report caughtUp = run(Mode.COPY);
        assertEquals(Map.of("crm_contact", 1, "opportunity", 1, "opportunity_line", 2, "crm_activity", 1), caughtUp.written());
        assertEquals(Map.of("opportunity_line", 8), caughtUp.removed());
        assertTrue(caughtUp.agrees());
    }

    @Test
    void aRowWrittenOnlyInTheTargetIsReportedAndKeptFromRollbackUntilCopiedBack() throws SQLException {
        assertTrue(run(Mode.COPY).agrees());
        try (Connection target = connect(CRM); Statement statement = target.createStatement()) {
            statement.execute("insert into crm_activity values ('a-after','prj-a','partner-1',null,null,'call','2026-12-06','After cutover',"
                + "null,null,null,'user-1',now())");
            statement.execute("insert into opportunity (opportunity_id, project_id, opportunity_number, partner_id, title, stage, version, "
                + "created_by, created_at) values ('o-after','prj-a','OPP-9999','partner-1','After cutover','lead',0,'user-1',now())");
            statement.execute("insert into opportunity_line values ('l-after','o-after',1,'item-1',1,1)");
        }
        // Copying from FlowMat again does not take what only the target has, a new opportunity's lines included.
        assertEquals(Map.of("opportunity_line", 0), run(Mode.COPY).removed());
        assertEquals(1, run(Mode.VERIFY).onlyInTarget().get("opportunity_line"));
        Report verified = run(Mode.VERIFY);
        assertFalse(verified.agrees());
        assertEquals(1L, verified.onlyInTarget().get("crm_activity"));

        CrmDataMigration.Refused refused = assertThrows(CrmDataMigration.Refused.class, () -> run(Mode.ROLLBACK));
        assertTrue(refused.getMessage().contains("after cutover"));
        assertEquals(901, count(CRM, "crm_activity"));

        // Copy back to FlowMat (the same tool, the other way), then roll the target back.
        Report back = CrmDataMigration.run(options(Mode.COPY, CRM, FLOWMAT, false), quiet());
        assertEquals(1, back.written().get("crm_activity"));
        assertEquals(1, back.written().get("opportunity_line"));
        assertTrue(back.agrees());
        // The history this service keeps of its deals goes with them.
        try (Connection target = connect(CRM); Statement statement = target.createStatement()) {
            statement.execute("insert into opportunity_change values ('h-1','o-1','stage','lead','won','user-1',now())");
        }
        run(Mode.ROLLBACK);
        assertEquals(0, count(CRM, "opportunity_change"));
        for (String table : TABLES) {
            assertEquals(0, count(CRM, table), table);
        }
        assertEquals(901, count(FLOWMAT, "crm_activity"));
    }

    @Test
    void forceDropsTargetOnlyRows() throws SQLException {
        run(Mode.COPY);
        try (Connection target = connect(CRM); Statement statement = target.createStatement()) {
            statement.execute("insert into crm_contact values ('c-after','prj-a','partner-1','Later',null,null,null,null,true,0,'u',now(),null,null)");
        }
        CrmDataMigration.run(options(Mode.ROLLBACK, FLOWMAT, CRM, true), quiet());
        assertEquals(0, count(CRM, "crm_contact"));
    }

    @Test
    void aFailedCopyLeavesTheTargetAsItWas() throws SQLException {
        try (Connection source = connect(FLOWMAT); Statement statement = source.createStatement()) {
            // FlowMat would never hold this, but a copy must not leave half its rows behind when one is refused.
            statement.execute("alter table crm_contact drop constraint if exists crm_contact_contact_name_check");
            statement.execute("alter table crm_contact alter column contact_name type varchar(80)");
            statement.execute("update crm_contact set contact_name = repeat('x', 60) where contact_id = 'c-699'");
        }
        try {
            assertThrows(SQLException.class, () -> run(Mode.COPY));
            for (String table : TABLES) {
                assertEquals(0, count(CRM, table), table);
            }
        } finally {
            try (Connection source = connect(FLOWMAT); Statement statement = source.createStatement()) {
                statement.execute("update crm_contact set contact_name = 'Contact 699' where contact_id = 'c-699'");
                statement.execute("alter table crm_contact alter column contact_name type varchar(50)");
            }
        }
    }

    @Test
    void wrongRunsAreRefused() {
        assertThrows(CrmDataMigration.Refused.class, () -> CrmDataMigration.run(options(Mode.COPY, CRM, CRM, false), quiet()));
        assertThrows(IllegalArgumentException.class, () -> CrmDataMigration.parse(new String[] {"copy"}, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> CrmDataMigration.parse(new String[] {}, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> CrmDataMigration.parse(new String[] {"copy", "verify"}, Map.of()));
        Options parsed = CrmDataMigration.parse(new String[] {"verify", "--source-url=jdbc:postgresql://a/flowmat", "--source-user=ro",
            "--target-url=jdbc:postgresql://b/crm", "--target-user=crm", "--force"}, Map.of("CRM_MIGRATION_SOURCE_PASSWORD", "s"));
        assertEquals(Mode.VERIFY, parsed.mode());
        assertEquals("s", parsed.sourcePassword());
        assertEquals("", parsed.targetPassword());
        assertTrue(parsed.force());
    }

    @Test
    void aDatabaseWithoutTheTablesIsRefused() throws SQLException {
        try (Connection target = connect(CRM); Statement statement = target.createStatement()) {
            statement.execute("drop database if exists not_crm");
            statement.execute("create database not_crm");
        }
        String url = CRM.getJdbcUrl().replaceFirst("/" + CRM.getDatabaseName() + "(\\?|$)", "/not_crm$1");
        Options options = new Options(Mode.VERIFY, FLOWMAT.getJdbcUrl(), FLOWMAT.getUsername(), FLOWMAT.getPassword(), url,
            CRM.getUsername(), CRM.getPassword(), false);
        CrmDataMigration.Refused refused = assertThrows(CrmDataMigration.Refused.class, () -> CrmDataMigration.run(options, quiet()));
        assertEquals("the target has no table crm_contact", refused.getMessage());
    }

    private static Report run(Mode mode) throws SQLException {
        return CrmDataMigration.run(options(mode, FLOWMAT, CRM, false), quiet());
    }

    private static Options options(Mode mode, PostgreSQLContainer from, PostgreSQLContainer to, boolean force) {
        return new Options(mode, from.getJdbcUrl(), from.getUsername(), from.getPassword(), to.getJdbcUrl(), to.getUsername(),
            to.getPassword(), force);
    }

    private static PrintStream quiet() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }

    private static Connection connect(PostgreSQLContainer db) throws SQLException {
        return DriverManager.getConnection(db.getJdbcUrl(), db.getUsername(), db.getPassword());
    }

    private static void insert(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setObject(i + 1, values[i]);
            }
            statement.executeUpdate();
        }
    }

    private static int count(PostgreSQLContainer db, String table) throws SQLException {
        return Integer.parseInt(query(db, "select count(*) from " + table).get(0));
    }

    private static String checksum(PostgreSQLContainer db) throws SQLException {
        try (Connection connection = connect(db)) {
            connection.createStatement().execute("set time zone 'UTC'");
            return CrmDataMigration.compare(connection, connection).stream().map(CrmDataMigration.Check::source).toList().toString();
        }
    }

    private static List<String> columns(PostgreSQLContainer db, String table) throws SQLException {
        return query(db, "select column_name || ' ' || data_type || coalesce('(' || character_maximum_length || ')', '') "
            + "|| coalesce('(' || numeric_precision || ',' || numeric_scale || ')', '') || ' ' || is_nullable "
            + "from information_schema.columns where table_schema = 'public' and table_name = '" + table + "' order by ordinal_position");
    }

    private static List<String> checks(PostgreSQLContainer db, String table) throws SQLException {
        return query(db, "select pg_get_constraintdef(oid) from pg_constraint where conrelid = '" + table + "'::regclass "
            + "and contype in ('c', 'u', 'p') order by 1");
    }

    private static List<String> indexes(PostgreSQLContainer db, String table) throws SQLException {
        return query(db, "select indexdef from pg_indexes where schemaname = 'public' and tablename = '" + table + "' order by indexname");
    }

    private static List<String> foreignKeys(PostgreSQLContainer db) throws SQLException {
        return query(db, "select conrelid::regclass::text || ' -> ' || confrelid::regclass::text from pg_constraint where contype = 'f' "
            + "order by 1").stream().sorted().toList();
    }

    private static List<String> query(PostgreSQLContainer db, String sql) throws SQLException {
        try (Connection connection = connect(db); Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            List<String> values = new ArrayList<>();
            while (rows.next()) {
                values.add(rows.getString(1));
            }
            return values;
        }
    }

    private static String fixture(String name) throws IOException {
        try (var in = MigrationRehearsalTest.class.getResourceAsStream("/flowmat-fixture/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
