package com.nsapi.niceschoolapi.common.cache;

import com.nsapi.niceschoolapi.entity.User;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * Caches the role/menu projection used by Shiro authorization checks. The
 * owning service clears it after every account or role mutation.
 */
@Component
public class UserAuthorizationCache {
    private static final long TTL_NANOS = 60L * 1_000_000_000L;

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final LongAdder hits = new LongAdder();
    private final LongAdder misses = new LongAdder();

    public User getOrLoad(String userId, Supplier<User> loader) {
        long now = System.nanoTime();
        Entry existing = entries.get(userId);
        if (existing != null && now - existing.createdAtNanos < TTL_NANOS) {
            hits.increment();
            return existing.user;
        }
        misses.increment();
        Entry loaded = entries.compute(userId, (key, current) -> {
            long currentTime = System.nanoTime();
            if (current != null && currentTime - current.createdAtNanos < TTL_NANOS) {
                hits.increment();
                return current;
            }
            User user = loader.get();
            return user == null ? null : new Entry(user, currentTime);
        });
        return loaded == null ? null : loaded.user;
    }

    public void clear() {
        entries.clear();
    }

    public Map<String, Long> stats() {
        return Map.of("entries", (long) entries.size(), "hits", hits.sum(), "misses", misses.sum());
    }

    private record Entry(User user, long createdAtNanos) {
    }
}
