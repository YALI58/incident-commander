package com.incident.sim;

public record LogEntry(int tick, String service, String level, String message) {
}
