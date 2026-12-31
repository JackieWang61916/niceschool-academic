package com.nsapi.niceschoolapi.academic;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.sql.Connection;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.Assert.*;

/** A read-only observer outside Hikari. InnoDB counters are instance-wide; lock samples are schema-scoped. */
final class EnrollmentMonitor {
    static final int INTERVAL_MS=250;
    private final JdbcTemplate sql;
    private final HikariDataSource pool;
    private final String schema;
    private final int first, last, capacity;
    private final Map<String,Long> origins=new TreeMap<>();
    private final LongSummaryStatistics jdbcQueue=new LongSummaryStatistics();
    private final LongSummaryStatistics rowQueue=new LongSummaryStatistics();
    private int samples, inconsistent, peakSeats, peakActive, jdbcBusySamples, lockSamples;
    private long maxGapMs,previous,start,minute;
    private final List<Map<String,Long>> checkpoints=new ArrayList<>();

    EnrollmentMonitor(Connection connection, HikariDataSource pool, String schema, int first, int courses, int capacity)
            throws Exception {
        if (!schema.matches("ns_http_[a-f0-9]{32}")) throw new IllegalArgumentException("Not a disposable campus");
        connection.setCatalog(schema);
        connection.setReadOnly(true);
        sql=new JdbcTemplate(new SingleConnectionDataSource(connection,true));
        sql.setQueryTimeout(5);
        assertEquals(schema,sql.queryForObject("select database()",String.class));
        this.pool=pool;
        this.schema=schema;
        this.first=first;
        this.last=first+courses-1;
        this.capacity=capacity;
    }

    private Map<String,Long> counters() {
        Map<String,Long> values=new TreeMap<>();
        sql.query("""
                select name,count from information_schema.innodb_metrics
                where status='enabled' and name in ('lock_row_lock_waits','lock_row_lock_time','lock_deadlocks','lock_timeouts')
                """,r->{values.put(r.getString(1),r.getLong(2));});
        assertEquals("Dedicated MySQL needs enabled InnoDB metrics",4,values.size());
        return values;
    }

    // Leave cumulative checkpoints in the local report so the per-minute deltas can be recomputed.
    private void checkpoint(long elapsed,Map<String,Long> values) {
        checkpoints.add(Map.of("elapsedMs",elapsed,"samples",(long)samples,
                "jdbcQueueSum",jdbcQueue.getSum(),"lockQueueSum",rowQueue.getSum(),
                "waitCount",values.get("lock_row_lock_waits"),"waitMs",values.get("lock_row_lock_time")));
    }

    private void sample() {
        long now=System.nanoTime();
        if (previous!=0) maxGapMs=Math.max(maxGapMs,TimeUnit.NANOSECONDS.toMillis(now-previous));
        previous=now;
        var mx=pool.getHikariPoolMXBean();
        peakActive=Math.max(peakActive,mx.getActiveConnections());
        int waiting=mx.getThreadsAwaitingConnection();
        jdbcQueue.accept(waiting);
        if (waiting>0) jdbcBusySamples++;

        // A waiting transaction can have several blocking edges. Count it only once per sample.
        var waiters=new HashSet<Long>();
        sql.query("""
                select distinct w.requesting_engine_transaction_id,l.object_name,l.index_name,l.lock_type
                from performance_schema.data_lock_waits w
                join performance_schema.data_locks l on w.engine=l.engine and w.requesting_engine_lock_id=l.engine_lock_id
                where l.object_schema=? and w.engine='INNODB'
                """,r->{
            if (waiters.add(r.getLong(1))) {
                String index=Objects.toString(r.getString(3),"(no index)");
                origins.merge(r.getString(2)+"."+index+" / "+r.getString(4),1L,Long::sum);
            }
        },schema);
        rowQueue.accept(waiters.size());
        if (!waiters.isEmpty()) lockSamples++;

        // Single non-locking consistent read: compare detail and cached counts in the same snapshot.
        int checked=sql.query("""
                select c.cselcount,c.cmaxcount,count(s.scid) as taken,count(distinct s.sid) as students
                from course c left join stu_course s on s.cid=c.cid and s.term_id=1 and s.is_del=0
                where c.cid between ? and ? group by c.cid
                """,(r,i)->{
            int taken=r.getInt("taken");
            peakSeats=Math.max(peakSeats,taken);
            if (r.getInt("cmaxcount")!=capacity || taken>capacity || r.getInt("cselcount")!=taken ||
                    r.getInt("students")!=taken) inconsistent++;
            return taken;
        },first,last).size();
        if (checked!=last-first+1) inconsistent++;
        samples++;
        long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
        if (elapsed/60000>minute) {
            minute=elapsed/60000;
            var values=counters();
            checkpoint(elapsed,values);
            System.out.printf("monitor: %ds, %d samples, %d seat anomalies, %d row waiters, %d awaiting JDBC%n",
                    elapsed/1000,samples,inconsistent,waiters.size(),waiting);
        }
    }

    @FunctionalInterface
    interface Run { void execute() throws Exception; }

    Map<String,Object> measure(Run workload) throws Exception {
        start=System.nanoTime();
        var before=counters();
        checkpoint(0,before);
        sample(); // Fail before generating load if the observer lacks privileges.
        var worker=Executors.newSingleThreadScheduledExecutor();
        var sampler=worker.scheduleWithFixedDelay(this::sample,INTERVAL_MS,INTERVAL_MS,TimeUnit.MILLISECONDS);
        try {
            workload.execute();
        } finally {
            sampler.cancel(false);
            worker.shutdown();
            if (!worker.awaitTermination(15,TimeUnit.SECONDS)) throw new IllegalStateException("Observer did not stop");
        }
        if (!sampler.isCancelled()) sampler.get(); // Surface a sampling failure, including the SQL cause.
        sample();
        var delta=counters();
        checkpoint(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start),delta);
        delta.replaceAll((k,v)->v-before.get(k));
        assertTrue("MySQL counters reset",delta.values().stream().allMatch(n->n>=0));
        var stats=new LinkedHashMap<String,Object>();
        stats.put("sampleDelayMs",INTERVAL_MS);
        stats.put("samples",samples);
        stats.put("maxSampleGapMs",maxGapMs);
        stats.put("poolLimit",pool.getMaximumPoolSize());
        stats.put("peakActive",peakActive);
        stats.put("peakJdbcQueue",jdbcQueue.getMax());
        stats.put("jdbcQueueSamples",jdbcBusySamples);
        stats.put("avgJdbcQueue",jdbcQueue.getAverage());
        stats.put("peakLockQueue",rowQueue.getMax());
        stats.put("avgLockQueue",rowQueue.getAverage());
        stats.put("lockQueueSamples",lockSamples);
        stats.put("waitingTransactionSamples",origins);
        stats.put("peakSeatsPerCourse",peakSeats);
        stats.put("invalidSeatSamples",inconsistent);
        stats.put("innodb",delta);
        stats.put("checkpoints",checkpoints);
        return stats;
    }
}
