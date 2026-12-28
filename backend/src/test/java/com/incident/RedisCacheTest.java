package com.incident;

import com.incident.agent.Conclusion;
import com.incident.agent.IncidentAgent;
import com.incident.cache.RedisCache;
import com.incident.incident.Incident;
import com.incident.incident.IncidentService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rediscachetest;DB_CLOSE_DELAY=-1",
        "incident.llm.api-key="
})
class RedisCacheTest {

    @Autowired IncidentService incidentService;
    @Autowired IncidentAgent agent;
    @Autowired RedisCache cache;

    @Test
    void secondInvestigationHitsRedisCache() {
        Assumptions.assumeTrue(cache.available(), "本地 Redis 不可用，跳过缓存用例");
        Incident inc = incidentService.simulate(5);
        Conclusion c1 = agent.investigate(inc.id());
        Map<String, Object> s1 = cache.stats();
        Conclusion c2 = agent.investigate(inc.id());
        Map<String, Object> s2 = cache.stats();
        assertEquals(c1.rootCause(), c2.rootCause());
        assertTrue(((Number) s2.get("hits")).longValue() > ((Number) s1.get("hits")).longValue(),
                "第二次 investigate 应命中 Redis 结论缓存: " + s1 + " -> " + s2);
        Conclusion c3 = agent.investigate(inc.id(), true);
        assertEquals(c1.rootCause(), c3.rootCause());
        System.out.println("[redis] cache stats before=" + s1 + " after=" + s2);
    }
}
