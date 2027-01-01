package org.myweb.flowmat.crm.access;

/** An active member of a project: owner, editor or viewer. FlowMat's member list has no names. */
public record MemberView(String userId, String role) {
}
