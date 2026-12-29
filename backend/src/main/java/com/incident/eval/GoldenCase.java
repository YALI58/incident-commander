package com.incident.eval;

public record GoldenCase(String id, int scenarioId, String rootService, String faultType,
                         String expectedLogKeyword, String groundTruthSource) {
}
