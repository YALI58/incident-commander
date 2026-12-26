package com.incident.agent;

import java.util.List;

public record Conclusion(String rootCause, double confidence, List<Evidence> evidence, String summary,
                         int steps, boolean degraded, String degradeReason, long elapsedMs,
                         int llmCalls, long promptTokens, long completionTokens, List<Step> trace) {

    public record Step(int step, String action, String args, String observation, long tsMs) {
    }
}
