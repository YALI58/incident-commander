package com.incident;

import com.incident.client.TraceCorrelationService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:feigntest;DB_CLOSE_DELAY=-1",
        "incident.llm.api-key="
})
class FeignTraceTest {

    @Autowired TraceCorrelationService svc;

    @Test
    void pullsSlowTracesFromTraceObservatoryViaFeign() {
        Assumptions.assumeTrue(reachable(), "trace-observatory :9400 未启动，跳过 Feign 联调用例");
        Map<String, Object> snap = svc.snapshot(5);
        assertEquals(true, snap.get("available"), "Feign 应能连上 trace-observatory: " + snap);
        @SuppressWarnings("unchecked")
        List<Object> traces = (List<Object>) snap.get("traces");
        assertNotNull(traces);
        assertFalse(traces.isEmpty(), "应拉到慢 trace: " + snap);
        System.out.println("[feign] 拉到慢 trace " + traces.size() + " 条, top=" + traces.get(0));
    }

    private static boolean reachable() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", 9400), 500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
