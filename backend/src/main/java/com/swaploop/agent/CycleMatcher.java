package com.swaploop.agent;

import java.util.*;

/** In the returned cycle, each owner receives the next item, wrapping at the end. */
public final class CycleMatcher {
    public Optional<List<Offer>> best(Collection<Offer> available, Set<String> usedKeys) {
        return best(available, usedKeys, true);
    }

    public Optional<List<Offer>> best(Collection<Offer> available, Set<String> usedKeys, boolean allowThree) {
        return Optional.ofNullable(inspect(available, usedKeys, allowThree).winner());
    }

    public record Search(List<Offer> winner, long pairCount, Long tripleCount, long excludedCycles,
                         String selectionRule, long searchMicros) {}

    private static final class Candidates {
        List<Offer> first;
        List<Offer> second;
        long valid;
        long excluded;

        void consider(List<Offer> path, Set<String> used) {
            if (!used.isEmpty() && used.contains(MatchPolicy.key(path))) {
                excluded++;
                return;
            }
            valid++;
            if (first == null || MatchPolicy.RANK.compare(path, first) < 0) {
                second = first;
                first = List.copyOf(path);
            } else if (second == null || MatchPolicy.RANK.compare(path, second) < 0) {
                second = List.copyOf(path);
            }
        }
    }

    public Search inspect(Collection<Offer> available, Set<String> usedKeys, boolean allowThree) {
        long begin = System.nanoTime();
        var candidates = new Candidates();
        var sorted = available.stream().sorted(Comparator.comparingLong(Offer::id)).toList();
        for (int length = 2; length <= (allowThree ? 3 : 2); length++) {
            for (Offer start : sorted) {
                var path = new ArrayList<Offer>(3);
                path.add(start);
                search(sorted, usedKeys, path, length, candidates);
            }
            if (candidates.first != null) break;
        }
        boolean pair = candidates.first != null && candidates.first.size() == 2;
        return new Search(candidates.first, pair ? candidates.valid : 0,
                pair || !allowThree ? null : candidates.valid, candidates.excluded,
                MatchPolicy.selectionRule(candidates.first, candidates.second), (System.nanoTime() - begin) / 1000);
    }

    private void search(List<Offer> all, Set<String> used, List<Offer> path, int length, Candidates candidates) {
        Offer start = path.get(0);
        Offer last = path.get(path.size() - 1);
        if (path.size() == length) {
            if (MatchPolicy.wants(last, start)) candidates.consider(path, used);
            return;
        }
        for (Offer next : all) {
            // Only the lowest ID can start a cycle, avoiding rotations.
            if (next.id() <= start.id() || next.owner() == start.owner() || !MatchPolicy.wants(last, next)) continue;
            path.add(next);
            search(all, used, path, length, candidates);
            path.remove(path.size() - 1);
        }
    }
}
