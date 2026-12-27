package com.nsapi.niceschoolapi.common.cache;

import com.nsapi.niceschoolapi.entity.ShowMenuVo;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * Short-lived per-user cache for the menu tree. Role and menu writes clear the
 * cache, while the TTL also limits the effect of changes made outside the app.
 */
@Component
public class MenuVisibilityCache {
    private static final long TTL_NANOS = 5L * 60L * 1_000_000_000L;

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final LongAdder hits = new LongAdder();
    private final LongAdder misses = new LongAdder();

    public List<ShowMenuVo> getOrLoad(String userId, Supplier<List<ShowMenuVo>> loader) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        long now = System.nanoTime();
        Entry existing = entries.get(userId);
        if (existing != null && now - existing.createdAtNanos < TTL_NANOS) {
            hits.increment();
            return existing.value;
        }
        misses.increment();
        Entry loaded = entries.compute(userId, (key, current) -> {
            long currentTime = System.nanoTime();
            if (current != null && currentTime - current.createdAtNanos < TTL_NANOS) {
                hits.increment();
                return current;
            }
            return new Entry(List.copyOf(loader.get()), currentTime);
        });
        return loaded.value;
    }

    public void clear() {
        entries.clear();
    }

    public Map<String, Long> stats() {
        return Map.of("entries", (long) entries.size(), "hits", hits.sum(), "misses", misses.sum());
    }

    private record Entry(List<ShowMenuVo> value, long createdAtNanos) {
    }
}
