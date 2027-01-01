-- V169: what a deal is for and how likely it is (docs/architecture/adr/ADR-060-crm-lite.md decision 8, CRM-1). Its lines are
-- items of the project, kept by id with no foreign key like the partner (ADR-049 decision 1), in the same precision as quote lines
-- (ADR-053 decision 3), so writing a quote can copy them. The probability is a whole percent.
ALTER TABLE opportunity ADD COLUMN probability integer CHECK (probability IS NULL OR probability BETWEEN 0 AND 100);

CREATE TABLE opportunity_line (
    line_id varchar(50) PRIMARY KEY,
    opportunity_id varchar(50) NOT NULL REFERENCES opportunity(opportunity_id),
    line_no integer NOT NULL CHECK (line_no > 0),
    item_id varchar(50) NOT NULL,
    quantity numeric(14,4) NOT NULL CHECK (quantity > 0),
    unit_price numeric(14,4) NOT NULL CHECK (unit_price >= 0),
    CONSTRAINT uq_opportunity_line_no UNIQUE (opportunity_id, line_no)
);
