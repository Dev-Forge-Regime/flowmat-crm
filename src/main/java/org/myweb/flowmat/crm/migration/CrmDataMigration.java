package org.myweb.flowmat.crm.migration;

import java.io.PrintStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Copies the CRM's tables from one database to another and compares them (docs/migration.md). The source is only read, in a
 * read-only transaction. Writing is an upsert by primary key in one transaction, so running it again changes nothing and a
 * failure leaves the target as it was. Rows only the target has are never removed by a copy; they are reported. The one exception is
 * an opportunity's lines: when the source has the opportunity, its lines become the source's, as the opportunity itself does.
 *
 * <p>Modes: {@code copy} writes and then compares; {@code verify} only compares; {@code rollback} empties the target's CRM tables,
 * and refuses when the target holds a row the source does not (written after cutover) unless {@code --force} is given.
 *
 * <p>Exit status: 0 when the two agree (or the rollback ran), 1 when they do not, 2 for a wrong invocation or a refused run.
 */
public final class CrmDataMigration {
    private static final int BATCH = 500;

    public enum Mode { COPY, VERIFY, ROLLBACK }

    /** Where to read and write; passwords come from the environment, never from the command line. */
    public record Options(Mode mode, String sourceUrl, String sourceUser, String sourcePassword, String targetUrl, String targetUser,
                          String targetPassword, boolean force) {
    }

    /** One compared number. */
    public record Check(String table, String measure, String source, String target) {
        public boolean ok() {
            return Objects.equals(source, target);
        }
    }

    /** What a run did: rows written per table, replaced parts removed per table, the comparison, and rows only the target has. */
    public record Report(Map<String, Integer> written, Map<String, Integer> removed, List<Check> checks, Map<String, Long> onlyInTarget) {
        public boolean agrees() {
            return checks.stream().allMatch(Check::ok) && onlyInTarget.values().stream().allMatch(count -> count == 0);
        }
    }

    /** A run that must not go ahead; nothing was written. */
    public static class Refused extends RuntimeException {
        public Refused(String message) {
            super(message);
        }
    }

    private CrmDataMigration() {
    }

    public static void main(String[] args) {
        int status;
        try {
            Options options = parse(args, System.getenv());
            Report report = run(options, System.out);
            status = options.mode() == Mode.ROLLBACK || report.agrees() ? 0 : 1;
        } catch (Refused | IllegalArgumentException e) {
            System.err.println("refused: " + e.getMessage());
            status = 2;
        } catch (SQLException e) {
            System.err.println("failed: " + e.getMessage());
            status = 2;
        }
        System.exit(status);
    }

    static Options parse(String[] args, Map<String, String> env) {
        Map<String, String> named = new LinkedHashMap<>();
        Mode mode = null;
        boolean force = false;
        for (String arg : args) {
            if (arg.isBlank()) {
                continue;
            }
            if (arg.equals("--force")) {
                force = true;
            } else if (arg.startsWith("--") && arg.contains("=")) {
                named.put(arg.substring(2, arg.indexOf('=')), arg.substring(arg.indexOf('=') + 1));
            } else if (mode == null) {
                mode = Mode.valueOf(arg.toUpperCase(java.util.Locale.ROOT));
            } else {
                throw new IllegalArgumentException("unexpected argument " + arg);
            }
        }
        if (mode == null) {
            throw new IllegalArgumentException("say copy, verify or rollback");
        }
        return new Options(mode, required(named, "source-url"), required(named, "source-user"),
            env.getOrDefault("CRM_MIGRATION_SOURCE_PASSWORD", ""), required(named, "target-url"), required(named, "target-user"),
            env.getOrDefault("CRM_MIGRATION_TARGET_PASSWORD", ""), force);
    }

    private static String required(Map<String, String> named, String name) {
        String value = named.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("--" + name + "= is required");
        }
        return value;
    }

    public static Report run(Options options, PrintStream out) throws SQLException {
        if (normalized(options.sourceUrl()).equals(normalized(options.targetUrl()))) {
            throw new Refused("the source and the target are the same database");
        }
        try (Connection source = DriverManager.getConnection(options.sourceUrl(), options.sourceUser(), options.sourcePassword());
             Connection target = DriverManager.getConnection(options.targetUrl(), options.targetUser(), options.targetPassword())) {
            prepare(source, true);
            prepare(target, false);
            for (Connection connection : List.of(source, target)) {
                for (CrmTables.Table table : CrmTables.ALL) {
                    if (!exists(connection, table.name())) {
                        throw new Refused((connection == source ? "the source" : "the target") + " has no table " + table.name());
                    }
                }
            }
            Map<String, Integer> written = new LinkedHashMap<>();
            Map<String, Integer> removed = new LinkedHashMap<>();
            if (options.mode() == Mode.ROLLBACK) {
                rollback(source, target, options.force(), out);
                target.commit();
            } else if (options.mode() == Mode.COPY) {
                try {
                    for (CrmTables.Table table : CrmTables.ALL) {
                        if (table.owner() != null) {
                            removed.put(table.name(), removeReplacedParts(source, target, table));
                        }
                        written.put(table.name(), copy(source, target, table));
                    }
                    target.commit();
                } catch (SQLException | RuntimeException e) {
                    target.rollback();
                    throw e;
                }
            }
            Report report = new Report(written, removed, compare(source, target), onlyInTarget(source, target));
            source.commit();
            target.commit();
            print(options.mode(), report, out);
            return report;
        }
    }

    private static String normalized(String url) {
        return url.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("/+$", "");
    }

    private static void prepare(Connection connection, boolean readOnly) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // Text forms of times and amounts are compared across the two databases, so both use the same zone.
            statement.execute("set time zone 'UTC'");
            if (readOnly) {
                // The source is FlowMat's: every transaction on this connection refuses to write.
                statement.execute("set session characteristics as transaction read only");
            }
        }
        connection.setReadOnly(readOnly);
        connection.setAutoCommit(false);
    }

    private static boolean exists(Connection connection, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("select to_regclass(?) is not null")) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getBoolean(1);
            }
        }
    }

    /** Removes the target's parts that the source no longer has, of owners the source does have. Returns how many. */
    private static int removeReplacedParts(Connection source, Connection target, CrmTables.Table table) throws SQLException {
        Set<String> parts = keys(source, table.key(), table.name());
        Set<String> owners = keys(source, table.owner(), CrmTables.OPPORTUNITY.name());
        int removed = 0;
        try (Statement read = target.createStatement();
             ResultSet rows = read.executeQuery("select " + table.key() + ", " + table.owner() + " from " + table.name());
             PreparedStatement delete = target.prepareStatement("delete from " + table.name() + " where " + table.key() + " = ?")) {
            while (rows.next()) {
                if (!parts.contains(rows.getString(1)) && owners.contains(rows.getString(2))) {
                    delete.setString(1, rows.getString(1));
                    delete.addBatch();
                    removed++;
                }
            }
            delete.executeBatch();
        }
        return removed;
    }

    private static Set<String> keys(Connection connection, String column, String table) throws SQLException {
        Set<String> found = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("select " + column + " from " + table)) {
            while (rows.next()) {
                found.add(rows.getString(1));
            }
        }
        return found;
    }

    /** Upserts every source row; a row already the same is left alone. Returns how many rows were inserted or changed. */
    static int copy(Connection source, Connection target, CrmTables.Table table) throws SQLException {
        List<String> columns = table.columns();
        String placeholders = columns.stream().map(column -> "?").collect(Collectors.joining(", "));
        String updates = columns.stream().filter(column -> !column.equals(table.key()))
            .map(column -> column + " = excluded." + column).collect(Collectors.joining(", "));
        String current = columns.stream().map(column -> "t." + column).collect(Collectors.joining(", "));
        String incoming = columns.stream().map(column -> "excluded." + column).collect(Collectors.joining(", "));
        String upsert = "insert into " + table.name() + " as t (" + table.columnList() + ") values (" + placeholders + ") on conflict ("
            + table.key() + ") do update set " + updates + " where (" + current + ") is distinct from (" + incoming + ")";
        int written = 0;
        try (Statement read = source.createStatement();
             PreparedStatement write = target.prepareStatement(upsert)) {
            read.setFetchSize(BATCH);
            try (ResultSet rows = read.executeQuery("select " + table.columnList() + " from " + table.name() + " order by " + table.key())) {
                int[] types = new int[columns.size()];
                String[] typeNames = new String[columns.size()];
                for (int i = 0; i < columns.size(); i++) {
                    types[i] = rows.getMetaData().getColumnType(i + 1);
                    typeNames[i] = rows.getMetaData().getColumnTypeName(i + 1);
                }
                int pending = 0;
                while (rows.next()) {
                    for (int i = 0; i < columns.size(); i++) {
                        write.setObject(i + 1, value(rows, i + 1, types[i], typeNames[i]));
                    }
                    write.addBatch();
                    if (++pending == BATCH) {
                        written += sum(write.executeBatch());
                        pending = 0;
                    }
                }
                if (pending > 0) {
                    written += sum(write.executeBatch());
                }
            }
        }
        return written;
    }

    private static Object value(ResultSet rows, int index, int type, String typeName) throws SQLException {
        if ("timestamptz".equalsIgnoreCase(typeName)) {
            return rows.getObject(index, OffsetDateTime.class);
        }
        return switch (type) {
            case Types.DATE -> rows.getObject(index, LocalDate.class);
            case Types.NUMERIC, Types.DECIMAL -> rows.getObject(index, BigDecimal.class);
            default -> rows.getObject(index);
        };
    }

    private static int sum(int[] counts) {
        int total = 0;
        for (int count : counts) {
            total += count == Statement.SUCCESS_NO_INFO ? 1 : Math.max(count, 0);
        }
        return total;
    }

    /** Each measure on both sides, plus a checksum over every column of every row. */
    static List<Check> compare(Connection source, Connection target) throws SQLException {
        List<Check> checks = new ArrayList<>();
        for (CrmTables.Table table : CrmTables.ALL) {
            List<String> expressions = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (CrmTables.Measure measure : table.measures()) {
                labels.add(measure.label());
                expressions.add("(" + measure.expression() + ")::text");
            }
            String row = table.columns().stream().map(column -> "coalesce(" + column + "::text, '\\N')")
                .collect(Collectors.joining(" || '|' || "));
            labels.add("checksum");
            expressions.add("md5(coalesce(string_agg(" + row + ", E'\\n' order by " + table.key() + "), ''))");
            String sql = "select " + String.join(", ", expressions) + " from " + table.name();
            List<String> left = measures(source, sql, labels.size());
            List<String> right = measures(target, sql, labels.size());
            for (int i = 0; i < labels.size(); i++) {
                checks.add(new Check(table.name(), labels.get(i), left.get(i), right.get(i)));
            }
        }
        return checks;
    }

    private static List<String> measures(Connection connection, String sql, int size) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            List<String> values = new ArrayList<>();
            for (int i = 1; i <= size; i++) {
                values.add(rows.getString(i));
            }
            return values;
        }
    }

    /** Rows whose key only the target has: written there after cutover, or left from another source. */
    static Map<String, Long> onlyInTarget(Connection source, Connection target) throws SQLException {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (CrmTables.Table table : CrmTables.ALL) {
            Set<String> extra = keys(target, table.key(), table.name());
            extra.removeAll(keys(source, table.key(), table.name()));
            counts.put(table.name(), (long) extra.size());
        }
        return counts;
    }

    private static void rollback(Connection source, Connection target, boolean force, PrintStream out) throws SQLException {
        Map<String, Long> extra = onlyInTarget(source, target);
        long total = extra.values().stream().mapToLong(Long::longValue).sum();
        if (total > 0 && !force) {
            throw new Refused("the target has " + total + " row(s) the source does not " + extra
                + "; they were written after cutover. Copy them back first (docs/migration.md §5), or add --force to drop them");
        }
        List<CrmTables.Table> children = new ArrayList<>(CrmTables.ALL);
        java.util.Collections.reverse(children);
        try (Statement statement = target.createStatement()) {
            for (CrmTables.Table table : children) {
                int removed = statement.executeUpdate("delete from " + table.name());
                out.println("rollback: removed " + removed + " row(s) from " + table.name());
            }
        }
    }

    private static void print(Mode mode, Report report, PrintStream out) {
        report.written().forEach((table, count) -> out.println("copy: " + table + " inserted or changed " + count + " row(s)"));
        report.removed().forEach((table, count) -> out.println("copy: " + table + " removed " + count + " replaced row(s)"));
        out.printf("%-16s %-22s %-34s %-34s %s%n", "table", "measure", "source", "target", "ok");
        for (Check check : report.checks()) {
            out.printf("%-16s %-22s %-34s %-34s %s%n", check.table(), check.measure(), check.source(), check.target(),
                check.ok() ? "yes" : "NO");
        }
        report.onlyInTarget().forEach((table, count) -> out.println("only in target: " + table + " " + count));
        if (mode != Mode.ROLLBACK) {
            out.println(report.agrees() ? "result: the two databases agree" : "result: the two databases DO NOT agree");
        }
    }
}
