-- Pages of a workflow's production runs and of a project's opportunities, newest first by (created_at, id)
-- (docs/architecture/adr/ADR-103-list-paging.md).
CREATE INDEX idx_production_run_page ON production_run (workflow_id, created_at, production_run_id);
CREATE INDEX idx_opportunity_page ON opportunity (project_id, created_at, opportunity_id);
