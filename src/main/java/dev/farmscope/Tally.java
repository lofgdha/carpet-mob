package dev.farmscope;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Counts things by key. */
final class Tally<K> {
    private final Map<K, Long> counts = new HashMap<>();
    private long total;

    void add(K key, long amount) {
        counts.merge(key, amount, Long::sum);
        total += amount;
    }

    long total() {
        return total;
    }

    int size() {
        return counts.size();
    }

    List<Map.Entry<K, Long>> top(int limit) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<K, Long>comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    void clear() {
        counts.clear();
        total = 0;
    }

    /** 72000 game ticks are one hour at 20 TPS. */
    static double perHour(long amount, long ticks) {
        return ticks <= 0 ? 0 : amount * 72000.0 / ticks;
    }
}
