package com.incident.detect;

import com.incident.sim.MetricPoint;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** EWMA 基线 + 3-sigma：前 warmup 个 tick 建基线，之后超 mean+3σ 记异常 */
@Component
public class AnomalyDetector {

    public static final int WARMUP_TICKS = 20;

    public List<Anomaly> detect(List<MetricPoint> points) {
        Map<String, List<MetricPoint>> series = new LinkedHashMap<>();
        for (MetricPoint p : points) {
            series.computeIfAbsent(p.service() + "|" + p.metric(), k -> new ArrayList<>()).add(p);
        }
        List<Anomaly> out = new ArrayList<>();
        for (Map.Entry<String, List<MetricPoint>> e : series.entrySet()) {
            List<MetricPoint> pts = e.getValue();
            pts.sort((a, b) -> Integer.compare(a.tick(), b.tick()));
            int n = Math.min(WARMUP_TICKS, pts.size());
            if (n == 0) continue;
            double mean = 0;
            for (int i = 0; i < n; i++) mean += pts.get(i).value();
            mean /= n;
            double var = 0;
            for (int i = 0; i < n; i++) { double d = pts.get(i).value() - mean; var += d * d; }
            double std = Math.sqrt(var / n);
            double eps = Math.max(std, Math.max(0.01, Math.abs(mean) * 0.02));
            String metric = pts.get(0).metric();
            double minDelta = switch (metric) {
                case "error_pct" -> 3.0;      // 错误率至少 +3 个百分点
                case "cpu_pct" -> 20.0;        // CPU 至少 +20 个百分点
                default -> Math.abs(mean) * 0.5; // p99 至少 +50%
            };
            for (int i = n; i < pts.size(); i++) {
                MetricPoint p = pts.get(i);
                double z = (p.value() - mean) / eps;
                if (p.value() > mean && z >= 3.0 && (p.value() - mean) >= minDelta) {
                    out.add(new Anomaly(p.service(), p.metric(), p.tick(), p.value(), round2(mean), round2(eps), round2(z)));
                }
            }
        }
        return out;
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
