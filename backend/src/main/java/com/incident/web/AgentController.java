package com.incident.web;

import com.incident.agent.AgentEventBus;
import com.incident.agent.Conclusion;
import com.incident.agent.IncidentAgent;
import com.incident.agent.ObservabilityService;
import com.incident.cache.RedisCache;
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

    public AgentController(IncidentAgent agent, AgentEventBus bus, ObservabilityService observability, RedisCache cache) {
        this.agent = agent;
        this.bus = bus;
        this.observability = observability;
        this.cache = cache;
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
