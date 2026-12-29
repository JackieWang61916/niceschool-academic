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
        assertEquals(body,controller.scrape("Bearer "+token).getBody());
    }
}
