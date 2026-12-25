package com.incident;

import com.incident.detect.Anomaly;
import com.incident.detect.AnomalyDetector;
import com.incident.sim.ScenarioCatalog;
import com.incident.sim.ScenarioData;
import com.incident.sim.ScenarioDef;
import com.incident.sim.ScenarioSimulator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DetectorScenariosTest {

    private final ScenarioSimulator simulator = new ScenarioSimulator();
    private final AnomalyDetector detector = new AnomalyDetector();

    @Test
    void allTwentyScenariosDetectRootServiceAnomalies() {
        List<ScenarioDef> defs = ScenarioCatalog.all();
        assertEquals(20, defs.size());
        for (ScenarioDef def : defs) {
            ScenarioData data = simulator.generate(def.index());
            List<Anomaly> anomalies = detector.detect(data.metrics());
            assertFalse(anomalies.isEmpty(), "场景 " + def.index() + " 应有异常");
            assertTrue(anomalies.stream().anyMatch(a -> a.service().equals(def.rootService())),
                    "场景 " + def.index() + " 根因服务 " + def.rootService() + " 应被检出");
            assertTrue(anomalies.stream().allMatch(a -> a.service().equals(def.rootService())),
                    "场景 " + def.index() + " 不应有假阳性: " + anomalies.stream().map(Anomaly::service).distinct().toList());
        }
        System.out.println("[B1] 20/20 场景根因异常检出，零假阳性");
    }

    @Test
    void simulatorIsDeterministicBySeed() {
        ScenarioData a = simulator.generate(7);
        ScenarioData b = simulator.generate(7);
        assertEquals(a.metrics(), b.metrics(), "同 seed 指标逐值相同");
        assertEquals(a.logs(), b.logs());
        assertEquals(a.changes(), b.changes());
    }

    @Test
    void deployScenariosCarryChangeEvent() {
        long deployCount = ScenarioCatalog.all().stream().filter(ScenarioDef::deployChange).count();
        assertEquals(5, deployCount);
        for (ScenarioDef def : ScenarioCatalog.all()) {
            if (def.deployChange()) {
                ScenarioData data = simulator.generate(def.index());
                assertFalse(data.changes().isEmpty(), "deploy 场景应有变更记录");
                assertEquals(def.rootService(), data.changes().get(0).service());
            }
        }
    }
}
