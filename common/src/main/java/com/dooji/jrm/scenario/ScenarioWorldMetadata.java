package com.dooji.jrm.scenario;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public final class ScenarioWorldMetadata {
    public static final int defaultStartSeconds = 8 * 60 * 60;
    static final String fileName = "jrm_scenario.properties";
    private static final String iconFileName = "icon.png";
    private static final Map<String, Metadata> pendingMetadata = new HashMap<>();
    private static final Map<String, Path> pendingIcons = new HashMap<>();
    private static final Map<Path, CachedMetadata> cache = new HashMap<>();

    private ScenarioWorldMetadata() {
    }

    public static void queueCreation(String levelId, Metadata metadata) {
        pendingMetadata.put(levelId, metadata.normalized());
    }

    public static void queueCreationIcon(String levelId, Path iconSource) {
        pendingIcons.put(levelId, iconSource.toAbsolutePath().normalize());
    }

    public static Metadata consumeCreation(String levelId) {
        return pendingMetadata.remove(levelId);
    }

    public static Path consumeCreationIcon(String levelId) {
        return pendingIcons.remove(levelId);
    }

    public static Metadata read(Path worldRoot) {
        Path path = metadataPath(worldRoot);
        if (!Files.isRegularFile(path)) {
            return Metadata.disabled();
        }

        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        return new Metadata(
                Boolean.parseBoolean(properties.getProperty("enabled", "false")),
                Boolean.parseBoolean(properties.getProperty("playEnabled", "false")),
                Boolean.parseBoolean(properties.getProperty("resetPending", "false")),
                Integer.parseInt(properties.getProperty("startSeconds")),
                properties.getProperty("title", ""),
                properties.getProperty("description", "")
        ).normalized();
    }

    public static Metadata readCached(Path worldRoot) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path path = metadataPath(root);
        long time = lastModified(path);
        CachedMetadata cached = cache.get(root);
        if (cached != null && cached.lastModified() == time) {
            return cached.metadata();
        }

        Metadata metadata = read(root);
        cache.put(root, new CachedMetadata(time, metadata));
        return metadata;
    }

    public static boolean isScenarioWorld(MinecraftServer server) {
        return readCached(server.getWorldPath(LevelResource.ROOT)).enabled();
    }

    public static void write(Path worldRoot, Metadata metadata) {
        Metadata next = metadata.normalized();
        Path root = worldRoot.toAbsolutePath().normalize();
        Path path = metadataPath(root);
        Properties properties = new Properties();
        properties.setProperty("enabled", Boolean.toString(next.enabled()));
        properties.setProperty("playEnabled", Boolean.toString(next.playEnabled()));
        properties.setProperty("resetPending", Boolean.toString(next.resetPending()));
        properties.setProperty("startSeconds", Integer.toString(next.startSeconds()));
        properties.setProperty("title", next.title());
        properties.setProperty("description", next.description());

        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            properties.store(writer, "JRM scenario world metadata");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        cache.put(root, new CachedMetadata(lastModified(path), next));
    }

    public static void copyIcon(Path worldRoot, Path iconSource) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path source = iconSource.toAbsolutePath().normalize();
        try {
            Files.copy(source, root.resolve(iconFileName), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Path metadataPath(Path worldRoot) {
        return worldRoot.resolve(fileName);
    }

    public static String clockText(int startSeconds) {
        int normalizedSeconds = normalizeSeconds(startSeconds);
        return String.format("%02d:%02d:%02d", normalizedSeconds / 3600, normalizedSeconds / 60 % 60, normalizedSeconds % 60);
    }

    public static int parseClockSeconds(String rawTime) {
        String[] parts = rawTime.trim().split(":", -1);
        if (parts.length != 3) {
            return -1;
        }

        try {
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);
            int second = Integer.parseInt(parts[2]);
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59 || second < 0 || second > 59) {
                return -1;
            }

            return hour * 3600 + minute * 60 + second;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    static int normalizeSeconds(int seconds) {
        return Math.max(0, Math.min(24 * 60 * 60 - 1, seconds));
    }

    private static long lastModified(Path metadataPath) {
        if (!Files.isRegularFile(metadataPath)) {
            return Long.MIN_VALUE;
        }

        try {
            return Files.getLastModifiedTime(metadataPath).toMillis();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    static String normalizeText(String value, int maxLength) {
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private record CachedMetadata(long lastModified, Metadata metadata) {
    }

    public record Metadata(boolean enabled, boolean playEnabled, boolean resetPending, int startSeconds, String title, String description) {
        public static Metadata disabled() {
            return new Metadata(false, false, false, defaultStartSeconds, "", "");
        }

        public Metadata normalized() {
            return new Metadata(enabled, enabled && playEnabled, enabled && resetPending, normalizeSeconds(startSeconds), normalizeText(title, 64), normalizeText(description, 240));
        }

        public Metadata withResetPending(boolean resetPending) {
            return new Metadata(enabled, playEnabled, resetPending, startSeconds, title, description).normalized();
        }

        public String titleOr(String fallback) {
            String normalizedTitle = normalizeText(title, 64);
            if (!normalizedTitle.isEmpty()) {
                return normalizedTitle;
            }

            return fallback.trim();
        }
    }
}
