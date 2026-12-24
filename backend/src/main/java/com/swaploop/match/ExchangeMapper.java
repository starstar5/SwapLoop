package com.swaploop.match;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
interface ExchangeMapper {
    record Stock(long id, long ownerId, String title, long categoryId, int valueCents,
                 LocalDateTime listedAt, int contentVersion, long rowVersion, String status) {}
    record CategoryLink(long parentId, long childId) {}

    @Select("SELECT parent_id,child_id FROM category_link")
    List<CategoryLink> categoryLinks();

    record Wish(long itemId, long categoryId) {}
    record Plan(long id, String status, int memberCount, LocalDateTime expiresAt) {}
    record Member(long userId, long giveItemId, String decision) {}

    String STOCK = "SELECT id,owner_id,title,category_id,value_cents,listed_at,content_version,row_version,status FROM item ";

    @Select(STOCK + "WHERE status='AVAILABLE'")
    List<Stock> available();

    @Select("SELECT w.item_id,w.category_id FROM wishlist w JOIN item i ON i.id=w.item_id WHERE i.status='AVAILABLE'")
    List<Wish> wishes();

    @Select("SELECT combination_key FROM match_plan")
    List<String> used();

    @Select(STOCK + "WHERE id=#{id} FOR UPDATE")
    Stock lockItem(long id);

    @Select("SELECT category_id FROM wishlist WHERE item_id=#{id} FOR UPDATE")
    List<Long> lockWishes(long id);

    @Insert("""
            INSERT INTO match_plan(combination_key,member_count,expires_at)
            VALUES(#{key},#{count},TIMESTAMPADD(SECOND,#{ttl},CURRENT_TIMESTAMP(3)))
            """)
    void insertPlan(String key, int count, int ttl);

    @Select("SELECT LAST_INSERT_ID()")
    long newId();

    @Update("""
            UPDATE item SET status='LOCKED',locked_plan_id=#{plan},row_version=row_version+1
            WHERE id=#{item.id} AND status='AVAILABLE' AND row_version=#{item.rowVersion} AND locked_plan_id IS NULL
            """)
    int reserve(long plan, Stock item);

    @Insert("""
            INSERT INTO match_member(plan_id,user_id,give_item_id,receive_item_id,give_title,give_value_cents)
            VALUES(#{plan},#{item.ownerId},#{item.id},#{receive},#{item.title},#{item.valueCents})
            """)
    void addMember(long plan, Stock item, long receive);

    @Select("SELECT id,status,member_count,expires_at FROM match_plan WHERE id=#{id} FOR UPDATE")
    Plan lockPlan(long id);

    @Select("SELECT user_id,give_item_id,decision FROM match_member WHERE plan_id=#{id} ORDER BY give_item_id")
    List<Member> members(long id);

    @Select("SELECT CURRENT_TIMESTAMP(3)")
    LocalDateTime now();

    @Select("SELECT id FROM match_plan WHERE status='PENDING' AND expires_at<=CURRENT_TIMESTAMP(3) ORDER BY expires_at,id LIMIT 100")
    List<Long> due();

    @Update("""
            UPDATE match_member SET decision=#{decision},decided_at=CURRENT_TIMESTAMP(3)
            WHERE plan_id=#{plan} AND user_id=#{uid} AND decision='WAITING'
              AND CURRENT_TIMESTAMP(3) < #{deadline}
            """)
    int decide(long plan, long uid, String decision, LocalDateTime deadline);

    @Update("""
            UPDATE match_plan SET status=#{status},resolved_at=CURRENT_TIMESTAMP(3)
            WHERE id=#{plan} AND status='PENDING'
            """)
    int resolve(long plan, String status);

    @Select("SELECT id FROM item WHERE status='LOCKED' AND locked_plan_id=#{plan} ORDER BY id FOR UPDATE")
    List<Long> reserved(long plan);

    @Update("""
            UPDATE item SET status='AVAILABLE',locked_plan_id=NULL,row_version=row_version+1
            WHERE locked_plan_id=#{plan} AND status='LOCKED'
            """)
    int release(long plan);

    @Insert("INSERT INTO exchange_order(plan_id) VALUES(#{plan})")
    void order(long plan);

    @Insert("""
            INSERT INTO agent_log(item_id,plan_id,event_type,rule_code,action,reason,duration_ms)
            VALUES(#{item},#{plan},#{event},#{rule},#{action},#{reason},#{ms})
            """)
    void log(Long item, Long plan, String event, String rule, String action, String reason, int ms);
}
