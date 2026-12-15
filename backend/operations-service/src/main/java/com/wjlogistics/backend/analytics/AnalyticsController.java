package com.wjlogistics.backend.analytics;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService service;

    public AnalyticsController(AnalyticsService service) {
        this.service = service;
    }

    @GetMapping("/operations")
    public ResponseEntity<OperationalAnalytics> operations() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.snapshot());
    }
}
