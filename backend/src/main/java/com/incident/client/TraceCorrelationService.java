package com.incident.client;

import com.incident.agent.Evidence;
import com.incident.agent.ToolResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 事故 ↔ 调用链 交叉验证：通过 Feign 调 trace-observatory 的慢 trace。
 * 不可达时返回结构化降级（不阻断事故调查）。
 */
@Slf4j
@Service
public class TraceCorrelationService {

    public record SlowTrace(String traceId, int totalMs, String slowestService,
                            String slowestOperation, int slowestMs, int slowPct) {
    }

    private final TraceClient traceClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public TraceCorrelationService(TraceClient traceClient) {
        this.traceClient = traceClient;
    }

    public List<SlowTrace> slowTraces(int limit) {
        List<TraceClient.TraceSummary> list = traceClient.recentTraces(20);
        List<SlowTrace> out = new ArrayList<>();
        for (TraceClient.TraceSummary t : list) {
            int total = Math.max(1, t.totalMs());
            int pct = (int) Math.round(100.0 * t.slowestMs() / total);
            if (pct >= 40) {
                out.add(new SlowTrace(t.traceId(), t.totalMs(), t.slowestService(),
                        t.slowestOperation(), t.slowestMs(), pct));
            }
        }
        out.sort((a, b) -> Integer.compare(b.slowestMs(), a.slowestMs()));
        return out.size() > limit ? out.subList(0, limit) : out;
    }

    /** Agent 工具用：返回 observation JSON + evidence（ref=trace:{id}） */
    public ToolResult toolResult(int limit) {
        try {
            List<SlowTrace> traces = slowTraces(limit);
            List<Evidence> evs = new ArrayList<>();
            for (SlowTrace t : traces) {
                evs.add(new Evidence("trace:" + t.traceId(), "trace",
                        "trace #" + t.traceId().substring(Math.max(0, t.traceId().length() - 8))
                                + " total=" + t.totalMs() + "ms slowest=" + t.slowestService() + "·"
                                + t.slowestOperation() + " " + t.slowestMs() + "ms（" + t.slowPct() + "%）"));
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("slows", traces);
            out.put("note", traces.isEmpty() ? "trace-observatory 暂无明显慢 trace" : "来自 trace-observatory 的慢 trace");
            return new ToolResult(mapper.writeValueAsString(out), evs);
        } catch (Exception e) {
            log.warn("[trace-correlation] trace-observatory 不可达: {}", e.getMessage());
            return new ToolResult("{\"error\":\"trace-observatory 不可达: " + e.getMessage() + "\"}", List.of());
        }
    }

    /** REST 快照：不可达返回 available=false 而不是 500 */
    public Map<String, Object> snapshot(int limit) {
        Map<String, Object> out = new LinkedHashMap<>();
        try {
            out.put("available", true);
            out.put("traces", slowTraces(limit));
        } catch (Exception e) {
            out.put("available", false);
            out.put("error", "trace-observatory 不可达: " + e.getMessage());
            out.put("traces", List.of());
        }
        return out;
    }
}
