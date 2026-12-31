package com.nsapi.niceschoolapi.common.metrics;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.metrics.IMetricsTracker;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;

/** Fixed dimensions, no account IDs, parameters or raw SQL. Lock timings include JDBC round trips. */
@Component
public class EnrollmentTiming implements BeanPostProcessor {
    public enum Phase { CONNECTION, STUDENT_LOCK, CHECKS, SECTION_LOCK, COURSE_LOCK, COURSE_HELD, COUNT_SYNC }
    private final EnumMap<Phase,Series> data=new EnumMap<>(Phase.class);

    public EnrollmentTiming() { for (var key:Phase.values()) data.put(key,new Series()); }

    @Override public Object postProcessAfterInitialization(Object bean,String name) {
        if (bean instanceof HikariDataSource pool && pool.getMetricsTrackerFactory()==null && pool.getMetricRegistry()==null) {
            pool.setMetricsTrackerFactory((poolName,stats)->new IMetricsTracker() {
                @Override public void recordConnectionAcquiredNanos(long elapsed) {
                    data.get(Phase.CONNECTION).record(elapsed);
                }
            });
        }
        return bean;
    }

    public void elapsed(Phase key,long start) { data.get(key).record(System.nanoTime()-start); }
    public void untilCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        long acquired=System.nanoTime();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { elapsed(Phase.COURSE_HELD,acquired); }
        });
    }
    public Map<String,Map<String,Number>> snapshot() {
        Map<String,Map<String,Number>> result=new LinkedHashMap<>();
        data.forEach((phase,series)->result.put(phase.name().toLowerCase(Locale.ROOT),series.sample()));
        return result;
    }

    private static class Series {
        private final long[] recent=new long[2048];
        private int next, used;
        private long count, sum;

        synchronized void record(long nanos) {
            recent[next++]=nanos;
            if (next==recent.length) next=0;
            used=Math.min(used+1,recent.length);
            count++; sum+=nanos;
        }
        Map<String,Number> sample() {
            long[] copy;
            long n,total;
            synchronized (this) { copy=Arrays.copyOf(recent,used); n=count; total=sum; }
            Arrays.sort(copy);
            return Map.of("count",n,"avgMs",n==0?0:total/1e6/n,"p95Ms",
                    copy.length==0?0:copy[(int)Math.ceil(copy.length*.95)-1]/1e6);
        }
    }
}
