package com.hmdm.rest.resource.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Only expose the device's complete snapshot for the configuration currently assigned to it. */
public final class LiveConfigOutcomes {
    private static final ObjectMapper JSON = new ObjectMapper();
    private LiveConfigOutcomes() {}

    public static JsonNode read(String telemetry, String revision) {
        if (telemetry == null || revision == null) return null;
        try {
            JsonNode result = JSON.readTree(telemetry).path("configOutcomes");
            JsonNode outcomes = result.path("outcomes");
            if (!revision.equals(result.path("revision").asText()) || !outcomes.isObject()) return null;
            java.util.Iterator<JsonNode> values = outcomes.elements();
            while (values.hasNext()) if (!values.next().isTextual()) return null;
            return result;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean hasDeferred(JsonNode result) {
        java.util.Iterator<JsonNode> values = result.path("outcomes").elements();
        while (values.hasNext()) if (values.next().asText().startsWith("deferred:")) return true;
        return false;
    }
}
