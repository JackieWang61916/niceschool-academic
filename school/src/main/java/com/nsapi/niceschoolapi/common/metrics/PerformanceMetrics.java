package com.nsapi.niceschoolapi.common.metrics;

import com.zaxxer.hikari.HikariDataSource;
import com.nsapi.niceschoolapi.common.cache.MenuVisibilityCache;
import com.nsapi.niceschoolapi.common.cache.UserAuthorizationCache;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.RuntimeMXBean;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

@Component
public class PerformanceMetrics {
    private final DataSource dataSource;
    private final MenuVisibilityCache menuCache;
    private final UserAuthorizationCache authorizationCache;
    private final long startedAt = System.currentTimeMillis();
    private final ConcurrentHashMap<String, RequestStat> requests = new ConcurrentHashMap<>();

    public PerformanceMetrics(DataSource dataSource, MenuVisibilityCache menuCache,
                              UserAuthorizationCache authorizationCache) {
        this.dataSource = dataSource;
        this.menuCache = menuCache;
        this.authorizationCache = authorizationCache;
    }

    public void recordRequest(String path, int status, long durationNanos) {
        String key = path == null || path.isBlank() ? "<unknown>" : path;
        RequestStat stat = requests.computeIfAbsent(key, ignored -> new RequestStat());
        stat.count.increment();
        stat.totalNanos.add(durationNanos);
        if (status >= 400) stat.errors.increment();
        stat.maxNanos.accumulateMax(durationNanos);
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("uptimeMs", System.currentTimeMillis() - startedAt);
        result.put("jvm", jvm());
        result.put("datasource", datasource());
        result.put("caches", Map.of("menu", menuCache.stats(), "authorization", authorizationCache.stats()));
        result.put("requests", requestSnapshot());
        return result;
    }

    private Map<String, Object> jvm() {
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("heapUsedBytes", memory.getHeapMemoryUsage().getUsed());
        values.put("heapMaxBytes", memory.getHeapMemoryUsage().getMax());
        values.put("nonHeapUsedBytes", memory.getNonHeapMemoryUsage().getUsed());
        values.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        values.put("jvmUptimeMs", runtime.getUptime());
        return values;
    }

    private Map<String, Object> datasource() {
        Map<String, Object> values = new LinkedHashMap<>();
        if (dataSource instanceof HikariDataSource hikari) {
            values.put("active", hikari.getHikariPoolMXBean() == null ? null : hikari.getHikariPoolMXBean().getActiveConnections());
            values.put("idle", hikari.getHikariPoolMXBean() == null ? null : hikari.getHikariPoolMXBean().getIdleConnections());
            values.put("total", hikari.getHikariPoolMXBean() == null ? null : hikari.getHikariPoolMXBean().getTotalConnections());
            values.put("waiting", hikari.getHikariPoolMXBean() == null ? null : hikari.getHikariPoolMXBean().getThreadsAwaitingConnection());
            values.put("maximum", hikari.getMaximumPoolSize());
        }
        return values;
    }

    private List<Map<String, Object>> requestSnapshot() {
        List<Map<String, Object>> values = new ArrayList<>();
        requests.forEach((path, stat) -> {
            long count = stat.count.sum();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("path", path);
            row.put("count", count);
            row.put("errors", stat.errors.sum());
            row.put("avgMs", count == 0 ? 0d : stat.totalNanos.sum() / 1_000_000d / count);
            row.put("maxMs", stat.maxNanos.get() / 1_000_000d);
            values.add(row);
        });
        values.sort(Comparator.comparingLong(row -> -((Number) row.get("count")).longValue()));
        return values;
    }

    private static final class RequestStat {
        private final LongAdder count = new LongAdder();
        private final LongAdder errors = new LongAdder();
        private final LongAdder totalNanos = new LongAdder();
        private final AtomicMax maxNanos = new AtomicMax();
    }

    private static final class AtomicMax {
        private final java.util.concurrent.atomic.AtomicLong value = new java.util.concurrent.atomic.AtomicLong();
        void accumulateMax(long candidate) {
            value.getAndUpdate(previous -> Math.max(previous, candidate));
        }
        long get() { return value.get(); }
    }
}
