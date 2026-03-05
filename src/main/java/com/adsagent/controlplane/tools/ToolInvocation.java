package com.adsagent.controlplane.tools;

import com.fasterxml.jackson.databind.JsonNode;

public record ToolInvocation(String action, JsonNode parameters) {
}
