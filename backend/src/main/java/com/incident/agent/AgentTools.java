package com.incident.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incident.cache.RedisCache;
import com.incident.client.TraceCorrelationService;
import com.incident.sim.*;
import org.springframework.stereotype.Component;

import java.util.*;

/** Agent 工具集：metrics / logs / changes / runbook。每个返回值自带 evidence ref */
@Component
public class AgentTools {

    private static final int WARMUP = 20;
    private static final Map<String, String> RUNBOOKS = Map.of(
            "gateway", "upstream timeout → 检查下游超时 / 上游连接数 / 重试风暴",
            "order", "order state conflict → 并发下单状态机竞态：核对事务边界与幂等键",
            "payment", "payment gateway circuit open → 支付网关熔断：查下游错误率与重试",
            "inventory", "stock lock timeout → 库存锁超时：查热点 SKU 锁竞争与死锁",
            "db", "connection pool exhausted → 连接池耗尽：查连接泄漏 / 慢查询 / 池大小");
    private final ObjectMapper mapper = new ObjectMapper();
    private final RedisCache cache;
    private final TraceCorrelationService traceCorrelation;

    public AgentTools(RedisCache cache, TraceCorrelationService traceCorrelation) {
        this.cache = cache;
        this.traceCorrelation = traceCorrelation;
    }

    /** 通过 Spring Cloud OpenFeign 调 trace-observatory，拉最近慢 trace 做交叉验证 */
    public ToolResult getSlowTraces(int limit) {
        return traceCorrelation.toolResult(limit <= 0 ? 5 : limit);
    }

    public ToolResult getMetrics(ScenarioData data, String service) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<Evidence> evs = new ArrayList<>();
        for (String metric : ScenarioCatalog.METRICS) {
            List<MetricPoint> pts = data.metrics().stream()
                    .filter(p -> p.service().equals(service) && p.metric().equals(metric))
                    .sorted(Comparator.comparingInt(MetricPoint::tick)).toList();
            if (pts.isEmpty()) continue;
            double base = pts.stream().limit(WARMUP).mapToDouble(MetricPoint::value).average().orElse(0);
            MetricPoint peak = pts.stream().skip(WARMUP).max(Comparator.comparingDouble(MetricPoint::value)).orElse(pts.get(0));
            boolean anomalous = switch (metric) {
                case "error_pct" -> peak.value() - base >= 3.0;
                case "cpu_pct" -> peak.value() - base >= 20.0;
                default -> peak.value() >= base * 1.5;
            };
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("baseline", round2(base));
            m.put("peak", round2(peak.value()));
            m.put("peakTick", peak.tick());
            m.put("anomalous", anomalous);
            if (anomalous) {
                String ref = "metric:" + service + ":" + metric + "@" + peak.tick();
                m.put("ref", ref);
                evs.add(new Evidence(ref, "metric",
                        service + " " + metric + " peak=" + peak.value() + " vs baseline=" + round2(base) + " @tick " + peak.tick()));
            }
            out.put(metric, m);
        }
        return new ToolResult(toJson(out), evs);
    }

    public ToolResult getLogs(ScenarioData data, String service) {
        List<Map<String, Object>> rows = new ArrayList<>();
        List<Evidence> evs = new ArrayList<>();
        Map<String, Integer> firstTick = new LinkedHashMap<>();
        for (LogEntry l : data.logs()) {
            if (!l.service().equals(service)) continue;
            if (firstTick.putIfAbsent(l.message(), l.tick()) == null) {
                String ref = "log:" + service + "@" + l.tick();
                rows.add(Map.of("tick", l.tick(), "level", l.level(), "message", l.message(), "ref", ref));
                evs.add(new Evidence(ref, "log", l.message()));
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("service", service);
        out.put("entries", rows);
        if (rows.isEmpty()) out.put("note", "该服务无异常日志");
        return new ToolResult(toJson(out), evs);
    }

    public ToolResult getChanges(ScenarioData data) {
        List<Map<String, Object>> rows = new ArrayList<>();
        List<Evidence> evs = new ArrayList<>();
        for (ChangeEntry c : data.changes()) {
            String ref = "change:" + c.service() + "@" + c.tick();
            rows.add(Map.of("tick", c.tick(), "service", c.service(), "change", c.change(), "operator", c.operator(), "ref", ref));
            evs.add(new Evidence(ref, "change", c.service() + " " + c.change() + " @tick " + c.tick()));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("changes", rows);
        if (rows.isEmpty()) out.put("note", "近期无变更记录");
        return new ToolResult(toJson(out), evs);
    }

    public ToolResult getRunbook(String service) {
        String cacheKey = "runbook:" + service;
        String cached = cache.getString(cacheKey);
        String text = cached != null ? cached
                : RUNBOOKS.getOrDefault(service, "未知服务排查手册：先看指标峰值，再查日志与最近变更");
        if (cached == null) cache.put(cacheKey, text, java.time.Duration.ofHours(1));
        String ref = "runbook:" + service;
        Map<String, Object> out = Map.of("service", service, "runbook", text, "ref", ref);
        return new ToolResult(toJson(out), List.of(new Evidence(ref, "runbook", text)));
    }

    private String toJson(Object o) {
        try { return mapper.writeValueAsString(o); } catch (Exception e) { return String.valueOf(o); }
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
