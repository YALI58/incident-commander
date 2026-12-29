package com.incident.web;

import com.incident.sentinel.SentinelService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class SentinelController {

    private final SentinelService sentinelService;

    public SentinelController(SentinelService sentinelService) {
        this.sentinelService = sentinelService;
    }

    @GetMapping("/sentinel")
    public Map<String, Object> sentinel() {
        return sentinelService.runAll();
    }
}
