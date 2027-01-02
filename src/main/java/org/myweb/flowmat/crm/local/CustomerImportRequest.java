package org.myweb.flowmat.crm.local;

import java.util.List;

/** @param dryRun true only says what would happen */
public record CustomerImportRequest(String projectId, List<Row> rows, boolean dryRun) {
    public record Row(String customerName, String businessNumber, String phone, String email) {
    }
}
