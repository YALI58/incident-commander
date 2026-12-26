package com.incident.web;

import com.incident.eval.EvalHarness;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/eval")
public class EvalController {

    private final EvalHarness harness;

    public EvalController(EvalHarness harness) {
        this.harness = harness;
    }

    @PostMapping("/run")
    public Map<String, Object> run(@RequestParam(value = "limit", required = false, defaultValue = "0") int limit) {
        return harness.run(limit);
    }

    @GetMapping("/latest")
    public ResponseEntity<Map<String, Object>> latest() {
        Map<String, Object> l = harness.latest();
        return l == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(l);
    }
}
