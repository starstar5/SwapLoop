package com.swaploop.agent;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CycleMatcherTest {
    final CycleMatcher matcher = new CycleMatcher();
    final Offer keyboard = offer(11,1,1,10000,2);
    final Offer headset = offer(12,2,2,10500,3);
    final Offer racket = offer(13,3,3,10000,1);

    Offer offer(long id, long owner, long category, int cents, long wish) {
        return new Offer(id, owner, category, cents, Set.of(wish), Instant.EPOCH, 1);
    }

    @Test
    void priceLimitAndDistinctOwners() {
        assertThat(MatchPolicy.wants(keyboard, offer(9,2,2,9000,1))).isTrue();
        assertThat(MatchPolicy.wants(keyboard, offer(9,2,2,8900,1))).isFalse();
        assertThat(matcher.best(List.of(keyboard, offer(9,1,2,10000,1)), Set.of())).isEmpty();
        assertThat(matcher.best(List.of(keyboard, headset, offer(13,1,3,10000,1)), Set.of())).isEmpty();
    }

    @Test
    void pairsOnlyCannotUseThreeWaySolution() {
        var pool = List.of(keyboard, headset, racket);
        assertThat(matcher.best(pool, Set.of(), false)).isEmpty();
        assertThat(matcher.best(pool, Set.of(), true)).contains(pool);
        assertThat(matcher.best(pool, Set.of("11:1,12:1,13:1"), true)).isEmpty();
    }

    @Test
    void threeWayAndReplacement() {
        assertThat(matcher.best(List.of(keyboard, headset), Set.of())).isEmpty();
        Offer substitute = offer(14,4,3,10800,1);
        var pool = List.of(substitute, racket, headset, keyboard);
        var first = matcher.best(pool, Set.of()).orElseThrow();
        assertThat(first).containsExactly(keyboard, headset, racket);
        assertThat(MatchPolicy.key(first)).isEqualTo("11:1,12:1,13:1");
        assertThat(matcher.best(pool, Set.of(MatchPolicy.key(first))).orElseThrow())
                .containsExactly(keyboard, headset, substitute);
    }

    @Test
    void preferPairsThenGapThenOldestThenNumericIds() {
        Offer pair = offer(20,4,2,9000,1);
        assertThat(matcher.best(List.of(keyboard, headset, racket, pair), Set.of()).orElseThrow())
                .containsExactly(keyboard, pair);
        Offer close = offer(21,5,2,9999,1);
        Offer small = offer(9,6,2,9999,1);
        assertThat(matcher.best(List.of(keyboard, close, pair, small), Set.of()).orElseThrow())
                .containsExactly(small, keyboard);
        Offer early = new Offer(30,7,2,9999,Set.of(1L),Instant.EPOCH.minusSeconds(1),1);
        assertThat(matcher.best(List.of(keyboard, small, early), Set.of()).orElseThrow())
                .containsExactly(keyboard, early);
    }
}
