package com.swaploop.match;

import java.math.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.apache.ibatis.annotations.*;

record AgentStats(Instant asOf, long decisionCount, long timedSearchCount, BigDecimal averageSearchMs,
                  long totalItems, long matchedItems, BigDecimal coveragePct,
                  long pairPlans, long triplePlans, long rejectedPlans, long rematchedPlans,
                  BigDecimal rematchPct, long orderCount, long completedOrders, BigDecimal orderCompletionPct,
                  List<Reason> waitReasons, List<Day> daily) {
    record Reason(String code, long count) {}
    record Day(LocalDate date, long decisions, long pairPlans, long triplePlans, long completedOrders) {}

    private static BigDecimal percentage(long numerator, long denominator) {
        if (denominator == 0) return null;
        return BigDecimal.valueOf(numerator).movePointRight(2)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    static AgentStats read(AnalyticsMapper db) {
        var clock = db.now();
        var totals = db.totals();
        var start = clock.toLocalDate().minusDays(6);
        var buckets = db.daily(start.atStartOfDay()).stream()
                .collect(Collectors.toMap(Day::date, d -> d));
        List<Day> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            var date = start.plusDays(i);
            days.add(buckets.getOrDefault(date, new Day(date,0,0,0,0)));
        }
        var average = totals.avgMicros() == null ? null :
                totals.avgMicros().movePointLeft(3).setScale(3, RoundingMode.HALF_UP);
        return new AgentStats(clock.toInstant(ZoneOffset.UTC), totals.decisions(), totals.timed(), average,
                totals.items(), totals.matched(), percentage(totals.matched(), totals.items()),
                totals.pairs(), totals.triples(), totals.rejected(), totals.rematched(),
                percentage(totals.rematched(), totals.rejected()), totals.orders(), totals.completed(),
                percentage(totals.completed(), totals.orders()), db.reasons(), days);
    }
}

@Mapper
interface AnalyticsMapper {
    record Access(long ownerId, String status) {}
    record Totals(long decisions, long timed, BigDecimal avgMicros, long items, long matched, long pairs,
                  long triples, long rejected, long rematched, long orders, long completed) {}

    @Select("SELECT owner_id,status FROM item WHERE id=#{id}")
    Access access(long id);

    @Select("SELECT CURRENT_TIMESTAMP(3)")
    LocalDateTime now();

    @Select("""
            SELECT
              (SELECT COUNT(*) FROM agent_log WHERE action IN ('WAIT','CREATE_PLAN')) AS decisions,
              (SELECT COUNT(*) FROM agent_decision) AS timed,
              (SELECT AVG(search_micros) FROM agent_decision) AS avg_micros,
              (SELECT COUNT(*) FROM item) AS items,
              (SELECT COUNT(DISTINCT give_item_id) FROM match_member) AS matched,
              (SELECT COUNT(*) FROM match_plan WHERE member_count=2) AS pairs,
              (SELECT COUNT(*) FROM match_plan WHERE member_count=3) AS triples,
              (SELECT COUNT(*) FROM match_plan WHERE status='REJECTED') AS rejected,
              (SELECT COUNT(*) FROM match_plan p WHERE p.status='REJECTED' AND EXISTS (
                  SELECT 1 FROM match_member old_m
                  JOIN match_member new_m ON new_m.give_item_id=old_m.give_item_id AND new_m.plan_id>old_m.plan_id
                  JOIN match_plan n ON n.id=new_m.plan_id
                  WHERE old_m.plan_id=p.id AND n.created_at>=p.resolved_at)) AS rematched,
              (SELECT COUNT(*) FROM exchange_order) AS orders,
              (SELECT COUNT(*) FROM exchange_order WHERE status='COMPLETED') AS completed
            """)
    Totals totals();

    @Select("""
            SELECT COALESCE(d.reason_code,'UNKNOWN') AS code, COUNT(*) AS count
            FROM agent_log l LEFT JOIN agent_decision d ON d.log_id=l.id
            WHERE l.action='WAIT' GROUP BY COALESCE(d.reason_code,'UNKNOWN') ORDER BY code
            """)
    List<AgentStats.Reason> reasons();

    @Select("""
            SELECT CAST(created_at AS DATE) AS date,
                   SUM(CASE WHEN action IN ('WAIT','CREATE_PLAN') THEN 1 ELSE 0 END) AS decisions,
                   SUM(CASE WHEN action='CREATE_PLAN' AND rule_code='R02' THEN 1 ELSE 0 END) AS pair_plans,
                   SUM(CASE WHEN action='CREATE_PLAN' AND rule_code='R03' THEN 1 ELSE 0 END) AS triple_plans,
                   SUM(CASE WHEN action='COMPLETE' THEN 1 ELSE 0 END) AS completed_orders
            FROM agent_log WHERE created_at >= #{start}
            GROUP BY CAST(created_at AS DATE)
            """)
    List<AgentStats.Day> daily(LocalDateTime start);
}
