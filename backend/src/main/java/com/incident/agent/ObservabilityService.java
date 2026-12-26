package com.incident.agent;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class ObservabilityService {

    private final List<Map<String, Object>> runs = new CopyOnWriteArrayList<>();

    public void record(String incidentId, String scenarioId, Conclusion c) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("incidentId", incidentId);
        r.put("scenario", scenarioId);
        r.put("rootCause", c.rootCause());
        r.put("confidence", c.confidence());
        r.put("steps", c.steps());
        r.put("llmCalls", c.llmCalls());
        r.put("promptTokens", c.promptTokens());
        r.put("completionTokens", c.completionTokens());
        r.put("elapsedMs", c.elapsedMs());
        r.put("degraded", c.degraded());
        r.put("degradeReason", c.degradeReason());
        runs.add(r);
    }

    public Map<String, Object> summary() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("runs", runs.size());
        out.put("degraded", runs.stream().filter(r -> Boolean.TRUE.equals(r.get("degraded"))).count());
        out.put("llmCalls", runs.stream().mapToInt(r -> ((Number) r.get("llmCalls")).intValue()).sum());
        out.put("promptTokens", runs.stream().mapToLong(r -> ((Number) r.get("promptTokens")).longValue()).sum());
        out.put("completionTokens", runs.stream().mapToLong(r -> ((Number) r.get("completionTokens")).longValue()).sum());
        double avg = runs.stream().mapToLong(r -> ((Number) r.get("elapsedMs")).longValue()).average().orElse(0);
        out.put("avgElapsedMs", Math.round(avg));
        out.put("detail", runs);
        return out;
    }
}
