package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.metrics.PerformanceMetrics;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/internal/metrics")
@RequiresRoles(SchoolRoles.ADMIN)
public class PerformanceMetricsController {
    private final PerformanceMetrics metrics;

    public PerformanceMetricsController(PerformanceMetrics metrics) {
        this.metrics = metrics;
    }

    @GetMapping
    public Map<String, Object> metrics() {
        return metrics.snapshot();
    }
}
