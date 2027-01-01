-- V6: which record a screen's request made, so the same request sent again answers that record and makes no second one (FlowMat ADR-079
-- decision 9). A person sends again when the connection broke before the answer came. A table of its own: the records it points at stay
-- as FlowMat has them. content is a SHA-256 of the request without its id. Not copied by docs/migration.md.
CREATE TABLE create_request (
    project_id varchar(50) NOT NULL,
    request_id varchar(100) NOT NULL,
    kind varchar(20) NOT NULL CHECK (kind IN ('contact', 'activity', 'opportunity', 'customer')),
    content char(64) NOT NULL,
    made_id varchar(50) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_create_request PRIMARY KEY (project_id, request_id)
);
