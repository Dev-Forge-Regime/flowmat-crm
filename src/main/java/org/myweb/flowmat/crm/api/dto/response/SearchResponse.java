package org.myweb.flowmat.crm.api.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * What one search found, a few of each kind.
 *
 * @param openDeals by partner id, the latest open deals of the partners and contacts found: what a call from one of them is likely about
 * @param more      the kinds that have more than is shown
 */
public record SearchResponse(List<Deal> deals, List<Contact> contacts, List<Partner> partners, List<Activity> activities,
                             Map<String, List<Deal>> openDeals, List<String> more) {

    public record Deal(String opportunityId, String opportunityNumber, String title, String stage, String partnerId, String partnerName) {
    }

    public record Contact(String contactId, String contactName, String jobTitle, String phone, String partnerId, String partnerName, boolean active) {
    }

    /** @param phone only of a customer kept here; an ERP's partners have none we know of */
    public record Partner(String partnerId, String partnerName, String phone, boolean active) {
    }

    public record Activity(String activityId, String kind, LocalDate happenedOn, String summary, String nextStep, String partnerName,
                           String contactName, String opportunityId, String opportunityNumber) {
    }
}
