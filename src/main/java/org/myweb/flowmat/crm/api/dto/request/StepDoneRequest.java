package org.myweb.flowmat.crm.api.dto.request;

/**
 * Finishing a next step; the body may be left out.
 *
 * @param followUp what came of it, logged in the same go with the partner and opportunity of the finished step (those it names are
 *                 not read); null to log nothing
 */
public record StepDoneRequest(CrmActivityRequest followUp) {
}
