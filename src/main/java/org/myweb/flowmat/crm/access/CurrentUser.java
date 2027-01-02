package org.myweb.flowmat.crm.access;

/**
 * Who is signed in. This service has no sign-in of its own: FlowMat answers today ({@code FlowMatCurrentUser}), and an implementation
 * that checks an OIDC token can take its place without changing what uses this (docs/adr/ADR-003 decision 4).
 */
public interface CurrentUser {

    /** The signed-in user's id; refuses with 401 when no one is. */
    String requireId();
}
