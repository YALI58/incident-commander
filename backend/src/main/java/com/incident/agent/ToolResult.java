package com.incident.agent;

import java.util.List;

public record ToolResult(String observation, List<Evidence> evidence) {
}
