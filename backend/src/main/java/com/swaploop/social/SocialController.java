
package com.swaploop.social;

import com.swaploop.common.*;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
record SocialController(SocialService service) {
    record Profile(String nickname, String bio) {}
    record Meeting(long version, String meetingAt, String place) {}
    record Version(long version) {}
    @GetMapping("/profile")
    Api<?> profile(Principal p) { return Api.ok(service.profile(Long.parseLong(p.getName()))); }
    @PatchMapping("/profile")
    Api<?> profile(Principal p,@RequestBody Profile b) {
        return Api.ok(service.update(Long.parseLong(p.getName()), b));
    }
    @GetMapping("/orders/{id}/handover")
    Api<?> meeting(Principal p,@PathVariable String id) {
        return Api.ok(service.meeting(Long.parseLong(p.getName()),Ids.parse(id)));
    }
    @PutMapping("/orders/{id}/handover")
    Api<?> propose(Principal p,@PathVariable String id,@RequestBody Meeting b) {
        return Api.ok(service.propose(Long.parseLong(p.getName()),Ids.parse(id),b));
    }
    @PostMapping("/orders/{id}/handover/accept")
    Api<?> accept(Principal p,@PathVariable String id,@RequestBody Version b) {
        return Api.ok(service.accept(Long.parseLong(p.getName()),Ids.parse(id),b.version()));
    }
    @GetMapping("/notifications")
    Api<?> inbox(Principal p,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size) {
        return Api.ok(service.inbox(Long.parseLong(p.getName()),page,size));
    }
    @PostMapping("/notifications/{id}/read")
    Api<?> read(Principal p,@PathVariable String id) {
        service.read(Long.parseLong(p.getName()),Ids.parse(id)); return Api.ok(null);
    }
}

@Service
@Transactional
class SocialService {
    private final JdbcTemplate db;
    SocialService(JdbcTemplate db) { this.db=db; }
    Map<String,Object> profile(long uid) {
        var result=db.queryForMap("SELECT u.id,u.username,u.nickname,COALESCE(p.bio,'') AS bio FROM sys_user u LEFT JOIN user_profile p ON p.user_id=u.id WHERE u.id=?",uid);
        result.put("id",Long.toString(uid)); return result;
    }
    Map<String,Object> update(long uid,SocialController.Profile b) {
        Problem.require(b.nickname()!=null && !b.nickname().isBlank() && b.nickname().strip().length()<=32
            && b.bio()!=null && b.bio().length()<=300);
        db.queryForObject("SELECT id FROM sys_user WHERE id=? FOR UPDATE",Long.class,uid);
        db.update("UPDATE sys_user SET nickname=? WHERE id=?",b.nickname().strip(),uid);
        db.update("DELETE FROM user_profile WHERE user_id=?",uid);
        db.update("INSERT INTO user_profile(user_id,bio) VALUES(?,?)",uid,b.bio());
        return profile(uid);
    }
    private long authorize(long uid,long order,boolean lock) {
        var ids=db.queryForList("SELECT plan_id FROM exchange_order WHERE id=?"+(lock?" FOR UPDATE":""),Long.class,order);
        if(ids.isEmpty())throw new Problem(404,"NOT_FOUND","订单不存在");
        long plan=ids.get(0);
        if(db.queryForObject("SELECT COUNT(*) FROM match_member WHERE plan_id=? AND user_id=?",Long.class,plan,uid)==0)
            throw new Problem(403,"FORBIDDEN","仅订单成员可访问");
        if(lock && !"PENDING_HANDOVER".equals(db.queryForObject("SELECT status FROM exchange_order WHERE id=?",String.class,order)))
            throw new Problem(409,"ORDER_COMPLETED","订单已完成");
        return plan;
    }
    Map<String,Object> meeting(long uid,long order) {
        long plan=authorize(uid,order,false);
        var rows=db.queryForList("SELECT version,meeting_at,place FROM handover WHERE order_id=?",order);
        if(rows.isEmpty())return Map.of("version",0,"acceptedCount",0,"memberCount",
            db.queryForObject("SELECT COUNT(*) FROM match_member WHERE plan_id=?",Long.class,plan));
        var row=new LinkedHashMap<>(rows.get(0));
        row.put("meeting_at",db.queryForObject("SELECT meeting_at FROM handover WHERE order_id=?",LocalDateTime.class,order).toInstant(ZoneOffset.UTC));
        row.put("acceptedCount",db.queryForObject("SELECT COUNT(*) FROM handover_reply WHERE order_id=?",Long.class,order));
        row.put("memberCount",db.queryForObject("SELECT COUNT(*) FROM match_member WHERE plan_id=?",Long.class,plan));
        row.put("myAccepted",db.queryForObject("SELECT COUNT(*) FROM handover_reply WHERE order_id=? AND user_id=?",Long.class,order,uid)>0);
        return row;
    }
    private void version(long order,long expected) {
        Long v=db.queryForObject("SELECT COALESCE(MAX(version),0) FROM handover WHERE order_id=?",Long.class,order);
        if(v!=expected)throw new Problem(409,"VERSION_CONFLICT","交接安排已更新");
    }
    private Instant time(String value) {
        try { return Instant.parse(value); }
        catch (java.time.format.DateTimeParseException invalid) {
            throw new Problem(400,"INVALID_ARGUMENT","交接时间格式错误");
        }
    }
    Map<String,Object> propose(long uid,long order,SocialController.Meeting b) {
        long plan=authorize(uid,order,true);
        Problem.require(b.version()>=0 && b.meetingAt()!=null && b.place()!=null && !b.place().isBlank() && b.place().strip().length()<=200);
        var now=java.time.Instant.now();
        Problem.require(time(b.meetingAt()).isAfter(now));
        version(order,b.version());
        db.update("DELETE FROM handover_reply WHERE order_id=?",order);
        if(b.version()==0)db.update("INSERT INTO handover(order_id,version,proposer,meeting_at,place) VALUES(?,1,?,?,?)",order,uid,LocalDateTime.ofInstant(time(b.meetingAt()),ZoneOffset.UTC),b.place().strip());
        else db.update("UPDATE handover SET version=version+1,proposer=?,meeting_at=?,place=? WHERE order_id=?",uid,LocalDateTime.ofInstant(time(b.meetingAt()),ZoneOffset.UTC),b.place().strip(),order);
        db.update("INSERT INTO handover_reply(order_id,user_id) VALUES(?,?)",order,uid);
        db.update("INSERT INTO notification(user_id,message) SELECT user_id,? FROM match_member WHERE plan_id=?", "订单 "+order+" 的交接安排已更新，请确认",plan);
        return meeting(uid,order);
    }
    Map<String,Object> accept(long uid,long order,long v) {
        authorize(uid,order,true); Problem.require(v>0); version(order,v);
        if(db.queryForObject("SELECT COUNT(*) FROM handover_reply WHERE order_id=? AND user_id=?",Long.class,order,uid)==0)
            db.update("INSERT INTO handover_reply(order_id,user_id) VALUES(?,?)",order,uid);
        return meeting(uid,order);
    }
    Map<String,Object> inbox(long uid,int page,int size) {
        Problem.require(page>0 && size>0 && size<=100);
        db.queryForObject("SELECT id FROM sys_user WHERE id=? FOR UPDATE",Long.class,uid);
        // Reconcile persisted business events, so a missed asynchronous delivery is recoverable.
        db.update("""
            INSERT INTO notification(user_id,log_id,message,created_at)
            SELECT ?,l.id,l.reason,l.created_at FROM agent_log l
            WHERE EXISTS(SELECT 1 FROM match_member m WHERE m.plan_id=l.plan_id AND m.user_id=?)
              AND l.action IN ('CREATE_PLAN','SAVE_REPLY','RELEASE','CREATE_ORDER','COMPLETE')
              AND NOT EXISTS(SELECT 1 FROM notification n WHERE n.user_id=? AND n.log_id=l.id)
            """,uid,uid,uid);
        return Map.of("records",db.queryForList("SELECT id,log_id,message,read_at,created_at FROM notification WHERE user_id=? ORDER BY id DESC LIMIT ? OFFSET ?",uid,size,(page-1L)*size),
            "total",db.queryForObject("SELECT COUNT(*) FROM notification WHERE user_id=?",Long.class,uid),
            "unreadCount",db.queryForObject("SELECT COUNT(*) FROM notification WHERE user_id=? AND read_at IS NULL",Long.class,uid),"page",page,"size",size);
    }
    void read(long uid,long id) {
        if(db.queryForObject("SELECT COUNT(*) FROM notification WHERE id=? AND user_id=?",Long.class,id,uid)==0)
            throw new Problem(404,"NOT_FOUND","消息不存在");
        db.update("UPDATE notification SET read_at=CURRENT_TIMESTAMP(3) WHERE id=? AND user_id=? AND read_at IS NULL",id,uid);
    }
}
