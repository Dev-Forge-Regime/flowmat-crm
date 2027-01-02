package org.myweb.flowmat.crm.access;

/** An active member of a project: owner, editor or viewer. userName is null while FlowMat's member list does not say it. */
public record MemberView(String userId, String userName, String role) {
}
