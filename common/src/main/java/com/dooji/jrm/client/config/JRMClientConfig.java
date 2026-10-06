package com.dooji.jrm.client.config;

import com.dooji.jrm.Constants;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class JRMClientConfig {
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private static Config config = new Config();
    private static boolean loaded;

    private JRMClientConfig() {
    }

    public static int railRenderDistanceChunks() {
        load();
        return config.railRenderDistanceChunks;
    }

    public static void setRailRenderDistanceChunks(int distance) {
        load();
        config.railRenderDistanceChunks = Mth.clamp(distance, 2, 32);
    }

    public static int trainRenderDistanceChunks() {
        load();
        return config.trainRenderDistanceChunks;
    }

    public static void setTrainRenderDistanceChunks(int distance) {
        load();
        config.trainRenderDistanceChunks = distance == 0 ? 0 : Mth.clamp(distance, 2, 32);
    }

    public static boolean hideCurrentConsist() {
        load();
        return config.hideCurrentConsist;
    }

    public static void setHideCurrentConsist(boolean hide) {
        load();
        config.hideCurrentConsist = hide;
    }

    public static boolean persistentHints() {
        load();
        return config.persistentHints;
    }

    public static void setPersistentHints(boolean show) {
        load();
        config.persistentHints = show;
    }

    public static boolean textDrivingHud() {
        load();
        return config.textDrivingHud;
    }

    public static void setTextDrivingHud(boolean enabled) {
        load();
        config.textDrivingHud = enabled;
    }

    public static boolean reduceVisualEffects() {
        load();
        return config.reduceVisualEffects;
    }

    public static void setReduceVisualEffects(boolean reduce) {
        load();
        config.reduceVisualEffects = reduce;
    }

    public static boolean showTrainCollisionBoxes() {
        load();
        return config.showTrainCollisionBoxes;
    }

    public static void setShowTrainCollisionBoxes(boolean show) {
        load();
        config.showTrainCollisionBoxes = show;
    }

    public static float trainVolume() {
        load();
        return config.trainVolume;
    }

    public static void setTrainVolume(float volume) {
        load();
        config.trainVolume = Config.normalizeVolume(volume);
    }

    public static float scriptSoundVolume() {
        load();
        return config.scriptSoundVolume;
    }

    public static void setScriptSoundVolume(float volume) {
        load();
        config.scriptSoundVolume = Config.normalizeVolume(volume);
    }

    public static float soundMarkerVolume() {
        load();
        return config.soundMarkerVolume;
    }

    public static void setSoundMarkerVolume(float volume) {
        load();
        config.soundMarkerVolume = Config.normalizeVolume(volume);
    }

    public static float railwayCrossingVolume() {
        load();
        return config.railwayCrossingVolume;
    }

    public static void setRailwayCrossingVolume(float volume) {
        load();
        config.railwayCrossingVolume = Config.normalizeVolume(volume);
    }

    public static void save() {
        load();
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                gson.toJson(config, writer);
            }
        } catch (IOException | JsonParseException exception) {
            Constants.LOGGER.warn("Failed to save client configuration", exception);
        }
    }

    private static void load() {
        if (loaded) {
            return;
        }

        loaded = true;
        Path path = path();
        if (!Files.exists(path)) {
            return;
        }

        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Config saved = gson.fromJson(reader, Config.class);
            if (saved != null) {
                config = saved;
                config.normalize();
            }
        } catch (IOException | JsonParseException | NumberFormatException exception) {
            Constants.LOGGER.warn("Failed to load client configuration", exception);
        }
    }

    private static Path path() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("jrm-client.json");
    }

    private static final class Config {
        private int railRenderDistanceChunks = 10;
        private int trainRenderDistanceChunks;
        private boolean hideCurrentConsist;
        private boolean persistentHints = true;
        private boolean textDrivingHud;
        private boolean reduceVisualEffects;
        private boolean showTrainCollisionBoxes;
        private float trainVolume = 1.0f;
        private float scriptSoundVolume = 1.0f;
        private float soundMarkerVolume = 1.0f;
        private float railwayCrossingVolume = 1.0f;

        private void normalize() {
            railRenderDistanceChunks = Mth.clamp(railRenderDistanceChunks, 2, 32);
            trainRenderDistanceChunks = trainRenderDistanceChunks == 0 ? 0 : Mth.clamp(trainRenderDistanceChunks, 2, 32);
            trainVolume = normalizeVolume(trainVolume);
            scriptSoundVolume = normalizeVolume(scriptSoundVolume);
            soundMarkerVolume = normalizeVolume(soundMarkerVolume);
            railwayCrossingVolume = normalizeVolume(railwayCrossingVolume);
        }

        private static float normalizeVolume(float volume) {
            return Float.isFinite(volume) ? Mth.clamp(volume, 0.0f, 1.0f) : 1.0f;
        }
    }
}
