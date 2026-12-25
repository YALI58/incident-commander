package com.incident.sim;

public record MetricPoint(String service, String metric, int tick, double value) {
}
