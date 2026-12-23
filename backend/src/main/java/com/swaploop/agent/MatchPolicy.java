package com.swaploop.agent;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

public final class MatchPolicy {
    private MatchPolicy() {}

    // Compare fractions exactly. Both factors are bounded by 100,000,000.
    private record Gap(long diff, long max) implements Comparable<Gap> {
        public int compareTo(Gap other) {
            return Long.compare(diff * other.max, other.diff * max);
        }
    }

    public static boolean wants(Offer from, Offer to) {
        return from.owner() != to.owner() && from.wishes().contains(to.category())
                && 10L * Math.abs(from.cents() - to.cents()) <= Math.max(from.cents(), to.cents());
    }

    public static String key(List<Offer> cycle) {
        return cycle.stream().sorted(Comparator.comparingLong(Offer::id))
                .map(o -> o.id() + ":" + o.contentVersion()).collect(Collectors.joining(","));
    }

    private static Gap worst(List<Offer> cycle) {
        Gap result = new Gap(0, 1);
        Offer prior = cycle.get(cycle.size() - 1);
        for (Offer next : cycle) {
            Gap gap = new Gap(Math.abs(prior.cents() - next.cents()), Math.max(prior.cents(), next.cents()));
            if (result.compareTo(gap) < 0) result = gap;
            prior = next;
        }
        return result;
    }

    private static Instant earliest(List<Offer> cycle) {
        return cycle.stream().map(Offer::listedAt).min(Comparator.naturalOrder()).orElseThrow();
    }

    public static java.math.BigDecimal gapPercent(List<Offer> cycle) {
        var gap = worst(cycle);
        return java.math.BigDecimal.valueOf(gap.diff * 100)
                .divide(java.math.BigDecimal.valueOf(gap.max), 2, java.math.RoundingMode.HALF_UP);
    }

    static String selectionRule(List<Offer> first, List<Offer> second) {
        if (first == null) return null;
        if (second == null) return "ONLY_CYCLE";
        if (worst(first).compareTo(worst(second)) != 0) return "MIN_GAP";
        if (!earliest(first).equals(earliest(second))) return "EARLIEST";
        if (!Arrays.equals(ids(first), ids(second))) return "ITEM_IDS";
        return "DIRECTION";
    }

    private static long[] ids(List<Offer> cycle) {
        return cycle.stream().mapToLong(Offer::id).sorted().toArray();
    }

    // DFS visits equal-ranked directions in ascending item order.
    static final Comparator<List<Offer>> RANK = Comparator.<List<Offer>>comparingInt(List::size)
            .thenComparing(MatchPolicy::worst).thenComparing(MatchPolicy::earliest)
            .thenComparing(MatchPolicy::ids, Arrays::compare);
}
