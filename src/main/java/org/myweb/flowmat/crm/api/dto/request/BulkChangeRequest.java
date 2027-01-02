package org.myweb.flowmat.crm.api.dto.request;

import java.time.LocalDate;
import java.util.List;

/**
 * One change to many deals, all or none.
 *
 * @param change          {@code owner} or {@code closeOn}
 * @param ownerId         a member of the project, with {@code owner}
 * @param expectedCloseOn with {@code closeOn}; null takes the date off
 */
public record BulkChangeRequest(String projectId, List<Deal> deals, String change, String ownerId, LocalDate expectedCloseOn) {

    public record Deal(String opportunityId, Long expectedVersion) {
    }
}
