-- V5: what kind of reason a deal was lost for (docs/benchmark.md, build order 6), beside the reason in words. Null when the deal is not
-- lost, or was lost without one: before this, or by a client that does not know it, as FlowMat's screens. Not a column of FlowMat's.
ALTER TABLE opportunity ADD COLUMN lost_category varchar(20)
    CHECK (lost_category IS NULL OR (stage = 'lost' AND lost_category IN ('price', 'delivery', 'spec', 'competitor', 'customer', 'other')));
