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
        java.util.Iterator<java.util.Map.Entry<String, JsonNode>> fields = result.path("outcomes").fields();
        while (fields.hasNext()) {
            java.util.Map.Entry<String, JsonNode> field = fields.next();
            String value = field.getValue().asText();
            boolean missingRestriction = field.getKey().startsWith("appRestrictions.")
                    && field.getKey().length() > "appRestrictions.".length()
                    && "deferred: Not installed".equals(value);
            if (value.startsWith("deferred") && !missingRestriction) return true;
        }
        return false;
    }

    public static boolean hasFailed(JsonNode result) {
        java.util.Iterator<JsonNode> values = result.path("outcomes").elements();
        while (values.hasNext()) if (values.next().asText().startsWith("failed")) return true;
        return false;
    }

    /** A malformed or incomplete command result cannot safely override the legacy deferred flag. */
    public static JsonNode readDetail(String detail) {
        if (detail == null) return null;
        try {
            JsonNode result = JSON.readTree(detail);
            JsonNode outcomes = result.path("outcomes");
            if (!outcomes.isObject()) return null;
            java.util.Iterator<JsonNode> values = outcomes.elements();
            while (values.hasNext()) if (!values.next().isTextual()) return null;
            return result;
        } catch (Exception ignored) {
            return null;
        }
    }
}
