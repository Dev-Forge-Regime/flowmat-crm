-- V8: a next step that comes again once it is done (docs/benchmark.md, the next five, 4). All null for one that does not. repeat_from is
-- the day the repeating began and repeat_turn how many turns after it this step is, so that a month from the 31st comes back to the 31st
-- after a shorter month, and a step moved to another day does not move those after it. Not columns of FlowMat's.
ALTER TABLE crm_activity
    ADD COLUMN repeat_every varchar(12),
    ADD COLUMN repeat_from date,
    ADD COLUMN repeat_turn integer,
    ADD CONSTRAINT ck_crm_activity_repeat CHECK ((repeat_every IS NULL AND repeat_from IS NULL AND repeat_turn IS NULL)
        OR (repeat_every IN ('week', 'two_weeks', 'month', 'three_months') AND repeat_from IS NOT NULL AND repeat_turn IS NOT NULL
            AND repeat_turn >= 0 AND next_step IS NOT NULL));
