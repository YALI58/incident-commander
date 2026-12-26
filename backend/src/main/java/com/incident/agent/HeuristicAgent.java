package com.incident.agent;

import com.incident.detect.Anomaly;
import com.incident.sim.ChangeEntry;
import com.incident.sim.LogEntry;
import com.incident.sim.ScenarioData;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class HeuristicAgent {

    public Conclusion conclude(ScenarioData data, List<Anomaly> anomalies, String reason, long startMs, int llmCalls,
                               long promptTokens, long completionTokens) {
        Map<String, List<Anomaly>> byService = anomalies.stream().collect(Collectors.groupingBy(Anomaly::service));
        String root = byService.entrySet().stream()
                .max(Comparator.comparingDouble(e -> e.getValue().stream().mapToDouble(Anomaly::z).sum()))
                .map(Map.Entry::getKey).orElse("unknown");

        List<Evidence> evidence = new ArrayList<>();
        List<Anomaly> rootAnoms = byService.getOrDefault(root, List.of());
        rootAnoms.stream().max(Comparator.comparingDouble(Anomaly::z)).ifPresent(a ->
                evidence.add(new Evidence("metric:" + a.service() + ":" + a.metric() + "@" + a.tick(), "metric",
                        a.service() + " " + a.metric() + " peak=" + a.value() + " vs baseline=" + a.mean() + " z=" + a.z())));
        data.logs().stream().filter(l -> l.service().equals(root)).findFirst().ifPresent(l ->
                evidence.add(new Evidence("log:" + l.service() + "@" + l.tick(), "log", l.message())));
        data.changes().stream().filter(c -> c.service().equals(root)).findFirst().ifPresent(c ->
                evidence.add(new Evidence("change:" + c.service() + "@" + c.tick(), "change", c.service() + " " + c.change())));
        evidence.add(new Evidence("runbook:" + root, "runbook", "runbook for " + root));

        double confidence = Math.min(0.95, 0.35 + 0.12 * evidence.size());
        String summary = "启发式推断（" + reason + "）：根因指向 " + root + "，依据 " + evidence.size() + " 条证据";
        return new Conclusion(root, round2(confidence), evidence, summary, 0, true, reason,
                System.currentTimeMillis() - startMs, llmCalls, promptTokens, completionTokens, List.of());
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
