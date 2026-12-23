package com.swaploop.match;

import com.swaploop.agent.RecommendationEngine;
import com.swaploop.common.*;
import java.security.Principal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/agent")
record AgentController(AgentInsights service) {
    @GetMapping("/recommendations")
    Api<RecommendationEngine.Advice> recommendations(Principal user, @RequestParam String itemId) {
        return Api.ok(service.recommend(Long.parseLong(user.getName()), Ids.parse(itemId)));
    }

    @GetMapping("/stats")
    Api<AgentStats> statistics() {
        return Api.ok(service.stats());
    }
}

@Service
@Transactional(readOnly = true)
class AgentInsights {
    private final ExchangeService exchange;
    private final AnalyticsMapper db;

    AgentInsights(ExchangeService exchange, AnalyticsMapper db) {
        this.exchange = exchange;
        this.db = db;
    }

    public RecommendationEngine.Advice recommend(long uid, long id) {
        var item = db.access(id);
        if (item == null) throw new Problem(404, "NOT_FOUND", "物品不存在");
        if (item.ownerId() != uid) throw new Problem(403, "FORBIDDEN", "仅物主可查看建议");
        if (!"AVAILABLE".equals(item.status())) throw unavailable();
        var pool = exchange.snapshot();
        var source = pool.offers().stream().filter(o -> o.id() == id).findFirst().orElseThrow(AgentInsights::unavailable);
        return RecommendationEngine.analyze(source, pool.offers(), pool.used());
    }

    private static Problem unavailable() {
        return new Problem(409, "ITEM_NOT_AVAILABLE", "仅在架物品可分析，请刷新状态");
    }

    public AgentStats stats() {
        return AgentStats.read(db);
    }
}
