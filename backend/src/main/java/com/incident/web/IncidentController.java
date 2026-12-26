package com.incident.web;

import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import com.incident.sim.ScenarioCatalog;
import com.incident.sim.ScenarioData;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class IncidentController {

    private final IncidentService service;

    public IncidentController(IncidentService service) {
        this.service = service;
    }

    public record SimulateRequest(Integer scenarioId) {}

    @PostMapping("/incidents/simulate")
    public Map<String, Object> simulate(@RequestBody(required = false) SimulateRequest req) {
        int id = req == null || req.scenarioId() == null ? 0 : req.scenarioId();
        if (id < 0 || id >= 20) throw new IllegalArgumentException("scenarioId 0-19");
        Incident inc = service.simulate(id);
        return summary(inc);
    }

    @GetMapping("/incidents")
    public List<Map<String, Object>> list() {
        return service.list();
    }

    @GetMapping("/incidents/{id}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable("id") String id) {
        Incident inc = service.get(id);
        if (inc == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(summary(inc));
    }

    @GetMapping("/incidents/{id}/timeline")
    public ResponseEntity<Map<String, Object>> timeline(@PathVariable("id") String id) {
        ScenarioData data = service.data(id);
        if (data == null) return ResponseEntity.notFound().build();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("metrics", data.metrics());
        out.put("logs", data.logs());
        out.put("changes", data.changes());
        out.put("scenario", data.def().id());
        return ResponseEntity.ok(out);
    }

    @GetMapping("/scenarios")
    public List<Map<String, Object>> scenarios() {
        return ScenarioCatalog.all().stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", d.index());
            m.put("id", d.id());
            m.put("title", d.title());
            m.put("faultType", d.faultType());
            return m;
        }).toList();
    }

    private Map<String, Object> summary(Incident inc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", inc.id());
        m.put("scenarioId", inc.scenarioId());
        m.put("title", inc.title());
        m.put("affectedServices", inc.affectedServices());
        m.put("startTick", inc.startTick());
        m.put("anomalyCount", inc.anomalyCount());
        m.put("createdAt", inc.createdAt());
        m.put("anomalies", inc.anomalies());
        return m;
    }
}
