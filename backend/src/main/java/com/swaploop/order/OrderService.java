package com.swaploop.order;

import com.swaploop.common.Problem;
import java.time.*;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrderService {
    public record Order(String id, String planId, String status, int memberCount, int receivedCount,
                        boolean myReceived, Instant createdAt, Instant completedAt) {}
    public record Page(List<Order> records, long total, int page, int size) {}

    private final OrderMapper db;

    OrderService(OrderMapper db) {
        this.db = db;
    }

    private static Order view(OrderMapper.Row row) {
        if (row == null) throw new Problem(404, "NOT_FOUND", "订单不存在");
        if (row.viewerId() == null) throw new Problem(403, "FORBIDDEN", "仅订单成员可访问");
        return new Order(Long.toString(row.id()), Long.toString(row.planId()), row.status(),
                row.memberCount(), row.receivedCount(), row.myReceived(), row.createdAt().toInstant(ZoneOffset.UTC),
                row.completedAt() == null ? null : row.completedAt().toInstant(ZoneOffset.UTC));
    }

    public Page list(long uid, String status, int page, int size) {
        Problem.require(page >= 1 && size >= 1 && size <= 100);
        Problem.require(status == null || "PENDING_HANDOVER".equals(status) || "COMPLETED".equals(status));
        var rows = db.page(uid, status, size, (page - 1L) * size);
        return new Page(rows.stream().map(OrderService::view).toList(), db.count(uid, status), page, size);
    }

    public Order detail(long uid, long id) {
        Problem.require(id > 0);
        return view(db.find(uid, id));
    }

    private static void check(boolean valid) {
        if (!valid) throw new IllegalStateException("订单、成员或物品锁不一致");
    }

    @Transactional
    public Order receive(long uid, long id) {
        Problem.require(id > 0);
        long start = System.nanoTime();
        // Lock before the first snapshot read so concurrent receipts see the latest count.
        if (db.lock(id) == null) throw new Problem(404, "NOT_FOUND", "订单不存在");
        var row = db.find(uid, id);
        Order order = view(row);
        if (order.myReceived()) return order;

        long plan = row.planId();
        var items = db.expected(plan);
        check(order.status().equals("PENDING_HANDOVER") && items.size() == order.memberCount()
                && db.locked(plan).equals(items));
        check(db.receive(plan, uid) == 1);
        boolean complete = order.receivedCount() + 1 == order.memberCount();
        if (complete) {
            check(db.finish(id) == 1);
            check(db.exchange(plan) == order.memberCount());
        }
        db.log(plan, complete ? "COMPLETE" : "RECEIVE",
                complete ? "全员已收货，交换完成" : "成员已确认收货，等待其余成员",
                (int) ((System.nanoTime() - start) / 1_000_000));
        return detail(uid, id);
    }
}
