package com.swaploop.match;

import com.swaploop.agent.*;
import com.swaploop.common.Problem;
import com.swaploop.match.ExchangeMapper.*;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExchangeService {
    private final ExchangeMapper db;
    private final DecisionMapper decisions;
    private final MatchQueries queries;
    private final ApplicationEventPublisher events;
    private final int ttl;

    ExchangeService(ExchangeMapper db, DecisionMapper decisions, MatchQueries queries, ApplicationEventPublisher events,
                    @Value("${swaploop.plan-ttl-seconds:86400}") int ttl) {
        if (ttl < 1) throw new IllegalArgumentException("方案有效期必须为正数");
        this.db = db;
        this.decisions = decisions;
        this.queries = queries;
        this.events = events;
        this.ttl = ttl;
    }

    public record Pool(Map<Long, Stock> stock, List<Offer> offers, Set<String> used) {}
    public static class StaleCandidate extends RuntimeException {}

    @Transactional(readOnly = true)
    public Pool snapshot() {
        Map<Long, Stock> stock = db.available().stream().collect(Collectors.toMap(Stock::id, s -> s));
        if (stock.isEmpty()) return new Pool(Map.of(), List.of(), Set.of());
        var groups = categoryGroups();
        var wishes = db.wishes().stream().collect(Collectors.groupingBy(Wish::itemId,
                Collectors.mapping(Wish::categoryId, Collectors.toSet())));
        var offers = stock.values().stream().map(s -> new Offer(s.id(), s.ownerId(), s.categoryId(),
                s.valueCents(), expand(wishes.getOrDefault(s.id(), Set.of()), groups), s.listedAt().toInstant(ZoneOffset.UTC),
                s.contentVersion())).toList();
        return new Pool(Map.copyOf(stock), offers, stock.size() < 2 ? Set.of() : Set.copyOf(db.used()));
    }

    private Map<Long, Set<Long>> categoryGroups() {
        return db.categoryLinks().stream().collect(Collectors.groupingBy(CategoryLink::parentId,
                Collectors.mapping(CategoryLink::childId, Collectors.toSet())));
    }

    // Exact wishes stay exact. Matching, recommendations and the locked recheck use the same leaf IDs.
    private static Set<Long> expand(Collection<Long> wishes, Map<Long, Set<Long>> groups) {
        var leaves = new HashSet<Long>();
        for (Long wish : wishes) leaves.addAll(groups.getOrDefault(wish, Set.of(wish)));
        return Set.copyOf(leaves);
    }

    private static int elapsed(long start) {
        return (int) ((System.nanoTime() - start) / 1_000_000);
    }

    @Transactional
    public void create(Pool pool, CycleMatcher.Search search, MatchEvent event, long start) {
        var cycle = search.winner();
        check(cycle.size() == 2 || cycle.size() == 3);
        check(cycle.stream().map(Offer::owner).distinct().count() == cycle.size());
        for (int i = 0; i < cycle.size(); i++) {
            var offer = cycle.get(i);
            check(pool.offers().contains(offer) && MatchPolicy.wants(offer, cycle.get((i+1) % cycle.size())));
        }
        var groups = categoryGroups();
        // Lock in numeric order, independent of the exchange direction.
        var sorted = cycle.stream().sorted(Comparator.comparingLong(Offer::id)).toList();
        for (Offer offer : sorted) {
            var item = db.lockItem(offer.id());
            if (item == null || !item.equals(pool.stock().get(offer.id()))
                    || !expand(db.lockWishes(offer.id()), groups).equals(offer.wishes())) {
                throw new StaleCandidate();
            }
        }
        db.insertPlan(MatchPolicy.key(cycle), cycle.size(), ttl);
        long plan = db.newId();
        for (Offer offer : sorted) {
            if (db.reserve(plan, pool.stock().get(offer.id())) != 1) throw new StaleCandidate();
        }
        for (int i = 0; i < cycle.size(); i++) {
            db.addMember(plan, pool.stock().get(cycle.get(i).id()), cycle.get((i + 1) % cycle.size()).id());
        }
        boolean pair = cycle.size() == 2;
        boolean triggered = cycle.stream().anyMatch(o -> Objects.equals(o.id(), event.itemId()));
        String type = triggered || event.itemId() == null ? event.type() : "RESCAN";
        var focus = cycle.stream().filter(o -> Objects.equals(o.id(), event.itemId())).findFirst().orElse(sorted.get(0));
        String explanation = DecisionSnapshot.explain(search);
        db.log(triggered ? event.itemId() : null, plan, type, "R04", "SELECT", explanation, elapsed(start));
        db.log(triggered ? event.itemId() : null, plan, type,
                pair ? "R02" : "R03", "CREATE_PLAN",
                explanation, elapsed(start));
        decisions.save(DecisionSnapshot.from(db.newId(), focus, pool.offers(), search));
    }

    @Transactional
    public void waiting(Pool pool, CycleMatcher.Search search, MatchEvent event, long start) {
        Stock item = db.lockItem(event.itemId());
        if (item == null || !item.equals(pool.stock().get(event.itemId()))) return;
        Offer source = pool.offers().stream().filter(o -> o.id() == item.id()).findFirst().orElseThrow();
        var counts = CandidateFilter.count(source, pool.offers());
        String reason = counts.message();
        if (counts.eligible() == 0) {
            db.log(item.id(), null, event.type(), "R01", "SKIP", reason, elapsed(start));
        }
        db.log(item.id(), null, event.type(), "R05", "WAIT", reason + "，物品继续在架", elapsed(start));
        decisions.save(DecisionSnapshot.from(db.newId(), source, pool.offers(), search));
    }

    private static void check(boolean ok) {
        if (!ok) throw new IllegalStateException("方案与物品锁或成员记录不一致");
    }

    private void verify(Plan plan, List<Member> members) {
        check(members.size() == plan.memberCount()
                && db.reserved(plan.id()).equals(members.stream().map(Member::giveItemId).toList()));
    }

    private void release(Plan plan, List<Member> members, boolean timeout, long start) {
        verify(plan, members);
        check(db.resolve(plan.id(), timeout ? "EXPIRED" : "REJECTED") == 1);
        check(db.release(plan.id()) == plan.memberCount());
        String event = timeout ? "TIMEOUT" : "REPLIED";
        db.log(null, plan.id(), event, timeout ? "R08" : "R07", "RELEASE",
                timeout ? "方案到期，整组物品已释放" : "成员拒绝，整组物品已释放", elapsed(start));
        events.publishEvent(new MatchEvent(null, event));
    }

    public List<Long> due() {
        return db.due();
    }

    @Transactional
    public void expire(long id) {
        long start = System.nanoTime();
        Plan plan = db.lockPlan(id);
        if (plan != null && plan.status().equals("PENDING") && !db.now().isBefore(plan.expiresAt())) {
            release(plan, db.members(id), true, start);
        }
    }

    // A late reply must commit the release before the controller returns HTTP 409.
    @Transactional
    public Optional<MatchQueries.Match> reply(long uid, long id, boolean accept) {
        long start = System.nanoTime();
        Plan plan = db.lockPlan(id);
        if (plan == null) throw MatchQueries.missing();
        var members = db.members(id);
        var mine = members.stream().filter(m -> m.userId() == uid).findFirst().orElseThrow(MatchQueries::forbidden);
        String decision = accept ? "ACCEPTED" : "REJECTED";
        if (mine.decision().equals(decision)) return Optional.of(queries.detail(uid, id));
        if (!mine.decision().equals("WAITING")) throw new Problem(409, "ALREADY_DECIDED", "已回复，不能更改");
        if (plan.status().equals("EXPIRED")) return Optional.empty();
        if (!plan.status().equals("PENDING")) throw new Problem(409, "PLAN_CLOSED", "方案已结束");
        // Check the DB clock in the decision write, after any wait for the item locks.
        boolean last = accept && members.stream().allMatch(m -> m.userId() == uid || m.decision().equals("ACCEPTED"));
        if (last) verify(plan, members);
        if (db.decide(id, uid, decision, plan.expiresAt()) != 1) {
            check(!db.now().isBefore(plan.expiresAt()));
            release(plan, members, true, start);
            return Optional.empty();
        }
        if (!accept) {
            release(plan, members, false, start);
        } else if (last) {
            check(db.resolve(id, "ACCEPTED") == 1);
            db.order(id);
            db.log(null, id, "REPLIED", "R06", "CREATE_ORDER", "全员同意，已生成待交接订单", elapsed(start));
        } else {
            db.log(null, id, "REPLIED", "R06", "SAVE_REPLY", "已同意，等待其他成员回复", elapsed(start));
        }
        return Optional.of(queries.detail(uid, id));
    }
}
