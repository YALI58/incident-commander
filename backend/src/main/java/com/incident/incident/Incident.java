package com.incident.incident;

import com.incident.detect.Anomaly;
import com.incident.sim.ScenarioData;

import java.time.Instant;
import java.util.List;

public record Incident(String id, int scenarioId, String title, List<String> affectedServices,
                       int startTick, int anomalyCount, String createdAt,
                       List<Anomaly> anomalies, ScenarioData data) {
}
