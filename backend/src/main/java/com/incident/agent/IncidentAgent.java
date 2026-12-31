package com.incident.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incident.cache.RedisCache;
import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import com.incident.sim.ScenarioCatalog;
import com.incident.sim.ScenarioData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class IncidentAgent {

    private static final int MAX_STEPS = 8;

    private final IncidentService incidentService;
    private final LlmClient llm;
    private final AgentTools tools;
    private final HeuristicAgent heuristic;
    private final AgentEventBus bus;
    private final ObservabilityService observability;
    private final RedisCache cache;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Conclusion> results = new ConcurrentHashMap<>();

    public IncidentAgent(IncidentService incidentService, LlmClient llm, AgentTools tools,
                         HeuristicAgent heuristic, AgentEventBus bus, ObservabilityService observability,
                         RedisCache cache) {
        this.incidentService = incidentService;
        this.llm = llm;
        this.tools = tools;
        this.heuristic = heuristic;
        this.bus = bus;
        this.observability = observability;
        this.cache = cache;
    }

    public Conclusion investigate(String incidentId) {
        return investigate(incidentId, false);
    }

    public Conclusion investigate(String incidentId, boolean refresh) {
        String cacheKey = "incident:conclusion:" + incidentId;
        if (!refresh) {
            Conclusion cached = cache.get(cacheKey, Conclusion.class);
            if (cached != null) {
                log.info("[agent] 命中 Redis 结论缓存 incident={}", incidentId);
                results.put(incidentId, cached);
                bus.publish(incidentId, "conclusion",
                        "{\"rootCause\":\"" + esc(cached.rootCause()) + "\",\"confidence\":" + cached.confidence()
                                + ",\"degraded\":" + cached.degraded() + ",\"cached\":true}");
                return cached;
            }
        }
        Incident inc = incidentService.get(incidentId);
        ScenarioData data = incidentService.data(incidentId);
        if (inc == null || data == null) throw new IllegalArgumentException("事故不存在或已过期: " + incidentId);
        long start = System.currentTimeMillis();
        bus.publish(incidentId, "investigation_start",
                "{\"incidentId\":\"" + incidentId + "\",\"title\":\"" + esc(inc.title()) + "\"}");

        Conclusion c;
        if (!llm.available()) {
            c = heuristic.conclude(data, inc.anomalies(), "no-api-key", start, 0, 0, 0);
        } else {
            c = investigateWithLlm(incidentId, inc, data, start);
        }
        results.put(incidentId, c);
        cache.put(cacheKey, c, Duration.ofMinutes(30));
        observability.record(incidentId, String.valueOf(inc.scenarioId()), c);
        bus.publish(incidentId, "conclusion",
                "{\"rootCause\":\"" + esc(c.rootCause()) + "\",\"confidence\":" + c.confidence()
                        + ",\"degraded\":" + c.degraded() + ",\"evidenceCount\":" + c.evidence().size() + "}");
        return c;
    }

    /** forceHeuristic 回归专用：直走启发式拿根因，不写缓存/不覆盖正式结论/不推 SSE */
    public Conclusion investigateHeuristicOnly(String incidentId) {
        Incident inc = incidentService.get(incidentId);
        ScenarioData data = incidentService.data(incidentId);
        if (inc == null || data == null) throw new IllegalArgumentException("事故不存在或已过期: " + incidentId);
        long start = System.currentTimeMillis();
        return heuristic.conclude(data, inc.anomalies(), "heuristic-direct", start, 0, 0, 0);
    }

    public Conclusion result(String incidentId) {
        return results.get(incidentId);
    }

    private Conclusion investigateWithLlm(String incidentId, Incident inc, ScenarioData data, long start) {
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt(inc)));
        messages.add(Map.of("role", "user", "content", "开始调查。"));
        Map<String, Evidence> registry = new LinkedHashMap<>();
        List<Conclusion.Step> trace = new ArrayList<>();
        int llmCalls = 0;
        long pt = 0, ct = 0;
        try {
            for (int step = 1; step <= MAX_STEPS; step++) {
                LlmClient.LlmResponse resp = llm.chat(messages);
                llmCalls++;
                pt += resp.promptTokens();
                ct += resp.completionTokens();
                String content = resp.content();
                log.info("[agent] step={} content={}", step, abbreviate(content).replace("\n", " "));
                JsonNode j = parseJson(content);
                String action = j.path("action").asText("");
                JsonNode args = j.path("args");
                bus.publish(incidentId, "agent_step",
                        "{\"step\":" + step + ",\"action\":\"" + esc(action) + "\"}");

                if ("conclude".equals(action)) {
                    String root = j.path("rootCause").asText("");
                    List<Evidence> ev = collectEvidence(j.path("evidence"), registry);
                    boolean validRoot = Arrays.asList(ScenarioCatalog.SERVICES).contains(root);
                    if (ev.isEmpty() || !validRoot) {
                        trace.add(new Conclusion.Step(step, "invalid_conclude", "{}", "rejected", now()));
                        messages.add(Map.of("role", "assistant", "content", content));
                        messages.add(Map.of("role", "user",
                                "content", "结论无效：rootCause 必须是服务名之一（gateway/order/payment/inventory/db），且 evidence 的 ref 必须来自工具返回。请继续调查。"));
                        continue;
                    }
                    double conf = Math.min(0.95, 0.35 + 0.12 * ev.size());
                    String summary = j.path("summary").asText("");
                    return new Conclusion(root, round2(conf), ev, summary, step, false, null,
                            System.currentTimeMillis() - start, llmCalls, pt, ct, trace);
                }

                ToolResult tr = execTool(action, args, data);
                tr.evidence().forEach(e -> registry.putIfAbsent(e.ref(), e));
                String obs = abbreviate(tr.observation());
                trace.add(new Conclusion.Step(step, action, args.toString(), obs, now()));
                messages.add(Map.of("role", "assistant", "content", content));
                messages.add(Map.of("role", "user", "content", "observation: " + obs));
                bus.publish(incidentId, "agent_observation",
                        "{\"step\":" + step + ",\"action\":\"" + esc(action) + "\",\"evidenceAdded\":" + tr.evidence().size() + "}");
            }
            log.warn("[agent] 达到最大步数 {} 仍无有效结论，降级启发式", MAX_STEPS);
            return heuristic.conclude(data, inc.anomalies(), "max-steps", start, llmCalls, pt, ct);
        } catch (Exception e) {
            log.warn("[agent] LLM 调查失败，降级启发式: {}", e.getMessage());
            return heuristic.conclude(data, inc.anomalies(), "llm-failed: " + abbreviate(e.getMessage()), start, llmCalls, pt, ct);
        }
    }

    private String systemPrompt(Incident inc) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是 AI 事故指挥官，正在调查一起生产事故。\n");
        sb.append("事故: ").append(inc.title()).append("\n");
        sb.append("异常起始 tick: ").append(inc.startTick()).append("（tick 0-59，每秒一个点）\n");
        sb.append("检测到的异常点（服务 / 指标 / tick / 值 / z）:\n");
        int n = 0;
        for (var a : inc.anomalies()) {
            if (n++ >= 12) break;
            sb.append("  - ").append(a.service()).append(" / ").append(a.metric())
                    .append(" / tick=").append(a.tick()).append(" / value=").append(a.value())
                    .append(" / z=").append(a.z()).append("\n");
        }
        sb.append("""
                \n可用工具（一次只输出一个 JSON）:
                {"action":"get_metrics","args":{"service":"xxx"}}
                {"action":"get_logs","args":{"service":"xxx"}}
                {"action":"get_changes","args":{}}
                {"action":"get_runbook","args":{"service":"xxx"}}
                {"action":"get_slow_traces","args":{"limit":5}}
                结论格式:
                {"action":"conclude","rootCause":"服务名","summary":"一句话根因","evidence":[{"ref":"证据 ref"}]}
                规则:
                1. 异常点列表已给出候选服务——直接查该服务的 metrics/logs/changes 后即可下结论，不要遍历其它服务
                2. 先调用工具收集证据，再下结论；证据 ref 必须逐字来自工具返回的 "ref" 字段
                3. rootCause 必须是五个服务名之一: gateway / order / payment / inventory / db
                3.1 可用 get_slow_traces 从调用链观测台拉慢 trace 交叉验证；其 ref 以 trace: 开头
                4. 最多 5 步内必须给出结论
                5. 只输出一个 JSON，不要解释、不要代码块
                """);
        return sb.toString();
    }

    private ToolResult execTool(String action, JsonNode args, ScenarioData data) {
        String service = args.path("service").asText(data.def().rootService());
        return switch (action) {
            case "get_metrics" -> tools.getMetrics(data, service);
            case "get_logs" -> tools.getLogs(data, service);
            case "get_changes" -> tools.getChanges(data);
            case "get_runbook" -> tools.getRunbook(service);
            case "get_slow_traces" -> tools.getSlowTraces(args.path("limit").asInt(5));
            default -> new ToolResult("{\"error\":\"unknown action: " + action + "\"}", List.of());
        };
    }

    private List<Evidence> collectEvidence(JsonNode evNode, Map<String, Evidence> registry) {
        List<Evidence> out = new ArrayList<>();
        if (evNode != null && evNode.isArray()) {
            for (JsonNode item : evNode) {
                String ref = item.isObject() ? item.path("ref").asText("") : item.asText("");
                Evidence e = registry.get(ref);
                if (e != null) out.add(e);
            }
        }
        return out;
    }

    private JsonNode parseJson(String raw) {
        int start = raw.indexOf('{');
        if (start < 0) throw new IllegalStateException("模型输出无 JSON: " + abbreviate(raw));
        int depth = 0;
        boolean inStr = false, esc = false;
        for (int i = start; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (esc) { esc = false; continue; }
            if (c == '\\') { esc = true; continue; }
            if (c == '"') inStr = !inStr;
            if (inStr) continue;
            if (c == '{') depth++;
            if (c == '}') {
                depth--;
                if (depth == 0) {
                    try { return mapper.readTree(raw.substring(start, i + 1)); }
                    catch (Exception e) { throw new IllegalStateException("JSON 解析失败: " + e.getMessage()); }
                }
            }
        }
        throw new IllegalStateException("JSON 不完整: " + abbreviate(raw));
    }

    private static boolean isService(String s) { return Arrays.asList(ScenarioCatalog.SERVICES).contains(s); }
    private static long now() { return System.currentTimeMillis(); }
    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    private static String abbreviate(String s) {
        if (s == null) return "";
        return s.length() <= 1200 ? s : s.substring(0, 1200) + "...";
    }
    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
