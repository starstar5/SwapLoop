package com.swaploop.agent;

import com.swaploop.match.ExchangeService;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Configuration
@EnableScheduling
@EnableAsync
class AgentConfiguration {}

@Component
public class MatchingAgent {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(MatchingAgent.class);
    private final ExchangeService exchange;
    private final CycleMatcher matcher = new CycleMatcher();

    public MatchingAgent(ExchangeService exchange) {
        this.exchange = exchange;
    }

    @Async
    @TransactionalEventListener
    public void afterCommit(MatchEvent event) {
        match(event);
    }

    @Scheduled(fixedDelayString = "${swaploop.scan-ms:30000}", initialDelayString = "${swaploop.scan-ms:30000}")
    public void scan() {
        for (long plan : exchange.due()) {
            try {
                exchange.expire(plan);
            } catch (RuntimeException failure) {
                // Each call uses its own transaction. Leave failed plans for the next scan.
                LOG.error("Expiry failed for plan {} ({})", plan, failure.getClass().getSimpleName());
            }
        }
        match(new MatchEvent(null, "RESCAN"));
    }

    // Serialize scans within one JVM. Row locks and unique keys also protect multiple instances.
    public synchronized void match(MatchEvent event) {
        int conflicts = 0;
        while (conflicts < 3) {
            long start = System.nanoTime();
            var pool = exchange.snapshot();
            var result = matcher.inspect(pool.offers(), pool.used(), true);
            if (result.winner() == null) {
                if (event.itemId() != null) exchange.waiting(pool, result, event, start);
                return;
            }
            try {
                exchange.create(pool, result, event, start);
                conflicts = 0;
            } catch (ExchangeService.StaleCandidate | DuplicateKeyException | TransientDataAccessException changed) {
                conflicts++;
            }
        }
        LOG.warn("Matching deferred to next scan after {} conflicts", conflicts);
    }
}
