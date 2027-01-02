package org.myweb.flowmat.crm.local;

/** How much points at a customer, open and closed and switched off alike: what a merge would move. */
public record CustomerHoldings(long deals, long contacts, long activities) {
}
