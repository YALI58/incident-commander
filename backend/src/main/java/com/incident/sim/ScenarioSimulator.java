package com.incident.sim;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** 确定性故障场景模拟器：同 seed 逐值相同（评测基线可重放） */
@Component
public class ScenarioSimulator {

    private static final int TICKS = 60;
    private static final Map<String, Double> BASE_P99 = Map.of(
            "gateway", 45.0, "order", 80.0, "payment", 120.0, "inventory", 60.0, "db", 25.0);
    private static final Map<String, Double> BASE_ERR = Map.of(
            "gateway", 0.8, "order", 0.5, "payment", 0.5, "inventory", 0.5, "db", 0.4);

    public ScenarioData generate(int scenarioIndex) {
        ScenarioDef def = ScenarioCatalog.get(scenarioIndex);
        Random rnd = new Random(def.seed());
        List<MetricPoint> metrics = new ArrayList<>();
        List<LogEntry> logs = new ArrayList<>();
        List<ChangeEntry> changes = new ArrayList<>();

        boolean faulting;
        for (int t = 0; t < TICKS; t++) {
            faulting = t >= def.injectTick() && t < def.injectTick() + def.duration();
            for (String svc : ScenarioCatalog.SERVICES) {
                double p99 = BASE_P99.get(svc) * (0.88 + rnd.nextDouble() * 0.24);
                double err = BASE_ERR.get(svc) * (0.5 + rnd.nextDouble());
                double cpu = 25 + rnd.nextDouble() * 10;
                if (faulting && svc.equals(def.rootService())) {
                    switch (def.faultType()) {
                        case "latency" -> p99 += 400 + rnd.nextDouble() * 250;
                        case "errors" -> err += 12 + rnd.nextDouble() * 5;
                        case "cpu" -> cpu += 40 + rnd.nextDouble() * 15;
                        case "deploy" -> { p99 += 300 + rnd.nextDouble() * 200; err += 8 + rnd.nextDouble() * 4; }
                        default -> { }
                    }
                    logs.add(new LogEntry(t, svc, "ERROR",
                            svc + " " + def.logKeyword() + " at tick=" + t));
                }
                metrics.add(new MetricPoint(svc, "p99_ms", t, round2(p99)));
                metrics.add(new MetricPoint(svc, "error_pct", t, round2(err)));
                metrics.add(new MetricPoint(svc, "cpu_pct", t, round2(cpu)));
            }
        }
        if (def.deployChange()) {
            changes.add(new ChangeEntry(Math.max(0, def.injectTick() - 1), def.rootService(),
                    "deploy v2.3.1 (config change)", "ci-bot"));
        }
        return new ScenarioData(def, metrics, logs, changes);
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    public int ticks() { return TICKS; }
}
