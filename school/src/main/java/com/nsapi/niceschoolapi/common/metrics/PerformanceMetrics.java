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
    @org.springframework.beans.factory.annotation.Autowired
    private EnrollmentTiming enrollment;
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
        if (key.length()>128 || (requests.size()>=256 && !requests.containsKey(key))) key="<other>";
        RequestStat stat = requests.computeIfAbsent(key, ignored -> new RequestStat());
        stat.observe(durationNanos);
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
        if (enrollment!=null) result.put("phases",enrollment.snapshot());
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

    public Map<String, Object> datasource() {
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
            long[] sample=stat.sample();
            java.util.Arrays.sort(sample);
            row.put("sampleSize",sample.length);
            row.put("p50Ms",quantile(sample,0.50));
            row.put("p95Ms",quantile(sample,0.95));
            row.put("p99Ms",quantile(sample,0.99));
            values.add(row);
        });
        values.sort(Comparator.comparingLong(row -> -((Number) row.get("count")).longValue()));
        return values;
    }

    private static double quantile(long[] sorted,double p) {
        return sorted.length==0?0:sorted[(int)Math.ceil(p*sorted.length)-1]/1_000_000d;
    }

    /** Expose only aggregated route templates. No query values, identifiers or request bodies. */
    public String prometheus() {
        StringBuilder out=new StringBuilder();
        for (var row:requestSnapshot()) {
            String path=String.valueOf(row.get("path")).replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n");
            String label="{route=\""+path+"\"} ";
            out.append("school_requests_total").append(label).append(row.get("count")).append('\n');
            out.append("school_http_errors_total").append(label).append(row.get("errors")).append('\n');
            for (String q:List.of("p50","p95","p99"))
                out.append("school_latency_").append(q).append("_ms").append(label).append(row.get(q+"Ms")).append('\n');
        }
        datasource().forEach((key,val)->{
            if (val instanceof Number) out.append("school_db_").append(key).append(' ').append(val).append('\n');
        });
        out.append("school_heap_bytes ").append(jvm().get("heapUsedBytes")).append('\n');
        if (enrollment!=null) enrollment.snapshot().forEach((phase,values)->{
            String label="{phase=\""+phase+"\"} ";
            out.append("school_phase_samples_total").append(label).append(values.get("count")).append('\n');
            out.append("school_phase_p95_ms").append(label).append(values.get("p95Ms")).append('\n');
        });
        return out.toString();
    }

    private static final class RequestStat {
        private final long[] samples=new long[512];
        private int position=0;
        private int used=0;

        synchronized void observe(long nanos) {
            samples[position]=nanos;
            position=(position+1)%samples.length;
            used=Math.min(used+1,samples.length);
        }
        synchronized long[] sample() { return java.util.Arrays.copyOf(samples,used); }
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
