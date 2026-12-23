package com.swaploop.agent;

import java.util.Collection;

/** Mutually exclusive counts for outgoing edges of one item in the search snapshot. */
public record CandidateFilter(int sameOwner, int wrongCategory, int overBudget, int eligible) {
    public static CandidateFilter count(Offer source, Collection<Offer> pool) {
        int same = 0, wrong = 0, over = 0, eligible = 0;
        for (Offer target : pool) {
            if (target.id() == source.id()) continue;
            if (target.owner() == source.owner()) same++;
            else if (!source.wishes().contains(target.category())) wrong++;
            else if (!MatchPolicy.wants(source, target)) over++;
            else eligible++;
        }
        return new CandidateFilter(same, wrong, over, eligible);
    }

    public String waitCode() {
        if (eligible > 0) return "NO_CYCLE";
        return overBudget > 0 ? "PRICE_GAP" : "NO_CATEGORY";
    }

    public String message() {
        return switch (waitCode()) {
            case "PRICE_GAP" -> "心愿类别的 " + overBudget + " 件其他物主物品均超过 10% 价差";
            case "NO_CATEGORY" -> "暂无其他物主在架的心愿类别物品";
            default -> "有 " + eligible + " 件物品满足本人需求，排除已用组合后未形成有效交换环";
        };
    }
}
