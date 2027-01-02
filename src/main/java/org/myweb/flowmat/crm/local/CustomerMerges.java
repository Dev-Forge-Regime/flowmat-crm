package org.myweb.flowmat.crm.local;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Which customers were merged into which (V9). */
@Component
@RequiredArgsConstructor
class CustomerMerges {
    private final JdbcClient jdbc;

    /** By the id of each merged customer of the project, the one it went into; that one is never merged itself. */
    Map<String, String> of(String project) {
        Map<String, String> into = new HashMap<>();
        jdbc.sql("select merged_id, kept_id from crm_customer_merge where project_id = :project").param("project", project)
            .query(row -> {
                into.put(row.getString("merged_id"), row.getString("kept_id"));
            });
        return into;
    }

    /**
     * Keeps a customer from being merged away until the transaction ends, and refuses one that was. Whatever is then written to it is seen
     * by a merge that waited, and moved; whatever waited for a merge is refused. Before any contact, deal or activity is locked.
     */
    void hold(String customerId) {
        jdbc.sql("select 1 from crm_customer where customer_id = :id for share").param("id", customerId).query(Integer.class).optional();
        requireNotMerged(customerId);
    }

    /** Asked with its row locked, or it could be merged right after. */
    void requireNotMerged(String customerId) {
        jdbc.sql("""
                select m.customer_name as merged, k.customer_name as kept from crm_customer_merge g join crm_customer m on m.customer_id = g.merged_id
                    join crm_customer k on k.customer_id = g.kept_id where g.merged_id = :id
                """).param("id", customerId).query((row, at) -> message(row.getString("merged"), row.getString("kept")))
            .optional().ifPresent(message -> {
                throw new BusinessException(ErrorCode.CONFLICT, message);
            });
    }

    static String message(String merged, String kept) {
        return "The customer " + merged + " was merged into " + kept + "; use that one.";
    }

    boolean hasTakenIn(String customerId) {
        return jdbc.sql("select exists (select 1 from crm_customer_merge where kept_id = :id)").param("id", customerId).query(Boolean.class).single();
    }
}
