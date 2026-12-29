package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.metrics.PerformanceMetrics;
import com.nsapi.niceschoolapi.controller.ScrapeController;
import org.junit.Test;

import java.util.UUID;
import static org.junit.Assert.*;

public class PerformanceMetricsTest {
    @Test
    public void rollingPercentilesExcludeOldSamplesAndRequireAnExplicitMachineCredential() {
        PerformanceMetrics metrics=new PerformanceMetrics(null,null,null);
        for (int i=0;i<512;i++) metrics.recordRequest("/api/students/{id}",200,5000000000L);
        for (int i=1;i<=512;i++) metrics.recordRequest("/api/students/{id}",i==1?500:200,i*1000000L);
        String body=metrics.prometheus();
        assertTrue(body.contains("school_latency_p95_ms{route=\"/api/students/{id}\"} 487.0"));
        assertTrue(body.contains("school_latency_p99_ms{route=\"/api/students/{id}\"} 507.0"));
        assertTrue(body.contains("school_http_errors_total{route=\"/api/students/{id}\"} 1"));
        assertEquals(404,new ScrapeController("",metrics).scrape(null).getStatusCode().value());
        String token=UUID.randomUUID().toString();
        var controller=new ScrapeController(token,metrics);
        assertEquals(401,controller.scrape("Bearer unknown").getStatusCode().value());
        var response=controller.scrape("Bearer "+token);
        assertEquals(200,response.getStatusCode().value());
        assertEquals("no-store",response.getHeaders().getCacheControl());
        String exported=response.getBody();
        assertNotNull(exported);
        // The request counters are stable. Heap use is re-sampled at scrape time.
        assertEquals(stableMetrics(body),stableMetrics(exported));
        assertTrue(exported.contains("school_requests_total{route=\"/api/students/{id}\"} 1024"));
    }

    private static java.util.List<String> stableMetrics(String output) {
        String metric="school_heap_bytes ";
        var heap=output.lines().filter(line->line.startsWith(metric)).toList();
        assertEquals(1,heap.size());
        assertTrue(Long.parseLong(heap.get(0).substring(metric.length()))>0);
        return output.lines().filter(line->!line.startsWith(metric)).toList();
    }
}
