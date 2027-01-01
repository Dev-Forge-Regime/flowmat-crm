package org.myweb.flowmat.crm.flowmat;

/**
 * Who is signed in and what they may do in a FlowMat project. FlowMat owns users, projects and members; this service keeps
 * only their ids (docs/adr/ADR-001-extract-crm-from-flowmat.md decision 3). Each check refuses with the error FlowMat's API
 * returns: 401 when no one is signed in, 404 for a missing project, 403 for too low a role; 502 when FlowMat does not answer.
 */
public interface ProjectAccess {

    /** The signed-in user's id. */
    String requireCurrentUserId();

    /** The project's owner or an active member of any role. */
    void requireProjectReadAccess(String projectId);

    /** The project's owner or an active editor. */
    void requireProjectWriteAccess(String projectId);
}
