package com.nsapi.niceschoolapi.common.metrics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class PerformanceMetricsFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(PerformanceMetricsFilter.class);
    private final PerformanceMetrics metrics;
    private final long slowRequestNanos;

    public PerformanceMetricsFilter(PerformanceMetrics metrics,
                                    @Value("${school.metrics.slow-request-ms:500}") long slowRequestMs) {
        this.metrics = metrics;
        this.slowRequestNanos = Math.max(1, slowRequestMs) * 1_000_000L;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long started = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long duration = System.nanoTime() - started;
            metrics.recordRequest(request.getRequestURI(), response.getStatus(), duration);
            if (duration >= slowRequestNanos) {
                LOG.warn("slow request path={} status={} durationMs={}", request.getRequestURI(),
                        response.getStatus(), duration / 1_000_000d);
            }
        }
    }
}
