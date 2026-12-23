package com.swaploop.agent;

import java.util.*;

/** In the returned cycle, each owner receives the next item, wrapping at the end. */
public final class CycleMatcher {
    public Optional<List<Offer>> best(Collection<Offer> available, Set<String> usedKeys) {
        return best(available, usedKeys, true);
    }

    public Optional<List<Offer>> best(Collection<Offer> available, Set<String> usedKeys, boolean allowThree) {
        var sorted = available.stream().sorted(Comparator.comparingLong(Offer::id)).toList();
        for (int length = 2; length <= (allowThree ? 3 : 2); length++) {
            List<Offer> best = null;
            for (Offer start : sorted) {
                var path = new ArrayList<Offer>(3);
                path.add(start);
                best = search(sorted, usedKeys, path, length, best);
            }
            if (best != null) return Optional.of(best);
        }
        return Optional.empty();
    }

    private List<Offer> search(List<Offer> all, Set<String> used, List<Offer> path,
                               int length, List<Offer> best) {
        Offer start = path.get(0);
        Offer last = path.get(path.size() - 1);
        if (path.size() == length) {
            if (MatchPolicy.wants(last, start) && !used.contains(MatchPolicy.key(path))
                    && (best == null || MatchPolicy.RANK.compare(path, best) < 0)) {
                return List.copyOf(path);
            }
            return best;
        }
        for (Offer next : all) {
            // Only the lowest ID can start a cycle, avoiding rotations.
            if (next.id() <= start.id() || next.owner() == start.owner() || !MatchPolicy.wants(last, next)) continue;
            path.add(next);
            best = search(all, used, path, length, best);
            path.remove(path.size() - 1);
        }
        return best;
    }
}
