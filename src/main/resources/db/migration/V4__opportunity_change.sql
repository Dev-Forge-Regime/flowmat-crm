-- V4: what changed on a deal (docs/benchmark.md, build order 4): its stage, amount, expected close and owner, one row a field a save.
-- Nothing is known of changes before this. Only ours: FlowMat has no such table, so docs/migration.md does not copy it. Rows go with
-- their deal when the migration tool empties this database; the service never deletes a deal.
CREATE TABLE opportunity_change (
    change_id varchar(50) PRIMARY KEY,
    opportunity_id varchar(50) NOT NULL REFERENCES opportunity(opportunity_id) ON DELETE CASCADE,
    field varchar(20) NOT NULL CHECK (field IN ('stage', 'amount', 'closeOn', 'owner')),
    old_value varchar(50),
    new_value varchar(50),
    changed_by varchar(50) NOT NULL,
    changed_at timestamptz NOT NULL
);
CREATE INDEX ix_opportunity_change ON opportunity_change(opportunity_id, changed_at);
