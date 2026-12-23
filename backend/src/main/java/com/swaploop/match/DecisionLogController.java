package com.swaploop.match;

import com.swaploop.common.*;
import java.security.Principal;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.ibatis.annotations.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
record DecisionLogController(DecisionLogs service) {
    @GetMapping("/api/agent/logs")
    Api<MatchQueries.Page<DecisionLogs.Log>> list(Principal user, @RequestParam(required=false) String itemId,
            @RequestParam(required=false) String planId, @RequestParam(required=false) String ruleCode,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return Api.ok(service.list(Long.parseLong(user.getName()), Ids.optional(itemId), Ids.optional(planId),
                ruleCode, page, size));
    }
}

@Service
class DecisionLogs {
    record Log(String id, String itemId, String planId, String eventType, String ruleCode, String action,
               String reason, int durationMs, Instant createdAt, DecisionSnapshot decision) {}
    record Filter(long uid, Long item, Long plan, String rule) {}
    private final LogMapper db;

    private final DecisionMapper decisions;

    DecisionLogs(LogMapper db, DecisionMapper decisions) {
        this.db = db;
        this.decisions = decisions;
    }

    @Transactional(readOnly = true)
    public MatchQueries.Page<Log> list(long uid, Long item, Long plan, String rule, int page, int size) {
        Problem.require(page >= 1 && size >= 1 && size <= 100 && (item == null || item > 0)
                && (plan == null || plan > 0) && (rule == null || rule.matches("R0[1-9]")));
        if (plan != null) {
            Boolean allowed = db.canReadPlan(uid, plan);
            if (allowed == null) throw MatchQueries.missing();
            if (!allowed) throw MatchQueries.forbidden();
        }
        if (item != null) {
            Boolean allowed = db.canReadItem(uid, item);
            if (allowed == null) throw new Problem(404, "NOT_FOUND", "物品不存在");
            if (!allowed) throw new Problem(403, "FORBIDDEN", "无权访问该物品的记录");
        }
        var f = new Filter(uid, item, plan, rule);
        var rows = db.rows(f, (page - 1L) * size, size);
        Map<Long,DecisionSnapshot> details = rows.isEmpty() ? Map.of() :
                decisions.forLogs(rows.stream().map(LogMapper.Row::id).toList()).stream()
                        .collect(Collectors.toMap(DecisionSnapshot::logId, d -> d));
        var records = rows.stream().map(r -> new Log(r.id(),r.itemId(),
                r.planId(),r.eventType(),r.ruleCode(),r.action(),r.reason(),r.durationMs(),
                r.createdAt().toInstant(ZoneOffset.UTC), details.get(Long.parseLong(r.id())))).toList();
        return new MatchQueries.Page<>(records, db.total(f), page, size);
    }
}

@Mapper
interface LogMapper {
    record Row(String id, String itemId, String planId, String eventType, String ruleCode, String action,
               String reason, int durationMs, LocalDateTime createdAt) {}

    @Select("""
            SELECT EXISTS(SELECT 1 FROM match_member m WHERE m.plan_id=p.id AND m.user_id=#{uid})
            FROM match_plan p WHERE p.id=#{plan}
            """)
    Boolean canReadPlan(long uid, long plan);

    @Select("""
            SELECT (i.owner_id=#{uid} OR EXISTS(
                SELECT 1 FROM match_member g JOIN match_member m ON m.plan_id=g.plan_id
                WHERE g.give_item_id=i.id AND m.user_id=#{uid}))
            FROM item i WHERE i.id=#{item}
            """)
    Boolean canReadItem(long uid, long item);

    String FILTER = """
            FROM agent_log l
            WHERE ((l.plan_id IS NULL AND EXISTS(
                       SELECT 1 FROM item i WHERE i.id=l.item_id AND i.owner_id=#{f.uid}))
                OR EXISTS(SELECT 1 FROM match_member m WHERE m.plan_id=l.plan_id AND m.user_id=#{f.uid}))
              AND (#{f.item} IS NULL OR l.item_id=#{f.item} OR EXISTS(
                   SELECT 1 FROM match_member g WHERE g.plan_id=l.plan_id AND g.give_item_id=#{f.item}))
              AND (#{f.plan} IS NULL OR l.plan_id=#{f.plan})
              AND (#{f.rule} IS NULL OR l.rule_code=#{f.rule})
            """;

    @Select("SELECT l.* " + FILTER + "ORDER BY l.id DESC LIMIT #{size} OFFSET #{offset}")
    List<Row> rows(DecisionLogs.Filter f, long offset, int size);

    @Select("SELECT COUNT(*) " + FILTER)
    long total(@Param("f") DecisionLogs.Filter f);
}
