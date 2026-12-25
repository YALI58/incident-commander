package com.incident.incident;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public class IncidentStore {

    private final JdbcTemplate jdbc;

    public IncidentStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS incidents (
                  id VARCHAR(64) PRIMARY KEY,
                  scenario_id INT,
                  title VARCHAR(255),
                  affected_services VARCHAR(512),
                  start_tick INT,
                  anomaly_count INT,
                  ground_truth_service VARCHAR(64),
                  created_at VARCHAR(40)
                )""");
    }

    public void save(Incident incident, String groundTruthService) {
        jdbc.update("MERGE INTO incidents (id, scenario_id, title, affected_services, start_tick, anomaly_count, ground_truth_service, created_at) KEY(id) VALUES (?,?,?,?,?,?,?,?)",
                incident.id(), incident.scenarioId(), incident.title(),
                String.join(",", incident.affectedServices()), incident.startTick(),
                incident.anomalyCount(), groundTruthService, incident.createdAt());
    }

    public List<Map<String, Object>> list() {
        return jdbc.queryForList("SELECT id, scenario_id, title, affected_services, start_tick, anomaly_count, ground_truth_service, created_at FROM incidents ORDER BY created_at DESC");
    }

    public Map<String, Object> find(String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM incidents WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
