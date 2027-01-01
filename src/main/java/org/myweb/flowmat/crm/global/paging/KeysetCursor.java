package org.myweb.flowmat.crm.global.paging;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;

/**
 * Where a page of a list ended (FlowMat ADR-103): the last row's time and id, for lists read
 * newest first by both. Rows added or changed between pages never repeat or shift the others. Opaque to clients.
 */
public record KeysetCursor(OffsetDateTime at, String id) {

    public static final int DEFAULT_LIMIT = 100;
    public static final int MAX_LIMIT = 500;
    private static final int MAX_YEAR = 9999;
    private static final int MAX_ID = 100;

    /** The rows of one page and the cursor of the next; no cursor at the end. */
    public record Page<T>(List<T> rows, String nextCursor) {
    }

    /** The page size asked for, or the default; refused outside 1 to 500. */
    public static int limit(Integer asked) {
        int size = asked == null ? DEFAULT_LIMIT : asked;
        if (size < 1 || size > MAX_LIMIT) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "limit must be between 1 and " + MAX_LIMIT + ".");
        }
        return size;
    }

    /** Null for the first page; refused when it is not one this server gave. */
    public static KeysetCursor decode(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(value.trim()), StandardCharsets.UTF_8);
            int bar = raw.indexOf('|');
            if (bar < 1 || bar == raw.length() - 1) {
                throw new IllegalArgumentException();
            }
            KeysetCursor cursor = new KeysetCursor(OffsetDateTime.parse(raw.substring(0, bar)), raw.substring(bar + 1));
            // What the database would refuse is refused here: a year it cannot hold, or a character no id has.
            if (cursor.at.getYear() < 1 || cursor.at.getYear() > MAX_YEAR || cursor.id.length() > MAX_ID
                || cursor.id.chars().anyMatch(one -> one < ' ' || one == '\uFFFD')) {
                throw new IllegalArgumentException();
            }
            return cursor;
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "The cursor is not valid; start from the first page.");
        }
    }

    public String encode() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((at + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    /** Cuts what was read with one row more than {@code size}, which only tells that there is a next page. */
    public static <T> Page<T> page(List<T> read, int size, Function<T, KeysetCursor> cursorOf) {
        if (read.size() <= size) {
            return new Page<>(read, null);
        }
        List<T> rows = List.copyOf(read.subList(0, size));
        return new Page<>(rows, cursorOf.apply(rows.get(size - 1)).encode());
    }
}
