package com.incident.sim;

public record ScenarioDef(int index, String id, String title, String rootService,
                          String rootMetric, String faultType, String logKeyword,
                          boolean deployChange, int injectTick, int duration, long seed) {
}
