package com.wjlogistics.backend.shared.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {

    @GetMapping("/info")
    public Map<String, String> getSystemInfo() {
        return Map.of(
            "application", "WJ LOGISTICS",
            "description", "Intelligent Transport Solutions",
            "version", "0.0.1-SNAPSHOT"
        );
    }
}