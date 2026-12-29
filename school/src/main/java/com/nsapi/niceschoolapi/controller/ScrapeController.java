package com.nsapi.niceschoolapi.controller;

import com.nsapi.niceschoolapi.common.metrics.PerformanceMetrics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
public class ScrapeController {
    private final byte[] credential;
    private final PerformanceMetrics metrics;
    public ScrapeController(@Value("${school.metrics.token:}") String token,PerformanceMetrics metrics) {
        this.metrics=metrics;
        credential=token.isBlank() || token.length()<32 ? null : ("Bearer "+token).getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping(value="/internal/scrape",produces="text/plain; version=0.0.4; charset=utf-8")
    public ResponseEntity<String> scrape(@RequestHeader(value="Authorization",required=false) String header) {
        if (credential==null) return ResponseEntity.notFound().build();
        if (header==null || !MessageDigest.isEqual(credential,header.getBytes(StandardCharsets.UTF_8)))
            return ResponseEntity.status(401).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(metrics.prometheus());
    }
}
