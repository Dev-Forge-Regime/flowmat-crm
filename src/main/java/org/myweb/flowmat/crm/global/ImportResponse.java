package org.myweb.flowmat.crm.global;

import java.util.List;

/**
 * What an import did, or would do. It is saved whole or not at all: one row with a problem keeps every row out. Rows that are here
 * already are skipped, so the same file sent again adds nothing.
 *
 * @param saved whether the new rows were written; false for a trial, and when a row has a problem
 */
public record ImportResponse(boolean saved, long created, long same, long problems, List<Row> rows) {
    public static final int MAX_ROWS = 1000;

    public enum Status { NEW, SAME, PROBLEM }

    /**
     * @param row     its place in the request, from 1
     * @param status  new, same (here already, or earlier in the file) or problem
     * @param message what is wrong, or worth a look on a new row; null otherwise
     */
    public record Row(int row, String status, String message) {
        public static Row of(int at, Status status, String message) {
            return new Row(at + 1, status.name().toLowerCase(java.util.Locale.ROOT), message);
        }
    }

    public static ImportResponse of(boolean dryRun, List<Row> rows) {
        long problems = count(rows, Status.PROBLEM);
        return new ImportResponse(!dryRun && problems == 0, count(rows, Status.NEW), count(rows, Status.SAME), problems, rows);
    }

    private static long count(List<Row> rows, Status status) {
        return rows.stream().filter(one -> one.status().equals(status.name().toLowerCase(java.util.Locale.ROOT))).count();
    }

    /** Refuses a file with no rows or too many. */
    public static void requireRows(List<?> rows) {
        if (rows == null || rows.isEmpty()) {
            throw Fields.bad("Send at least one row.");
        }
        if (rows.size() > MAX_ROWS) {
            throw Fields.bad("Send at most " + MAX_ROWS + " rows at a time.");
        }
    }
}
