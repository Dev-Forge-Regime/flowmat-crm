# FlowMat fixture

FlowMat's migrations of the CRM tables as they are on FlowMat's `dev` (`flowmat_backend/src/main/resources/db/migration`), copied
unchanged: `V152__crm.sql`, `V169__opportunity_lines.sql`, `V190__run_deal_page_indexes.sql`. `MigrationRehearsalTest` builds a
stand-in FlowMat database from them (with a minimal `project` table for their foreign keys, and a `production_run` for V190's other
index) and checks that this repository's migrations make the same tables, less the foreign keys to `project`.

FlowMat's `crm` is no longer changed; new tables and columns are made here only (README). A migration here that goes beyond FlowMat's
tables leaves the comparison to those FlowMat has.
