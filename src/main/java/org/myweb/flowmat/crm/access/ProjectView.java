package org.myweb.flowmat.crm.access;

/** A project the signed-in user may open. */
public record ProjectView(String projectId, String projectName) {
}
