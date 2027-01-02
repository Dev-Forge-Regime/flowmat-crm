package org.myweb.flowmat.crm.api.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** What one merge did: both contacts as they were before it, and the activities that moved to the kept one. */
public record ContactMergeResponse(String mergedId, Details merged, Details kept, List<Moved> activities, String mergedBy, OffsetDateTime mergedAt) {

    public record Details(String contactName, String jobTitle, String phone, String email, String note, boolean active) {
    }

    public record Moved(String activityId, LocalDate happenedOn, String summary) {
    }
}
