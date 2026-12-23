package com.swaploop.agent;

import java.time.Instant;
import java.util.Set;

/** Snapshot of one AVAILABLE item. */
public record Offer(long id, long owner, long category, int cents, Set<Long> wishes,
                    Instant listedAt, int contentVersion) {
    public Offer {
        wishes = Set.copyOf(wishes);
        if (cents < 1 || cents > 100_000_000) throw new IllegalArgumentException("Invalid value");
    }
}
