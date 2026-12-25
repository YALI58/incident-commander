package com.incident.sim;

public record ChangeEntry(int tick, String service, String change, String operator) {
}
