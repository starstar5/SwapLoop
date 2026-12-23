package com.swaploop.order;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
interface OrderMapper {
    record Row(long id, long planId, String status, int memberCount, int receivedCount,
               Long viewerId, boolean myReceived, LocalDateTime createdAt, LocalDateTime completedAt) {}

    String SELECT = """
            SELECT o.id,o.plan_id,o.status,p.member_count,o.created_at,o.completed_at,
                   m.user_id AS viewer_id,(m.received_at IS NOT NULL) AS my_received,
                   (SELECT COUNT(*) FROM match_member r
                    WHERE r.plan_id=o.plan_id AND r.received_at IS NOT NULL) AS received_count
            """;
    String FROM = """
            FROM exchange_order o JOIN match_plan p ON p.id=o.plan_id
            LEFT JOIN match_member m ON m.plan_id=o.plan_id AND m.user_id=#{uid}
            """;
    String FILTER = "WHERE m.user_id IS NOT NULL AND (#{status} IS NULL OR o.status=#{status}) ";

    @Select(SELECT + FROM + FILTER + "ORDER BY o.id DESC LIMIT #{size} OFFSET #{offset}")
    List<Row> page(long uid, String status, int size, long offset);

    @Select("SELECT COUNT(*) " + FROM + FILTER)
    long count(long uid, String status);

    @Select(SELECT + FROM + "WHERE o.id=#{id}")
    Row find(long uid, long id);

    @Select("SELECT id FROM exchange_order WHERE id=#{id} FOR UPDATE")
    Long lock(long id);

    @Select("SELECT give_item_id FROM match_member WHERE plan_id=#{plan} ORDER BY give_item_id")
    List<Long> expected(long plan);

    @Select("SELECT id FROM item WHERE locked_plan_id=#{plan} AND status='LOCKED' ORDER BY id FOR UPDATE")
    List<Long> locked(long plan);

    @Update("""
            UPDATE match_member SET received_at=CURRENT_TIMESTAMP(3)
            WHERE plan_id=#{plan} AND user_id=#{uid} AND received_at IS NULL
            """)
    int receive(long plan, long uid);

    @Update("""
            UPDATE exchange_order SET status='COMPLETED',completed_at=CURRENT_TIMESTAMP(3)
            WHERE id=#{id} AND status='PENDING_HANDOVER'
            """)
    int finish(long id);

    @Update("""
            UPDATE item SET status='EXCHANGED',locked_plan_id=NULL,row_version=row_version+1
            WHERE locked_plan_id=#{plan} AND status='LOCKED'
            """)
    int exchange(long plan);

    @Insert("""
            INSERT INTO agent_log(plan_id,event_type,rule_code,action,reason,duration_ms)
            VALUES(#{plan},'RECEIVED','R09',#{action},#{reason},#{ms})
            """)
    void log(long plan, String action, String reason, int ms);
}
