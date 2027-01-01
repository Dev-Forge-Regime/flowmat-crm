-- V1: CRM-lite's tables as they are in FlowMat after its V152 (FlowMat ADR-060), in a database of their own
-- (docs/adr/ADR-001-extract-crm-from-flowmat.md). FlowMat's users, projects, partners and sales orders stay in FlowMat: they are
-- kept here by id only, with no foreign key. In FlowMat, project_id referenced project(project_id); that is the one foreign key
-- that went, and FlowMat's API now answers whether a project exists and who may use it. Keys among CRM's own tables stay.
-- Contacts are personal data; they are switched off, not removed.
CREATE TABLE crm_contact (
    contact_id varchar(50) PRIMARY KEY,
    project_id varchar(50) NOT NULL,
    partner_id varchar(50) NOT NULL,
    contact_name varchar(50) NOT NULL,
    job_title varchar(50),
    phone varchar(30),
    email varchar(100),
    note varchar(500),
    active boolean NOT NULL,
    version bigint NOT NULL,
    created_by varchar(50) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by varchar(50),
    updated_at timestamptz
);
CREATE INDEX ix_crm_contact_partner ON crm_contact(project_id, partner_id);

CREATE TABLE opportunity (
    opportunity_id varchar(50) PRIMARY KEY,
    project_id varchar(50) NOT NULL,
    opportunity_number varchar(20) NOT NULL,
    partner_id varchar(50) NOT NULL,
    title varchar(100) NOT NULL,
    stage varchar(20) NOT NULL CHECK (stage IN ('lead', 'qualified', 'proposal', 'won', 'lost')),
    expected_amount numeric(18,0) CHECK (expected_amount IS NULL OR expected_amount >= 0),
    expected_close_on date,
    owner_id varchar(50),
    lost_reason varchar(500),
    sales_order_id varchar(50),
    note varchar(500),
    version bigint NOT NULL,
    created_by varchar(50) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by varchar(50),
    updated_at timestamptz,
    CONSTRAINT uq_opportunity_number UNIQUE (project_id, opportunity_number),
    CONSTRAINT ck_opportunity_lost CHECK (stage <> 'lost' OR lost_reason IS NOT NULL)
);
CREATE INDEX ix_opportunity_partner ON opportunity(project_id, partner_id);
CREATE UNIQUE INDEX uq_opportunity_sales_order ON opportunity(sales_order_id) WHERE sales_order_id IS NOT NULL;

CREATE TABLE crm_activity (
    activity_id varchar(50) PRIMARY KEY,
    project_id varchar(50) NOT NULL,
    partner_id varchar(50) NOT NULL,
    contact_id varchar(50) REFERENCES crm_contact(contact_id),
    opportunity_id varchar(50) REFERENCES opportunity(opportunity_id),
    kind varchar(20) NOT NULL CHECK (kind IN ('call', 'meeting', 'email', 'visit', 'note')),
    happened_on date NOT NULL,
    summary varchar(500) NOT NULL,
    next_step varchar(200),
    next_step_on date,
    next_step_done_at timestamptz,
    created_by varchar(50) NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT ck_crm_activity_next_step CHECK (next_step_on IS NULL OR next_step IS NOT NULL)
);
CREATE INDEX ix_crm_activity_partner ON crm_activity(project_id, partner_id, happened_on);
CREATE INDEX ix_crm_activity_follow_up ON crm_activity(project_id, next_step_on) WHERE next_step IS NOT NULL AND next_step_done_at IS NULL;
