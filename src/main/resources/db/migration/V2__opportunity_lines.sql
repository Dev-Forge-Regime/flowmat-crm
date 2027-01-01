-- V2: what has changed in FlowMat's CRM tables since V152: its V169 (lines and a probability, FlowMat ADR-060 decision 8) and the
-- opportunity half of its V190 (the page index, FlowMat ADR-103). A line's item is FlowMat's, kept by id with no foreign key.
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

CREATE INDEX idx_opportunity_page ON opportunity (project_id, created_at, opportunity_id);
