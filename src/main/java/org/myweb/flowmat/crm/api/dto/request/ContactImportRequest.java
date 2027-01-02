package org.myweb.flowmat.crm.api.dto.request;

import java.util.List;

/** @param dryRun true only says what would happen */
public record ContactImportRequest(String projectId, List<Row> rows, boolean dryRun) {

    /** One contact; its partner by name, in any case. */
    public record Row(String partnerName, String contactName, String jobTitle, String phone, String email, String note) {
    }
}
