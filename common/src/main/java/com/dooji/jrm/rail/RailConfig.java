package com.dooji.jrm.rail;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

public class RailConfig {
    private static Map<String, Double> railHeightByTrackType;

    public static double defaultRailHeight() {
        return railHeight("default");
    }

    public static double railHeight(String trackTypeId) {
        if (railHeightByTrackType == null) {
            load();
        }

        String key = trackTypeId == null || trackTypeId.isEmpty() ? "default" : trackTypeId;
        return railHeightByTrackType.getOrDefault(key, 0.0);
    }

    private static void load() {
        railHeightByTrackType = new HashMap<>();
        try (InputStream stream = RailConfig.class.getClassLoader().getResourceAsStream("assets/jrm/tracks/default/default.json")) {
            if (stream == null) {
                return;
            }

            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream)).getAsJsonObject();
            JsonObject trackTypes = root.has("track_types") ? root.getAsJsonObject("track_types") : null;
            if (trackTypes == null) {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : trackTypes.entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }

                JsonObject trackType = entry.getValue().getAsJsonObject();
                double railHeight = trackType.has("railHeight") ? trackType.get("railHeight").getAsDouble() : 0.0;
                railHeightByTrackType.put(entry.getKey(), railHeight);
            }
        } catch (Exception ignoredException) {
        }
    }
}
