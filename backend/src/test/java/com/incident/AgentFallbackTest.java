package com.incident;

import com.incident.agent.Conclusion;
import com.incident.agent.IncidentAgent;
import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import com.incident.sim.ScenarioCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:agenttest;DB_CLOSE_DELAY=-1",
        "incident.llm.api-key="
})
class AgentFallbackTest {

    @Autowired
    IncidentService incidentService;

    @Autowired
    IncidentAgent agent;

    @Test
    void noKeyFallsBackToHeuristicAndStillGetsRootCause() {
        for (int i = 0; i < 20; i++) {
            Incident inc = incidentService.simulate(i);
            Conclusion c = agent.investigate(inc.id());
            assertTrue(c.degraded(), "no-key 应降级 heuristic");
            assertEquals("no-api-key", c.degradeReason());
            assertEquals(ScenarioCatalog.get(i).rootService(), c.rootCause(),
                    "场景 " + i + " 启发式根因应正确");
            assertTrue(c.evidence().size() >= 2, "证据应 ≥2 条");
            assertTrue(c.confidence() <= 0.95 && c.confidence() > 0);
        }
        System.out.println("[B2] 20/20 场景无 key 降级仍判对根因，证据 ≥2 条");
    }
}
