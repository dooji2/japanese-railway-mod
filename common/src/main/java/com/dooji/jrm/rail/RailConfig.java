package com.dooji.jrm.rail;

import com.dooji.jrm.Constants;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class RailConfig {
    private static Map<String, Double> railHeightByTrackType;

    public static double defaultRailHeight() {
        return railHeight("default");
    }

    public static double defaultGauge() {
        return 1.067;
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
        railHeightByTrackType.put("default", 0.0);
        try (InputStream stream = RailConfig.class.getClassLoader().getResourceAsStream("assets/jrm/tracks/default/default.json")) {
            if (stream == null) {
                Constants.LOGGER.warn("Missing default rail config assets/jrm/tracks/default/default.json, using fallback rail height 0.0");
                return;
            }

            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject trackTypes = root.has("track_types") ? root.getAsJsonObject("track_types") : null;
            if (trackTypes == null) {
                Constants.LOGGER.warn("Rail config assets/jrm/tracks/default/default.json is missing track_types, using fallback rail height 0.0");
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
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to load rail config assets/jrm/tracks/default/default.json, using fallback rail height 0.0", exception);
        }
    }
}
