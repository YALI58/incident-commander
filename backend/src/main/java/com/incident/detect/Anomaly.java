package com.incident.detect;

public record Anomaly(String service, String metric, int tick, double value,
                      double mean, double std, double z) {
}
