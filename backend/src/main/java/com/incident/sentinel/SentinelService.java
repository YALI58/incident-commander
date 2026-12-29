package com.incident.sentinel;

import com.incident.agent.ObservabilityService;
import com.incident.cache.RedisCache;
import com.incident.eval.EvalHarness;
import com.incident.incident.IncidentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 事故哨兵：把「明天的事故」变成今天的先行指标。
 * 每项检查对应一类可预知的未来事故，各有阈值与告警级别（OK/WARN/ALARM）——
 * 目标不是等爆炸后修，而是在爆炸前置条件出现时就报警。
 */
@Slf4j
@Service
public class SentinelService {

    public record Check(String name, String status, String detail) {
    }

    private final EvalHarness evalHarness;
    private final ObservabilityService observability;
    private final com.incident.cache.RedisCache redisCache;
    private final IncidentService incidentService;
    private final com.incident.agent.IncidentAgent agent;

    public SentinelService(EvalHarness evalHarness, ObservabilityService observability,
                           com.incident.cache.RedisCache redisCache, IncidentService incidentService,
                           com.incident.agent.IncidentAgent agent) {
        this.evalHarness = evalHarness;
        this.observability = observability;
        this.redisCache = redisCache;
        this.incidentService = incidentService;
        this.agent = agent;
    }

    public Map<String, Object> runAll() {
        List<Check> checks = new ArrayList<>();
        checks.add(evalRegression());
        checks.add(upstreamStability());
        checks.add(cacheHealth());
        checks.add(feignHealth());

        String overall = "OK";
        for (Check c : checks) {
            if (c.status().equals("ALARM")) { overall = "ALARM"; break; }
            if (c.status().equals("WARN")) overall = "WARN";
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("overall", overall);
        out.put("evaluatedAt", java.time.Instant.now().toString());
        out.put("checks", checks);
        log.info("[sentinel] overall={} checks={}", overall, checks.size());
        return out;
    }

    /** 未来事故①：评测回归被改坏（检测器/Agent/评测集回归）→ 当天就能发现 */
    private Check evalRegression() {
        try {
            Map<String, Object> r = evalHarness.run(0, true);
            @SuppressWarnings("unchecked")
            Map<String, Object> s = (Map<String, Object>) r.get("summary");
            double hitRate = ((Number) s.get("hitRate")).doubleValue();
            if (hitRate < 100.0) return new Check("eval-regression", "ALARM",
                    "启发式回归命中率 " + hitRate + "% < 100%（上次基线 100%）——检测器/评测集被改坏");
            return new Check("eval-regression", "OK", "启发式回归 " + hitRate + "% 全中");
        } catch (Exception e) {
            return new Check("eval-regression", "ALARM", "评测执行失败: " + e.getMessage());
        }
    }

    /** 未来事故②：上游 LLM 持续不稳 → 降级率飙升（用户先于告警感知） */
    private Check upstreamStability() {
        Map<String, Object> s = observability.summary();
        long runs = ((Number) s.getOrDefault("runs", 0)).longValue();
        long degraded = ((Number) s.getOrDefault("degraded", 0)).longValue();
        if (runs == 0) return new Check("upstream-stability", "OK", "暂无调查记录");
        double rate = 100.0 * degraded / runs;
        if (rate >= 60) return new Check("upstream-stability", "ALARM", "降级率 " + rate + "%（" + degraded + "/" + runs + "）——上游异常");
        if (rate >= 30) return new Check("upstream-stability", "WARN", "降级率 " + rate + "%，建议查 NIM 状态");
        return new Check("upstream-stability", "OK", "降级率 " + rate + "%");
    }

    /** 未来事故③：Redis 旁路失效 → 全部回源，延迟上升 */
    private Check cacheHealth() {
        boolean ok = redisCache.available();
        return ok ? new Check("cache-health", "OK", "Redis 旁路可用")
                  : new Check("cache-health", "WARN", "Redis 不可用，缓存旁路失效（延迟将上升）");
    }

    /** 未来事故⑤：跨服务联动失联（Feign 对端下线） */
    private Check feignHealth() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", 9400), 500);
            return new Check("feign-health", "OK", "trace-observatory 可达");
        } catch (Exception e) {
            return new Check("feign-health", "WARN", "trace-observatory :9400 不可达（get_slow_traces 将降级）");
        }
    }
}
