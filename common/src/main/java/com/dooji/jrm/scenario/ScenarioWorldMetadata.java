package com.dooji.jrm.scenario;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public final class ScenarioWorldMetadata {
    public static final int defaultStartSeconds = 8 * 60 * 60;
    static final String fileName = "jrm_scenario.properties";
    static final String routeDir = "jrm_route";
    static final String scenariosDir = "scenarios";
    static final String iconFileName = "icon.png";
    private static final String selectedScenario = "selectedScenario";
    private static final Map<String, Metadata> pendingMetadata = new HashMap<>();
    private static final Map<String, Path> pendingIcons = new HashMap<>();
    private static final Map<Path, CachedMetadata> cache = new HashMap<>();
    private static final Set<Path> rejoining = new HashSet<>();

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

    public static void markRejoin(Path worldRoot) {
        rejoining.add(worldRoot.toAbsolutePath().normalize());
    }

    public static boolean consumeRejoin(Path worldRoot) {
        return rejoining.remove(worldRoot.toAbsolutePath().normalize());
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
                Integer.parseInt(properties.getProperty("startSeconds", Integer.toString(defaultStartSeconds))),
                properties.getProperty("title", ""),
                properties.getProperty("description", "")
        ).normalized();
    }

    public static Metadata readSelectedScenario(Path worldRoot) {
        if (!read(worldRoot).enabled()) {
            return Metadata.disabled();
        }

        String scenarioId = selectedScenario(worldRoot);
        if (scenarioId.isBlank()) {
            return Metadata.disabled();
        }

        Metadata scenario = readScenario(worldRoot, scenarioId);
        return scenario.enabled() ? scenario : Metadata.disabled();
    }

    static Metadata readScenario(Path worldRoot, String scenarioId) {
        return read(scenarioPath(worldRoot, scenarioId));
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

    public static boolean hasSelectedScenario(Path worldRoot) {
        String scenarioId = selectedScenario(worldRoot);
        return !scenarioId.isBlank() && readScenario(worldRoot, scenarioId).enabled();
    }

    public static String selectedScenario(Path worldRoot) {
        return routeProperties(worldRoot).getProperty(selectedScenario, "").trim();
    }

    public static void selectScenario(Path worldRoot, String scenarioId) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Properties properties = routeProperties(root);
        String id = scenarioId.trim();
        if (id.isBlank()) {
            properties.remove(selectedScenario);
        } else {
            properties.setProperty(selectedScenario, id);
        }

        writeProperties(metadataPath(root), properties, "JRM route metadata");
        cache.remove(root);
    }

    public static String createScenario(Path worldRoot, Metadata metadata, Path iconSource) {
        Path root = worldRoot.toAbsolutePath().normalize();
        String scenarioId = nextScenarioId(root);
        Path scenarioRoot = scenarioPath(root, scenarioId);
        try {
            Files.createDirectories(scenarioRoot);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        writeProperties(metadataPath(scenarioRoot), metadataProperties(metadata.normalized()), "JRM scenario metadata");
        if (iconSource != null) {
            copyIcon(scenarioRoot, iconSource);
        }

        selectScenario(root, scenarioId);
        return scenarioId;
    }

    public static List<ScenarioEntry> scenarios(Path worldRoot) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path scenariosRoot = root.resolve(routeDir).resolve(scenariosDir);
        List<ScenarioEntry> scenarios = new ArrayList<>();
        if (!Files.isDirectory(scenariosRoot)) {
            return scenarios;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(scenariosRoot)) {
            for (Path path : stream) {
                if (!Files.isDirectory(path) || !Files.isRegularFile(metadataPath(path))) {
                    continue;
                }

                String scenarioId = path.getFileName().toString();
                Metadata metadata = read(path);
                if (metadata.enabled()) {
                    scenarios.add(new ScenarioEntry(scenarioId, metadata, path.resolve(iconFileName)));
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        scenarios.sort(Comparator.comparing(ScenarioEntry::id, ScenarioWorldMetadata::compareScenarioIds));
        return scenarios;
    }

    public static void deleteScenario(Path worldRoot, String scenarioId) {
        Path root = worldRoot.toAbsolutePath().normalize();
        try {
            ScenarioWorldSnapshot.delete(scenarioPath(root, scenarioId));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        if (scenarioId.equals(selectedScenario(root))) {
            selectScenario(root, "");
        }
    }

    public static void writeSelectedScenario(Path worldRoot, Metadata metadata) {
        Path root = worldRoot.toAbsolutePath().normalize();
        String scenarioId = selectedScenario(root);
        if (scenarioId.isBlank()) {
            throw new IllegalStateException("Missing selected scenario " + root);
        }

        writeProperties(metadataPath(scenarioPath(root, scenarioId)), metadataProperties(metadata.normalized()), "JRM scenario metadata");
    }

    public static void writeRoute(Path worldRoot, Metadata metadata) {
        Metadata next = metadata.normalized();
        Path root = worldRoot.toAbsolutePath().normalize();
        Path path = metadataPath(root);
        Properties properties = metadataProperties(next);
        String scenarioId = selectedScenario(root);
        if (!scenarioId.isBlank()) {
            properties.setProperty(selectedScenario, scenarioId);
        }

        writeProperties(path, properties, "JRM route metadata");
        cache.put(root, new CachedMetadata(lastModified(path), next));
    }

    private static Properties metadataProperties(Metadata metadata) {
        Properties properties = new Properties();
        properties.setProperty("enabled", Boolean.toString(metadata.enabled()));
        properties.setProperty("playEnabled", Boolean.toString(metadata.playEnabled()));
        properties.setProperty("resetPending", Boolean.toString(metadata.resetPending()));
        properties.setProperty("startSeconds", Integer.toString(metadata.startSeconds()));
        properties.setProperty("title", metadata.title());
        properties.setProperty("description", metadata.description());
        return properties;
    }

    private static void writeProperties(Path path, Properties properties, String comment) {
        try {
            Files.createDirectories(path.getParent());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            properties.store(writer, comment);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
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

    static Path scenarioPath(Path worldRoot, String scenarioId) {
        return worldRoot.toAbsolutePath().normalize().resolve(routeDir).resolve(scenariosDir).resolve(scenarioId);
    }

    private static Properties routeProperties(Path worldRoot) {
        Path path = metadataPath(worldRoot.toAbsolutePath().normalize());
        Properties properties = new Properties();
        if (!Files.isRegularFile(path)) {
            return properties;
        }

        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        return properties;
    }

    private static String nextScenarioId(Path worldRoot) {
        int next = 1;
        for (ScenarioEntry scenario : scenarios(worldRoot)) {
            try {
                next = Math.max(next, Integer.parseInt(scenario.id()) + 1);
            } catch (NumberFormatException ignored) {
                next++;
            }
        }

        return Integer.toString(next);
    }

    private static int compareScenarioIds(String left, String right) {
        try {
            return Integer.compare(Integer.parseInt(left), Integer.parseInt(right));
        } catch (NumberFormatException exception) {
            return left.compareTo(right);
        }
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

    public record ScenarioEntry(String id, Metadata metadata, Path icon) {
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

        public Metadata withPlayEnabled(boolean playEnabled) {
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
