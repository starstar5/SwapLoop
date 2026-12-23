package com.swaploop.agent;

import java.math.BigDecimal;
import java.util.*;

public final class RecommendationEngine {
    private RecommendationEngine() {}

    public record Suggestion(String type, String candidateItemId, String categoryId, int memberCount,
                             int suggestedValueCents, int changeCents, BigDecimal maxGapPct, String message) {}
    public record Advice(String itemId, String reasonCode, String reason, CandidateFilter filters,
                         List<Suggestion> suggestions) {}

    // Only change the source. Its outgoing and incoming edges must both remain feasible.
    private static Suggestion tryCycle(Offer source, Offer next, Offer last, Set<String> used) {
        boolean pair = next == last;
        if (!last.wishes().contains(source.category())) return null;
        if (!pair && !MatchPolicy.wants(next, last)) return null;
        boolean add = !source.wishes().contains(next.category());
        int min = (int) ((9L * Math.max(next.cents(), last.cents()) + 9) / 10);
        int max = (int) Math.min(100_000_000L, 10L * Math.min(next.cents(), last.cents()) / 9);
        if (min > max) return null;
        int value = Math.max(min, Math.min(max, source.cents()));
        int delta = value - source.cents();
        if (add && delta != 0) return null;
        var wishes = new HashSet<>(source.wishes());
        wishes.add(next.category());
        var changed = new Offer(source.id(), source.owner(), source.category(), value, wishes,
                source.listedAt(), source.contentVersion());
        if (!MatchPolicy.wants(changed, next) || !MatchPolicy.wants(last, changed)) return null;
        var cycle = pair ? List.of(changed,next) : List.of(changed,next,last);
        // Never suggest changing an item just to resurrect an excluded combination.
        if (used.contains(MatchPolicy.key(cycle))) return null;
        String type = add ? "ADD_CATEGORY" : delta != 0 ? "ADJUST_VALUE" : "READY";
        String message = switch (type) {
            case "ADD_CATEGORY" -> "若愿意接收该类别，可将它加入心愿，现有估值满足条件。";
            case "ADJUST_VALUE" -> "仅在符合实际价值时考虑将估值调整至 " + value + " 分，当前组合的每条价差都可通过。";
            default -> "当前已有可行组合，请等待自动匹配。";
        };
        return new Suggestion(type, Long.toString(next.id()), Long.toString(next.category()), cycle.size(),
                value, delta, MatchPolicy.gapPercent(cycle), message);
    }

    private static final Comparator<Suggestion> ORDER = Comparator
            .comparingInt((Suggestion s) -> Math.abs(s.changeCents()))
            .thenComparingInt(Suggestion::memberCount).thenComparing(Suggestion::maxGapPct)
            .thenComparingLong(s -> Long.parseLong(s.candidateItemId()));

    public static Advice analyze(Offer source, List<Offer> pool, Set<String> used) {
        var filters = CandidateFilter.count(source, pool);
        Map<Long,Suggestion> options = new HashMap<>();
        String id = Long.toString(source.id());
        for (Offer next : pool) {
            if (next.owner() == source.owner()) continue;
            for (Offer last : pool) {
                if (last.owner() == source.owner()) continue;
                Suggestion option = tryCycle(source, next, last, used);
                if (option == null) continue;
                if (option.type().equals("READY")) {
                    return new Advice(id,"READY",option.message(),filters,List.of());
                }
                options.merge(next.id(), option, (a,b) -> ORDER.compare(a,b) <= 0 ? a : b);
            }
        }
        var suggestions = options.values().stream().sorted(ORDER).limit(3).toList();
        String reason = filters.message();
        if (suggestions.isEmpty()) reason += "。暂未找到仅改一个条件即可成组的方案，建议等待新物品。";
        return new Advice(id,filters.waitCode(),reason,filters,suggestions);
    }
}
