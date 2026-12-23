package com.swaploop.match;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.apache.ibatis.annotations.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.swaploop.common.Problem;

@Service
@Transactional(readOnly = true)
public class MatchQueries {
    public record Transfer(String itemId, String itemName, int valueCents, String fromUserId,
                           String fromUser, String toUserId, String toUser) {}
    public record Match(String id, String status, int acceptedCount, int memberCount,
                        String myDecision, String orderId, Instant createdAt,
                        Instant expiresAt, List<Transfer> transfers) {}
    public record Page<T>(List<T> records, long total, int page, int size) {}

    private final ViewMapper db;

    MatchQueries(ViewMapper db) {
        this.db = db;
    }

    static Problem forbidden() {
        return new Problem(403, "FORBIDDEN", "仅方案成员可访问");
    }

    static Problem missing() {
        return new Problem(404, "NOT_FOUND", "方案不存在");
    }

    public Match detail(long uid, long id) {
        var plan = db.view(uid, id);
        if (plan == null) throw missing();
        if (plan.myDecision() == null) throw forbidden();
        return render(plan, transfers(List.of(id)).get(id));
    }

    private Match render(ViewMapper.View plan, List<Transfer> transfers) {
        if (transfers == null || transfers.size() != plan.memberCount()) {
            throw new IllegalStateException("方案交接清单不完整");
        }
        return new Match(Long.toString(plan.id()), plan.status(), plan.acceptedCount(), plan.memberCount(),
                plan.myDecision(), plan.orderId(), plan.createdAt().toInstant(ZoneOffset.UTC),
                plan.expiresAt().toInstant(ZoneOffset.UTC), transfers);
    }

    private Map<Long,List<Transfer>> transfers(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return db.transfers(ids).stream().collect(Collectors.groupingBy(ViewMapper.Delivery::planId,
                Collectors.mapping(d -> new Transfer(d.itemId(), d.itemName(), d.valueCents(),
                        d.fromUserId(), d.fromUser(), d.toUserId(), d.toUser()), Collectors.toList())));
    }

    public Page<Match> list(long uid, String status, int page, int size) {
        Problem.require(page >= 1 && size >= 1 && size <= 100);
        Problem.require(status == null || Set.of("PENDING","ACCEPTED","REJECTED","EXPIRED").contains(status));
        var plans = db.page(uid, status, (page - 1L) * size, size);
        var deliveries = transfers(plans.stream().map(ViewMapper.View::id).toList());
        var records = plans.stream().map(plan -> render(plan, deliveries.get(plan.id()))).toList();
        return new Page<>(records, db.total(uid, status), page, size);
    }
}

@Mapper
interface ViewMapper {
    record Delivery(long planId, String itemId, String itemName, int valueCents, String fromUserId,
                    String fromUser, String toUserId, String toUser) {}
    record View(long id, String status, int memberCount, String myDecision, String orderId,
                LocalDateTime createdAt, LocalDateTime expiresAt, int acceptedCount) {}

    String FROM = """
            FROM match_plan p LEFT JOIN match_member m ON m.plan_id=p.id AND m.user_id=#{uid}
            LEFT JOIN exchange_order o ON o.plan_id=p.id
            """;
    String FILTER = "WHERE m.user_id IS NOT NULL AND (#{status} IS NULL OR p.status=#{status}) ";
    String SELECT = """
            SELECT p.id,p.status,p.member_count,m.decision AS my_decision,o.id AS order_id,p.created_at,p.expires_at,
                   (SELECT COUNT(*) FROM match_member a WHERE a.plan_id=p.id AND a.decision='ACCEPTED') AS accepted_count
            """;

    @Select(SELECT + FROM + FILTER + "ORDER BY p.id DESC LIMIT #{size} OFFSET #{offset}")
    List<View> page(long uid, String status, long offset, int size);

    @Select("SELECT COUNT(*) " + FROM + FILTER)
    long total(long uid, String status);

    @Select(SELECT + FROM + "WHERE p.id=#{id}")
    View view(long uid, long id);

    @Select("""
            <script>SELECT g.plan_id,g.give_item_id AS item_id,g.give_title AS item_name,g.give_value_cents AS value_cents,
                   g.user_id AS from_user_id,u.nickname AS from_user,r.user_id AS to_user_id,v.nickname AS to_user
            FROM match_member g JOIN match_member r ON g.plan_id=r.plan_id AND g.give_item_id=r.receive_item_id
            JOIN sys_user u ON u.id=g.user_id JOIN sys_user v ON v.id=r.user_id
            WHERE g.plan_id IN
            <foreach collection="ids" item="id" open="(" close=")" separator=",">#{id}</foreach>
            ORDER BY g.plan_id,g.give_item_id</script>
            """)
    List<Delivery> transfers(@Param("ids") List<Long> ids);
}
