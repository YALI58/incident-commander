package com.incident.web;

import com.incident.agent.AgentEventBus;
import com.incident.agent.Conclusion;
import com.incident.agent.IncidentAgent;
import com.incident.agent.ObservabilityService;
import com.incident.cache.RedisCache;
import com.incident.client.TraceCorrelationService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AgentController {

    private final IncidentAgent agent;
    private final AgentEventBus bus;
    private final ObservabilityService observability;
    private final RedisCache cache;
    private final TraceCorrelationService traceCorrelation;

    public AgentController(IncidentAgent agent, AgentEventBus bus, ObservabilityService observability,
                           RedisCache cache, TraceCorrelationService traceCorrelation) {
        this.agent = agent;
        this.bus = bus;
        this.observability = observability;
        this.cache = cache;
        this.traceCorrelation = traceCorrelation;
    }

    /** 事故 ↔ 调用链交叉验证（Feign 调 trace-observatory；不可达返回 available=false） */
    @GetMapping("/incidents/{id}/trace-correlation")
    public Map<String, Object> traceCorrelation(@PathVariable("id") String id,
                                               @RequestParam(value = "limit", defaultValue = "5") int limit) {
        return traceCorrelation.snapshot(limit);
    }

    @PostMapping("/incidents/{id}/investigate")
    public Conclusion investigate(@PathVariable("id") String id,
                                  @RequestParam(value = "refresh", defaultValue = "false") boolean refresh) {
        return agent.investigate(id, refresh);
    }

    @GetMapping("/cache/stats")
    public Map<String, Object> cacheStats() {
        return cache.stats();
    }

    @GetMapping("/incidents/{id}/result")
    public ResponseEntity<Conclusion> result(@PathVariable("id") String id) {
        Conclusion c = agent.result(id);
        return c == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(c);
    }

    @GetMapping(value = "/incidents/{id}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable("id") String id) {
        return bus.subscribe(id);
    }

    @GetMapping("/observability")
    public Map<String, Object> observability() {
        return observability.summary();
    }
}
