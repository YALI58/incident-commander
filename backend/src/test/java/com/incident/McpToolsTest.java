package com.incident;

import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mcptest;DB_CLOSE_DELAY=-1",
        "incident.llm.api-key="
})
class McpToolsTest {

    @Autowired List<McpServerFeatures.SyncToolSpecification> specs;
    @Autowired IncidentService incidents;

    @Test
    void mcpToolsExposeAndCallHandlerReturnsRealMetrics() {
        List<String> names = specs.stream().map(s -> s.tool().name()).toList();
        assertTrue(names.containsAll(List.of("get_metrics", "get_logs", "get_changes", "get_slow_traces")),
                "四个 MCP 工具应注册: " + names);
        assertTrue(specs.stream().allMatch(s -> Boolean.TRUE.equals(s.tool().annotations().readOnlyHint())),
                "全部工具应为只读标注");

        Incident inc = incidents.simulate(0);
        var spec = specs.stream().filter(s -> s.tool().name().equals("get_metrics")).findFirst().orElseThrow();
        CallToolResult r = spec.callHandler().apply(null,
                new CallToolRequest("get_metrics", Map.of("service", "gateway", "incidentId", inc.id())));
        assertFalse(Boolean.TRUE.equals(r.isError()), "调用不应报错");
        String text = ((TextContent) r.content().get(0)).text();
        assertTrue(text.contains("p99_ms") && text.contains("\"anomalous\":true"), "应返回真实指标: " + text);
        System.out.println("[mcp] tools=" + names + " | get_metrics preview: " + text.substring(0, 120));
    }
}
