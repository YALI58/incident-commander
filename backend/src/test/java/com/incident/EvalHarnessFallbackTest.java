package com.incident;

import com.incident.eval.EvalHarness;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:evaltest;DB_CLOSE_DELAY=-1",
        "incident.llm.api-key=",
        "eval.report-dir=target/eval-reports"
})
class EvalHarnessFallbackTest {

    @Autowired
    EvalHarness harness;

    @Test
    void heuristicEvalGetsFullMarksOnGoldenSet() {
        Map<String, Object> report = harness.run(0);
        @SuppressWarnings("unchecked")
        Map<String, Object> s = (Map<String, Object>) report.get("summary");
        assertEquals(20, s.get("scenarios"));
        assertEquals(100.0, ((Number) s.get("hitRate")).doubleValue(), "no-key 启发式应 20/20");
        assertEquals(100.0, ((Number) s.get("degradedRate")).doubleValue());
        assertEquals(100.0, ((Number) s.get("evidenceCompleteRate")).doubleValue());
        System.out.println("[B3] 评测 summary = " + s);
    }
}
