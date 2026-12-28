package com.incident.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/** Spring Cloud OpenFeign 客户端：从 trace-observatory 拉慢 trace 做事故交叉验证 */
@FeignClient(name = "trace-observatory", url = "${incident.trace.url:http://127.0.0.1:9400}")
public interface TraceClient {

    @GetMapping("/api/traces")
    List<TraceSummary> recentTraces(@RequestParam("limit") int limit);

    @GetMapping("/api/traces/{traceId}/critical-path")
    Map<String, Object> criticalPath(@PathVariable("traceId") String traceId);

    record TraceSummary(String traceId, long startTs, int totalMs, int spanCount,
                        String slowestService, String slowestOperation, int slowestMs) {
    }
}
