package com.swaploop.match;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.swaploop.agent.*;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.*;

record DecisionSnapshot(@JsonIgnore long logId, String focusItemId, int poolSize,
                        int sameOwner, int wrongCategory, int overBudget, int eligible,
                        long pairCount, Long tripleCount, long excludedCycles, BigDecimal maxGapPct,
                        String reasonCode, long searchMicros) {
    static DecisionSnapshot from(long logId, Offer focus, List<Offer> pool, CycleMatcher.Search search) {
        var counts = CandidateFilter.count(focus, pool);
        var winner = search.winner();
        return new DecisionSnapshot(logId, Long.toString(focus.id()), pool.size(), counts.sameOwner(),
                counts.wrongCategory(), counts.overBudget(), counts.eligible(), search.pairCount(),
                search.tripleCount(), search.excludedCycles(), winner == null ? null : MatchPolicy.gapPercent(winner),
                winner == null ? counts.waitCode() : search.selectionRule(), search.searchMicros());
    }

    static String explain(CycleMatcher.Search search) {
        var cycle = search.winner();
        String prefix = cycle.size() == 2 ? "优先双人，共 " + search.pairCount() + " 个双人环"
                : "无双人解，共 " + search.tripleCount() + " 个三人环";
        String rule = switch (search.selectionRule()) {
            case "ONLY_CYCLE" -> "仅此环可用";
            case "MIN_GAP" -> "最大个人价差率最低";
            case "EARLIEST" -> "价差率相同，按最早上架时间选中";
            case "ITEM_IDS" -> "价差率和上架时间相同，按物品编号选中";
            case "DIRECTION" -> "同一组合有多个方向，按稳定顺序选中";
            default -> throw new IllegalArgumentException("Unknown selection rule");
        };
        return prefix + "，" + rule + "，本组最大个人价差率 " + MatchPolicy.gapPercent(cycle) + "%";
    }
}

@Mapper
interface DecisionMapper {
    @Insert("""
            INSERT INTO agent_decision(log_id,focus_item_id,pool_size,same_owner,wrong_category,over_budget,
                eligible,pair_count,triple_count,excluded_cycles,max_gap_pct,reason_code,search_micros)
            VALUES(#{logId},#{focusItemId},#{poolSize},#{sameOwner},#{wrongCategory},#{overBudget},
                #{eligible},#{pairCount},#{tripleCount},#{excludedCycles},#{maxGapPct},#{reasonCode},#{searchMicros})
            """)
    void save(DecisionSnapshot decision);

    @Select("""
            <script>SELECT * FROM agent_decision WHERE log_id IN
            <foreach collection="ids" item="id" open="(" close=")" separator=",">#{id}</foreach></script>
            """)
    List<DecisionSnapshot> forLogs(@Param("ids") List<String> ids);
}
