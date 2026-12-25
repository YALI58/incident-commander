package com.incident.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ScenarioCatalog {

    public static final String[] SERVICES = {"gateway", "order", "payment", "inventory", "db"};
    public static final String[] METRICS = {"p99_ms", "error_pct", "cpu_pct"};
    private static final Map<String, String> LOG_KEYWORDS = Map.of(
            "gateway", "upstream timeout",
            "order", "order state conflict",
            "payment", "payment gateway circuit open",
            "inventory", "stock lock timeout",
            "db", "connection pool exhausted");
    private static final String[] TYPES = {"latency", "errors", "cpu", "deploy"};

    private ScenarioCatalog() {}

    public static List<ScenarioDef> all() {
        List<ScenarioDef> list = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String svc = SERVICES[i % SERVICES.length];
            String type = TYPES[i % TYPES.length];
            String metric = switch (type) {
                case "latency" -> "p99_ms";
                case "errors" -> "error_pct";
                case "cpu" -> "cpu_pct";
                default -> "p99_ms";
            };
            int inject = 25 + (i % 5);
            int duration = 10 + (i % 3) * 5;
            list.add(new ScenarioDef(i, "sc-" + String.format("%02d", i),
                    svc + " " + type + " incident", svc, metric, type,
                    LOG_KEYWORDS.get(svc), "deploy".equals(type), inject, duration, 1000L + i));
        }
        return list;
    }

    public static ScenarioDef get(int index) {
        return all().get(index);
    }
}
