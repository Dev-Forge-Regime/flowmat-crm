package org.myweb.flowmat.crm.application;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Which contacts were merged into which (V7). */
@Component
@RequiredArgsConstructor
class ContactMerges {
    private final JdbcClient jdbc;

    /** By the id of each merged contact of the project, the one it went into. */
    Map<String, String> of(String project) {
        Map<String, String> into = new HashMap<>();
        jdbc.sql("select merged_id, kept_id from crm_contact_merge where project_id = :project").param("project", project)
            .query(row -> {
                into.put(row.getString("merged_id"), row.getString("kept_id"));
            });
        return into;
    }

    /** Refuses a contact that is another one now. Asked with its row locked, or it could be merged right after. */
    void requireNotMerged(String contactId) {
        jdbc.sql("""
                select m.contact_name as merged, k.contact_name as kept from crm_contact_merge g join crm_contact m on m.contact_id = g.merged_id
                    join crm_contact k on k.contact_id = g.kept_id where g.merged_id = :id
                """).param("id", contactId).query((row, at) -> row.getString("merged") + " was merged into " + row.getString("kept") + "; use that one.")
            .optional().ifPresent(message -> {
                throw new BusinessException(ErrorCode.CONFLICT, message);
            });
    }

    boolean hasTakenIn(String contactId) {
        return jdbc.sql("select exists (select 1 from crm_contact_merge where kept_id = :id)").param("id", contactId).query(Boolean.class).single();
    }
}
