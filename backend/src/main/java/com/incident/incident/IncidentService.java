package com.incident.incident;

import com.incident.detect.Anomaly;
import com.incident.detect.AnomalyDetector;
import com.incident.sim.ScenarioData;
import com.incident.sim.ScenarioDef;
import com.incident.sim.ScenarioSimulator;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class IncidentService {

    private final ScenarioSimulator simulator;
    private final AnomalyDetector detector;
    private final IncidentStore store;
    private final Map<String, Incident> cache = new ConcurrentHashMap<>();
    private volatile String latestId;

    public IncidentService(ScenarioSimulator simulator, AnomalyDetector detector, IncidentStore store) {
        this.simulator = simulator;
        this.detector = detector;
        this.store = store;
    }

    public Incident simulate(int scenarioId) {
        ScenarioData data = simulator.generate(scenarioId);
        List<Anomaly> anomalies = detector.detect(data.metrics());
        ScenarioDef def = data.def();
        LinkedHashSet<String> affected = new LinkedHashSet<>();
        int startTick = Integer.MAX_VALUE;
        for (Anomaly a : anomalies) {
            affected.add(a.service());
            startTick = Math.min(startTick, a.tick());
        }
        int start = anomalies.isEmpty() ? 0 : startTick;
        Incident incident = new Incident(UUID.randomUUID().toString(), scenarioId, def.title(),
                new ArrayList<>(affected), start, anomalies.size(), Instant.now().toString(),
                anomalies, data);
        cache.put(incident.id(), incident);
        latestId = incident.id();
        try {
            store.save(incident, def.rootService());
        } catch (Exception ignored) {
            // 落库失败不阻断：内存仍可查（GATE：Rollback）
        }
        return incident;
    }

    public Incident get(String id) {
        Incident inc = cache.get(id);
        if (inc != null) return inc;
        Map<String, Object> row = store.find(id);
        if (row == null) return null;
        return new Incident(String.valueOf(row.get("ID")), ((Number) row.get("SCENARIO_ID")).intValue(),
                String.valueOf(row.get("TITLE")),
                List.of(String.valueOf(row.get("AFFECTED_SERVICES")).split(",")),
                ((Number) row.get("START_TICK")).intValue(),
                ((Number) row.get("ANOMALY_COUNT")).intValue(),
                String.valueOf(row.get("CREATED_AT")), List.of(), null);
    }

    public List<Map<String, Object>> list() {
        return store.list();
    }

    public String latestId() {
        return latestId;
    }

    public ScenarioData data(String id) {
        Incident inc = cache.get(id);
        return inc == null ? null : inc.data();
    }
}
