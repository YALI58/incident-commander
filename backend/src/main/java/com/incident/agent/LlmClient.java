package com.incident.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** OpenAI 兼容 /chat/completions 客户端：超时 + 重试×2 指数退避；无 key 时 available()=false */
@Slf4j
@Component
public class LlmClient {

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${incident.llm.base-url:https://integrate.api.nvidia.com/v1}")
    private String baseUrl;
    @Value("${incident.llm.api-key:}")
    private String apiKey;
    @Value("${incident.llm.model:qwen/qwen4-35b-a3b}")
    private String model;
    @Value("${incident.llm.timeout-ms:30000}")
    private long timeoutMs;

    public record LlmResponse(String content, long promptTokens, long completionTokens, int retries) {
    }

    public boolean available() {
        return apiKey != null && !apiKey.isBlank();
    }

    public LlmResponse chat(List<Map<String, Object>> messages) {
        Exception last = null;
        for (int attempt = 0; attempt <= 2; attempt++) {
            try {
                Map<String, Object> body = Map.of(
                        "model", model, "messages", messages, "temperature", 0.1, "max_tokens", 900);
                HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                        .timeout(Duration.ofMillis(timeoutMs))
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                        .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode() + ": " + abbreviate(resp.body()));
                JsonNode node = mapper.readTree(resp.body());
                String content = node.path("choices").path(0).path("message").path("content").asText("");
                long pt = node.path("usage").path("prompt_tokens").asLong(0);
                long ct = node.path("usage").path("completion_tokens").asLong(0);
                return new LlmResponse(content, pt, ct, attempt);
            } catch (Exception e) {
                last = e;
                log.warn("[llm] 调用失败 attempt={}: {}", attempt + 1, e.getMessage());
                if (attempt < 2) {
                    try { Thread.sleep(500L * (attempt + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                }
            }
        }
        throw new IllegalStateException("LLM 调用失败: " + (last == null ? "unknown" : last.getMessage()), last);
    }

    private static String abbreviate(String s) { return s.length() <= 200 ? s : s.substring(0, 200) + "..."; }
}
