package org.myweb.flowmat.crm.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.myweb.flowmat.crm.access.ProjectAccess;
import org.myweb.flowmat.crm.api.dto.response.ForecastResponse;
import org.myweb.flowmat.crm.api.dto.response.ForecastResponse.Month;
import org.myweb.flowmat.crm.api.dto.response.ForecastResponse.Open;
import org.myweb.flowmat.crm.api.dto.response.LostReasonTotals;
import org.myweb.flowmat.crm.global.Fields;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Open and won deals added up by month, and lost ones by what they were lost for. */
@Service
@RequiredArgsConstructor
public class ForecastService {
    private static final int MONTHS_AROUND = 2;
    private static final String OPEN = """
        select case when expected_close_on is null then 'undated' when expected_close_on < :today then 'late'
                else to_char(expected_close_on, 'YYYY-MM') end as slot,
            count(*) as deals, coalesce(sum(expected_amount), 0) as amount,
            coalesce(sum(trunc(expected_amount * probability / 100)), 0) as weighted,
            count(*) - count(expected_amount * probability) as unjudged
        from opportunity
        where project_id = :project and stage not in ('won', 'lost') and (cast(:owner as varchar) is null or owner_id = :owner)
        group by slot
        """;
    /** A deal won before changes were kept (V4), or made as won, counts on its expected close, or else the day it was last saved. */
    private static final String WON = """
        select to_char(won_on, 'YYYY-MM') as slot, count(*) as deals, coalesce(sum(expected_amount), 0) as amount
        from (select expected_amount, coalesce(
                (select cast(max(c.changed_at) at time zone :zone as date) from opportunity_change c
                    where c.opportunity_id = o.opportunity_id and c.field = 'stage' and c.new_value = 'won'),
                expected_close_on, cast(coalesce(updated_at, created_at) at time zone :zone as date)) as won_on
            from opportunity o
            where project_id = :project and stage = 'won' and (cast(:owner as varchar) is null or owner_id = :owner)) won
        where won_on >= :since and won_on < :until
        group by slot
        """;

    /** A deal lost before changes were kept (V4), or made as lost, counts on the day it was last saved. */
    private static final String LOST = """
        select lost_category, count(*) as deals, coalesce(sum(expected_amount), 0) as amount
        from opportunity o
        where project_id = :project and stage = 'lost' and (cast(:owner as varchar) is null or owner_id = :owner)
            and coalesce((select max(c.changed_at) from opportunity_change c
                where c.opportunity_id = o.opportunity_id and c.field = 'stage' and c.new_value = 'lost'), updated_at, created_at)
                >= now() - interval '12 months'
        group by lost_category
        order by deals desc, amount desc, lost_category
        """;

    private final ProjectAccess access;
    private final JdbcClient jdbc;

    /**
     * @param ownerId only the deals this user works on; null for everyone's
     * @param zone    where the reader's days begin, such as Asia/Seoul, which it is when left out
     */
    public ForecastResponse forecast(String projectId, String ownerId, String zone) {
        String project = Fields.required(projectId, "projectId");
        String owner = Fields.text(ownerId, "ownerId", 50);
        ZoneId here = zone(Fields.text(zone, "zone", 50));
        access.requireProjectReadAccess(project);
        LocalDate today = LocalDate.now(here);
        YearMonth first = YearMonth.from(today).minusMonths(MONTHS_AROUND);

        Map<String, Open> open = new HashMap<>();
        jdbc.sql(OPEN).param("project", project).param("owner", owner).param("today", today).query(row -> {
            open.put(row.getString("slot"), new Open(row.getLong("deals"), row.getBigDecimal("amount"), row.getBigDecimal("weighted"),
                row.getLong("unjudged")));
        });
        Map<String, Month> won = new HashMap<>();
        jdbc.sql(WON).param("project", project).param("owner", owner).param("zone", here.getId()).param("since", first.atDay(1))
            .param("until", YearMonth.from(today).plusMonths(1).atDay(1)).query(row -> {
                won.put(row.getString("slot"), new Month(row.getString("slot"), Open.NONE, row.getLong("deals"), row.getBigDecimal("amount")));
            });

        Open late = open.getOrDefault("late", Open.NONE);
        Open undated = open.getOrDefault("undated", Open.NONE);
        open.keySet().removeAll(Set.of("late", "undated"));
        TreeSet<String> months = new TreeSet<>(open.keySet());
        for (int i = 0; i <= 2 * MONTHS_AROUND; i++) {
            months.add(first.plusMonths(i).toString());
        }
        return new ForecastResponse(today.toString(), months.stream().map(month -> {
            Month there = won.getOrDefault(month, new Month(month, Open.NONE, 0, BigDecimal.ZERO));
            return new Month(month, open.getOrDefault(month, Open.NONE), there.wonCount(), there.wonAmount());
        }).toList(), late, undated);
    }

    /** What the deals lost in the last twelve months were lost for, the most frequent first. */
    public List<LostReasonTotals> lostReasons(String projectId, String ownerId) {
        String project = Fields.required(projectId, "projectId");
        String owner = Fields.text(ownerId, "ownerId", 50);
        access.requireProjectReadAccess(project);
        return jdbc.sql(LOST).param("project", project).param("owner", owner).query((row, at) ->
            new LostReasonTotals(row.getString("lost_category"), row.getLong("deals"), row.getBigDecimal("amount"))).list();
    }

    /** Region names only: PostgreSQL reads an offset such as +09:00 with its sign the other way round, and would count other days. */
    private static ZoneId zone(String name) {
        String wanted = name == null ? "Asia/Seoul" : name;
        if (!ZoneId.getAvailableZoneIds().contains(wanted)) {
            throw Fields.bad("zone is a time zone like Asia/Seoul.");
        }
        return ZoneId.of(wanted);
    }
}
