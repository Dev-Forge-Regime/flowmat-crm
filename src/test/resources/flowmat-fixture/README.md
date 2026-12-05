# FlowMat fixture

`V152__crm.sql` is FlowMat's migration as it is on FlowMat's `main` (`flowmat_backend/src/main/resources/db/migration/V152__crm.sql`),
copied unchanged. `MigrationRehearsalTest` builds a stand-in FlowMat database from it (with a minimal `project` table for its
foreign key) and checks that this repository's `V1__crm.sql` makes the same tables, less that foreign key.
If FlowMat adds a migration that changes a CRM table, copy it here and add the same change to a new migration in this repository.
