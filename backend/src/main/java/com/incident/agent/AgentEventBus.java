package com.incident.agent;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class AgentEventBus {

    private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final Map<String, List<String>> history = new ConcurrentHashMap<>();

    public void publish(String incidentId, String type, String payloadJson) {
        String event = "{\"type\":\"" + type + "\"," + payloadJson.substring(1); // payloadJson starts with '{'
        history.computeIfAbsent(incidentId, k -> new CopyOnWriteArrayList<>()).add(event);
        for (SseEmitter e : emitters.getOrDefault(incidentId, List.of())) {
            try { e.send(event); } catch (IOException ex) { e.completeWithError(ex); }
        }
    }

    public SseEmitter subscribe(String incidentId) {
        SseEmitter emitter = new SseEmitter(0L);
        for (String h : history.getOrDefault(incidentId, List.of())) {
            try { emitter.send(h); } catch (IOException ignored) { }
        }
        emitters.computeIfAbsent(incidentId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(incidentId, emitter));
        emitter.onTimeout(() -> remove(incidentId, emitter));
        return emitter;
    }

    private void remove(String incidentId, SseEmitter emitter) {
        List<SseEmitter> list = emitters.get(incidentId);
        if (list != null) list.remove(emitter);
    }
}
