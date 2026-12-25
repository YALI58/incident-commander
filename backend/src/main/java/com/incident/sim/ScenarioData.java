package com.incident.sim;

import java.util.List;

public record ScenarioData(ScenarioDef def, List<MetricPoint> metrics, List<LogEntry> logs, List<ChangeEntry> changes) {
}
