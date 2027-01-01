-- V3: customers kept here when there is no ERP (docs/adr/ADR-003-standalone.md, FlowMat ADR-081 decision 3): a name, a business number
-- and how to reach them, no more. Contacts, activities and opportunities keep customer_id as their partner_id, with no foreign key,
-- as with an ERP that id is the ERP's. Not one of FlowMat's tables, so docs/migration.md does not copy it.
CREATE TABLE crm_customer (
    customer_id varchar(50) PRIMARY KEY,
    project_id varchar(50) NOT NULL,
    customer_name varchar(100) NOT NULL,
    -- Ten digits that pass the check digit; branches of one company may share it.
    business_number varchar(10) CHECK (business_number IS NULL OR business_number ~ '^[0-9]{10}$'),
    phone varchar(30),
    email varchar(100),
    active boolean NOT NULL,
    version bigint NOT NULL,
    created_by varchar(50) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by varchar(50),
    updated_at timestamptz
);
CREATE UNIQUE INDEX uq_crm_customer_name ON crm_customer(project_id, lower(customer_name));
