-- Two contacts that are one person, made one. The merged one stays, switched off; this says into whom it went, what both looked like
-- before, and which activities moved, so that a wrong merge can be put right by hand. Only adds: crm_contact keeps FlowMat's shape.
CREATE TABLE crm_contact_merge (
    -- Once each, so nobody is merged twice.
    merged_id varchar(50) PRIMARY KEY REFERENCES crm_contact(contact_id) ON DELETE CASCADE,
    kept_id varchar(50) NOT NULL REFERENCES crm_contact(contact_id) ON DELETE CASCADE,
    project_id varchar(50) NOT NULL,
    merged_before jsonb NOT NULL,
    kept_before jsonb NOT NULL,
    activity_ids varchar(50)[] NOT NULL,
    merged_by varchar(50) NOT NULL,
    merged_at timestamptz NOT NULL,
    CONSTRAINT ck_crm_contact_merge_two CHECK (merged_id <> kept_id)
);
CREATE INDEX ix_crm_contact_merge_kept ON crm_contact_merge(kept_id);
CREATE INDEX ix_crm_contact_merge_project ON crm_contact_merge(project_id);

-- A merge is done once for each request id too.
ALTER TABLE create_request DROP CONSTRAINT create_request_kind_check;
ALTER TABLE create_request ADD CONSTRAINT create_request_kind_check CHECK (kind IN ('contact', 'activity', 'opportunity', 'customer', 'merge'));
