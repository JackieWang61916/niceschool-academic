package com.nsapi.niceschoolapi.academic;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Profile("!test")
@EnableScheduling
@ConditionalOnProperty(name="school.seat-recovery",matchIfMissing=true)
public class SeatRecovery {
    private static final Logger LOG=LoggerFactory.getLogger(SeatRecovery.class);
    private final SeatQueue queue;
    private final Set<SeatQueue.Pool> pending=ConcurrentHashMap.newKeySet();

    public SeatRecovery(SeatQueue queue) { this.queue=queue; }

    @TransactionalEventListener
    public void released(SeatQueue.Pool pool) { pending.add(pool); }

    // Covers restart, capacity increases and re-opening a window without a second drop.
    @Scheduled(fixedDelay=60000,initialDelay=15000)
    public void recover() { pending.addAll(queue.backlog()); }

    @Scheduled(fixedDelay=1000,initialDelay=1000)
    public void drain() {
        for (var pool:Set.copyOf(pending)) {
            if (!pending.remove(pool)) continue;
            try {
                // Bound time spent per pool so a very long queue cannot starve other courses.
                for (int n=0;n<32 && queue.advance(pool);n++) if (n==31) pending.add(pool);
            } catch (RuntimeException error) {
                LOG.warn("候补处理暂缓，下一轮将重试 term={} course={}",pool.term(),pool.cid(),error);
            }
        }
    }
}
