package com.incident.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incident.agent.Conclusion;
import com.incident.agent.IncidentAgent;
import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 评测 harness：20 场景 golden set → simulate → investigate → 命中率/证据完整率/降级率/耗时/tokens 落盘 */
@Slf4j
@Service
public class EvalHarness {

    private final IncidentService incidentService;
    private final IncidentAgent agent;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${eval.report-dir:./logs}")
    private String reportDir;

    private volatile Map<String, Object> latest;

    public EvalHarness(IncidentService incidentService, IncidentAgent agent) {
        this.incidentService = incidentService;
        this.agent = agent;
    }

    public Map<String, Object> latest() { return latest; }

    public List<GoldenCase> loadGolden() {
        List<GoldenCase> cases = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                new ClassPathResource("golden/scenarios.jsonl").getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                JsonNode n = mapper.readTree(t);
                cases.add(new GoldenCase(n.path("id").asText(), n.path("scenarioId").asInt(),
                        n.path("rootService").asText(), n.path("faultType").asText(),
                        n.path("expectedLogKeyword").asText(), n.path("groundTruthSource").asText("公开 SRE 反模式文档")));
            }
        } catch (Exception e) {
            throw new IllegalStateException("golden set 加载失败: " + e.getMessage(), e);
        }
        return cases;
    }

    public Map<String, Object> run(int limit) {
        return run(limit, false);
    }

    /** forceHeuristic=true 时绕过 LLM/缓存直走启发式：确定性、零成本，供哨兵日跑回归 */
    public Map<String, Object> run(int limit, boolean forceHeuristic) {
        List<GoldenCase> cases = loadGolden();
        if (limit > 0 && limit < cases.size()) cases = cases.subList(0, limit);

        List<Map<String, Object>> rows = new ArrayList<>();
        int hits = 0, evidenceOk = 0, degraded = 0;
        long elapsedSum = 0, promptTokens = 0, completionTokens = 0;
        int llmCalls = 0;
        for (GoldenCase g : cases) {
            Incident inc = incidentService.simulate(g.scenarioId());
            Conclusion c = forceHeuristic
                    ? agent.investigateHeuristicOnly(inc.id())
                    : agent.investigate(inc.id());
            boolean hit = g.rootService().equals(c.rootCause());
            boolean hasMetric = c.evidence().stream().anyMatch(e -> e.ref().startsWith("metric:" + g.rootService()));
            boolean hasLog = c.evidence().stream().anyMatch(e -> e.ref().startsWith("log:" + g.rootService()));
            boolean evOk = hasMetric && hasLog;
            if (hit) hits++;
            if (evOk) evidenceOk++;
            if (c.degraded()) degraded++;
            elapsedSum += c.elapsedMs();
            promptTokens += c.promptTokens();
            completionTokens += c.completionTokens();
            llmCalls += c.llmCalls();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", g.id());
            row.put("expected", g.rootService());
            row.put("got", c.rootCause());
            row.put("hit", hit);
            row.put("evidenceCount", c.evidence().size());
            row.put("evidenceComplete", evOk);
            row.put("confidence", c.confidence());
            row.put("degraded", c.degraded());
            row.put("degradeReason", c.degradeReason());
            row.put("elapsedMs", c.elapsedMs());
            row.put("llmCalls", c.llmCalls());
            row.put("steps", c.steps());
            row.put("promptTokens", c.promptTokens());
            row.put("completionTokens", c.completionTokens());
            row.put("groundTruthSource", g.groundTruthSource());
            rows.add(row);
            log.info("[eval] {} expected={} got={} hit={} evidence={} degraded={} {}ms", g.id(), g.rootService(), c.rootCause(), hit, c.evidence().size(), c.degraded(), c.elapsedMs());
        }

        int n = rows.size();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("scenarios", n);
        summary.put("hits", hits);
        summary.put("hitRate", n == 0 ? 0 : round2(hits * 100.0 / n));
        summary.put("evidenceComplete", evidenceOk);
        summary.put("evidenceCompleteRate", n == 0 ? 0 : round2(evidenceOk * 100.0 / n));
        summary.put("degraded", degraded);
        summary.put("degradedRate", n == 0 ? 0 : round2(degraded * 100.0 / n));
        summary.put("avgElapsedMs", n == 0 ? 0 : Math.round((double) elapsedSum / n));
        summary.put("llmCalls", llmCalls);
        summary.put("promptTokens", promptTokens);
        summary.put("completionTokens", completionTokens);
        summary.put("at", LocalDateTime.now().toString());

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("summary", summary);
        report.put("cases", rows);
        latest = report;
        writeReport(report);
        log.info("[eval] 完成: {}", summary);
        return report;
    }

    private void writeReport(Map<String, Object> report) {
        try {
            Path dir = Path.of(reportDir);
            Files.createDirectories(dir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            String json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(report);
            Files.writeString(dir.resolve("eval-" + stamp + ".json"), json, StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("eval-latest.json"), json, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("[eval] 报告落盘失败: {}", e.getMessage());
        }
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
