package org.myweb.flowmat.crm.migration;

import java.util.List;

/** The tables the CRM owns, in the order their keys allow them to be written; the same columns in FlowMat and here. */
final class CrmTables {
    private CrmTables() {
    }

    record Table(String name, String key, List<String> columns, List<Measure> measures) {
        String columnList() {
            return String.join(", ", columns);
        }
    }

    /** A number both databases must agree on, as a SQL expression over the table. */
    record Measure(String label, String expression) {
    }

    static final Table CONTACT = new Table("crm_contact", "contact_id", List.of("contact_id", "project_id", "partner_id",
        "contact_name", "job_title", "phone", "email", "note", "active", "version", "created_by", "created_at", "updated_by",
        "updated_at"), List.of(
            new Measure("rows", "count(*)"),
            new Measure("active", "count(*) filter (where active)"),
            new Measure("sum(version)", "coalesce(sum(version), 0)")));

    static final Table OPPORTUNITY = new Table("opportunity", "opportunity_id", List.of("opportunity_id", "project_id",
        "opportunity_number", "partner_id", "title", "stage", "expected_amount", "expected_close_on", "owner_id", "lost_reason",
        "sales_order_id", "note", "version", "created_by", "created_at", "updated_by", "updated_at"), List.of(
            new Measure("rows", "count(*)"),
            new Measure("sum(expected_amount)", "coalesce(sum(expected_amount), 0)"),
            new Measure("won", "count(*) filter (where stage = 'won')"),
            new Measure("with quote", "count(sales_order_id)"),
            new Measure("sum(version)", "coalesce(sum(version), 0)")));

    static final Table ACTIVITY = new Table("crm_activity", "activity_id", List.of("activity_id", "project_id", "partner_id",
        "contact_id", "opportunity_id", "kind", "happened_on", "summary", "next_step", "next_step_on", "next_step_done_at",
        "created_by", "created_at"), List.of(
            new Measure("rows", "count(*)"),
            new Measure("open next steps", "count(*) filter (where next_step is not null and next_step_done_at is null)"),
            new Measure("done next steps", "count(next_step_done_at)")));

    /** Parents first: an activity points at a contact and an opportunity. */
    static final List<Table> ALL = List.of(CONTACT, OPPORTUNITY, ACTIVITY);
}
