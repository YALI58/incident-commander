package com.incident.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incident.agent.AgentTools;
import com.incident.agent.ToolResult;
import com.incident.client.TraceCorrelationService;
import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import com.incident.sim.ScenarioData;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP 工具集（全部只读）：get_metrics / get_logs / get_changes / get_slow_traces
 * <p>
 * 与 Agent 内部工具同源（AgentTools / TraceCorrelationService），外部任意 MCP 客户端
 * （Claude Desktop / Cursor / 其他 Agent）可通过 /mcp 接入同一事故数据进行调查
 */
@Configuration
public class IncidentMcpTools {

    private static final ToolAnnotations READ_ONLY = new ToolAnnotations(null, true, false, true, false, null);
    private final ObjectMapper mapper = new ObjectMapper();

    private static JsonSchema schema(Map<String, Map<String, Object>> props, List<String> required) {
        return new JsonSchema("object", new LinkedHashMap<>(props), required, false, null, null);
    }

    private static Map<String, Object> prop(String type, String description) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("description", description);
        return m;
    }

    private static CallToolResult ok(String text) {
        return CallToolResult.builder().content(List.of(new TextContent(text))).isError(false).build();
    }

    private static CallToolResult err(String msg) {
        return CallToolResult.builder().content(List.of(new TextContent(msg))).isError(true).build();
    }

    private static Map<String, Object> args(CallToolRequest req) {
        return req.arguments() != null ? req.arguments() : Map.of();
    }

    @Bean
    public McpServerFeatures.SyncToolSpecification getMetricsTool(IncidentService incidents, AgentTools tools) {
        Map<String, Map<String, Object>> props = new LinkedHashMap<>();
        props.put("service", prop("string", "服务名: gateway / order / payment / inventory / db"));
        props.put("incidentId", prop("string", "事故 ID（可选，缺省取最近一次模拟的事故）"));
        Tool tool = Tool.builder()
                .name("get_metrics")
                .description("查询事故中某服务的指标基线与峰值（p99_ms / error_pct / cpu_pct），返回异常标记与证据 ref")
                .inputSchema(schema(props, List.of("service")))
                .annotations(READ_ONLY)
                .build();
        return McpServerFeatures.SyncToolSpecification.builder().tool(tool)
                .callHandler((exchange, req) -> {
                    Map<String, Object> a = args(req);
                    ScenarioData data = resolve(incidents, a);
                    if (data == null) return err("没有可用事故，请先调用 POST /api/incidents/simulate 生成事故");
                    ToolResult tr = tools.getMetrics(data, String.valueOf(a.getOrDefault("service", "")));
                    return ok(tr.observation());
                }).build();
    }

    @Bean
    public McpServerFeatures.SyncToolSpecification getLogsTool(IncidentService incidents, AgentTools tools) {
        Map<String, Map<String, Object>> props = new LinkedHashMap<>();
        props.put("service", prop("string", "服务名: gateway / order / payment / inventory / db"));
        props.put("incidentId", prop("string", "事故 ID（可选，缺省取最近一次模拟的事故）"));
        Tool tool = Tool.builder()
                .name("get_logs")
                .description("查询事故中某服务的异常日志条目（含 tick、level、message 与证据 ref）")
                .inputSchema(schema(props, List.of("service")))
                .annotations(READ_ONLY)
                .build();
        return McpServerFeatures.SyncToolSpecification.builder().tool(tool)
                .callHandler((exchange, req) -> {
                    Map<String, Object> a = args(req);
                    ScenarioData data = resolve(incidents, a);
                    if (data == null) return err("没有可用事故，请先调用 POST /api/incidents/simulate 生成事故");
                    ToolResult tr = tools.getLogs(data, String.valueOf(a.getOrDefault("service", "")));
                    return ok(tr.observation());
                }).build();
    }

    @Bean
    public McpServerFeatures.SyncToolSpecification getChangesTool(IncidentService incidents, AgentTools tools) {
        Map<String, Map<String, Object>> props = new LinkedHashMap<>();
        props.put("incidentId", prop("string", "事故 ID（可选，缺省取最近一次模拟的事故）"));
        Tool tool = Tool.builder()
                .name("get_changes")
                .description("查询事故时间窗内的变更记录（部署/配置变更 + tick + 操作人）")
                .inputSchema(schema(props, List.of()))
                .annotations(READ_ONLY)
                .build();
        return McpServerFeatures.SyncToolSpecification.builder().tool(tool)
                .callHandler((exchange, req) -> {
                    ScenarioData data = resolve(incidents, args(req));
                    if (data == null) return err("没有可用事故，请先调用 POST /api/incidents/simulate 生成事故");
                    return ok(tools.getChanges(data).observation());
                }).build();
    }

    @Bean
    public McpServerFeatures.SyncToolSpecification getSlowTracesTool(TraceCorrelationService correlation) {
        Map<String, Map<String, Object>> props = new LinkedHashMap<>();
        props.put("limit", prop("integer", "返回条数，默认 5"));
        Tool tool = Tool.builder()
                .name("get_slow_traces")
                .description("通过 OpenFeign 调 trace-observatory 拉最近慢 trace（按 slowestMs 排序），用于事故交叉验证")
                .inputSchema(schema(props, List.of()))
                .annotations(READ_ONLY)
                .build();
        return McpServerFeatures.SyncToolSpecification.builder().tool(tool)
                .callHandler((exchange, req) -> {
                    int limit = 5;
                    Object l = args(req).get("limit");
                    if (l instanceof Number n) limit = n.intValue();
                    TraceCorrelationService corr = correlation;
                    return ok(corr.toolResult(limit).observation());
                }).build();
    }

    private static ScenarioData resolve(IncidentService incidents, Map<String, Object> a) {
        String incidentId = a.get("incidentId") == null ? null : String.valueOf(a.get("incidentId"));
        if (incidentId == null || incidentId.isBlank()) {
            String latest = incidents.latestId();
            if (latest == null) return null;
            incidentId = latest;
        }
        Incident inc = incidents.get(incidentId);
        if (inc == null) return null;
        return incidents.data(incidentId);
    }
}
