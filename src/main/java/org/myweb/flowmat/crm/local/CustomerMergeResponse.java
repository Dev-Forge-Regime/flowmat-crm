package org.myweb.flowmat.crm.local;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** What one merge did: both customers as they were before it, and what moved to the kept one. */
public record CustomerMergeResponse(String mergedId, Details merged, Details kept, List<Deal> deals, List<Contact> contacts,
                                    List<Activity> activities, String mergedBy, OffsetDateTime mergedAt) {

    public record Details(String customerName, String businessNumber, String phone, String email, boolean active) {
    }

    public record Deal(String opportunityId, String opportunityNumber, String title) {
    }

    public record Contact(String contactId, String contactName) {
    }

    public record Activity(String activityId, LocalDate happenedOn, String summary) {
    }
}
