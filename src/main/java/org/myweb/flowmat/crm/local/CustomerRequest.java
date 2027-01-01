package org.myweb.flowmat.crm.local;

/**
 * A customer, sent whole.
 *
 * @param projectId       only when adding
 * @param businessNumber  ten digits, with or without hyphens; empty when there is none
 * @param active          only when changing; a new customer is active
 * @param expectedVersion only when changing: the version the form loaded
 */
public record CustomerRequest(String projectId, String customerName, String businessNumber, String phone, String email, Boolean active,
                              Long expectedVersion) {
}
