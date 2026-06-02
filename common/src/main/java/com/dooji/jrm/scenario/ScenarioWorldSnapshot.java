package com.dooji.jrm.scenario;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ScenarioWorldSnapshot {
    private static final String tmpRouteDir = "jrm_route.tmp";
    private static final String routeManifest = ".jrm_route.properties";
    private static final String scenarioManifest = ".jrm_scenario.properties";
    private static final String routeFilesDir = "route_files";
    private static final String routeChunksDir = "route_chunks";
    private static final String scenarioFilesDir = "scenario_files";
    private static final String scenarioChunksDir = "scenario_chunks";
    private static final String sessionLock = "session.lock";
    private static final Pattern regionFile = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final Set<String> scenarioRuntimeStateFiles = Set.of(
            "jrm_scenario_world.dat",
            "jrm_scenario_train_driver.dat",
            "jrm_scenario_train_routes.dat",
            "jrm_train_snapshots.dat"
    );

    private ScenarioWorldSnapshot() {
    }

    public static void saveRoute(Path worldRoot) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path route = root.resolve(ScenarioWorldMetadata.routeDir);
        Path tmpRoute = root.resolve(tmpRouteDir);
        try {
            delete(tmpRoute);
            if (Files.isRegularFile(route.resolve(routeManifest))) {
                String scenarioId = ScenarioWorldMetadata.hasSelectedScenario(root) ? ScenarioWorldMetadata.selectedScenario(root) : "";
                if (scenarioId.isBlank()) {
                    ScenarioWorldMetadata.selectScenario(root, "");
                    writeWorld(root, tmpRoute, routeManifest, routeFilesDir, routeChunksDir, null);
                    copyScenarios(route, tmpRoute);
                    delete(route);
                    Files.move(tmpRoute, route, StandardCopyOption.REPLACE_EXISTING);
                    return;
                }

                Path scenarioPath = ScenarioWorldMetadata.scenarioPath(root, scenarioId);
                Path tmpScenario = tmpRoute.resolve(ScenarioWorldMetadata.scenariosDir).resolve(scenarioId);
                writeWorld(root, tmpScenario, scenarioManifest, scenarioFilesDir, scenarioChunksDir, route);
                copyScenarioFile(scenarioPath, tmpScenario, ScenarioWorldMetadata.fileName);
                copyScenarioFile(scenarioPath, tmpScenario, ScenarioWorldMetadata.iconFileName);
                delete(scenarioPath);
                Files.createDirectories(scenarioPath.getParent());
                Files.move(tmpScenario, scenarioPath, StandardCopyOption.REPLACE_EXISTING);
                delete(tmpRoute);
            } else {
                writeWorld(root, tmpRoute, routeManifest, routeFilesDir, routeChunksDir, null);
                delete(route);
                Files.move(tmpRoute, route, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void copyScenarios(Path route, Path tmpRoute) throws IOException {
        Path scenarios = route.resolve(ScenarioWorldMetadata.scenariosDir);
        if (!Files.isDirectory(scenarios)) {
            return;
        }

        Path target = tmpRoute.resolve(ScenarioWorldMetadata.scenariosDir);
        Files.walkFileTree(scenarios, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Path relative = scenarios.relativize(directory);
                if (!keepScenarioPath(relative, true)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }

                Files.createDirectories(target.resolve(relative));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Path relative = scenarios.relativize(file);
                if (keepScenarioPath(relative, false)) {
                    Files.copy(file, target.resolve(relative), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
                return FileVisitResult.CONTINUE;
            }
        });

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(target)) {
            for (Path scenario : stream) {
                if (Files.isDirectory(scenario)) {
                    pruneScenarioManifest(scenario.resolve(scenarioManifest));
                }
            }
        }
    }

    private static void copyScenarioFile(Path sourceRoot, Path targetRoot, String fileName) throws IOException {
        Path source = sourceRoot.resolve(fileName);
        if (!Files.isRegularFile(source)) {
            return;
        }

        Files.copy(source, targetRoot.resolve(fileName), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
    }

    public static void restoreRoute(Path worldRoot, ScenarioWorldMetadata.Metadata metadata) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path route = root.resolve(ScenarioWorldMetadata.routeDir);
        if (!Files.isDirectory(route)) {
            throw new IllegalStateException("Missing JRM route " + route);
        }

        try {
            String scenarioId = ScenarioWorldMetadata.selectedScenario(root);
            Path scenarioPath = scenarioId.isBlank() ? null : ScenarioWorldMetadata.scenarioPath(root, scenarioId);
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
                for (Path child : stream) {
                    if (keepWorldFile(root.relativize(child))) {
                        continue;
                    }

                    delete(child);
                }
            }

            applyWorld(route, root, routeManifest, routeFilesDir, routeChunksDir);
            if (scenarioPath != null && Files.isRegularFile(scenarioPath.resolve(scenarioManifest))) {
                pruneScenarioManifest(scenarioPath.resolve(scenarioManifest));
                applyWorld(scenarioPath, root, scenarioManifest, scenarioFilesDir, scenarioChunksDir);
            }

            if (ScenarioWorldMetadata.hasSelectedScenario(root)) {
                ScenarioWorldMetadata.writeRoute(root, ScenarioWorldMetadata.read(root).withResetPending(false));
                ScenarioWorldMetadata.writeSelectedScenario(root, metadata.withResetPending(false));
            } else {
                ScenarioWorldMetadata.writeRoute(root, metadata.withResetPending(false));
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static boolean keepWorldFile(Path path) {
        if (path.getNameCount() == 0) {
            return false;
        }

        String first = path.getName(0).toString();
        String name = path.getFileName().toString();
        return ScenarioWorldMetadata.routeDir.equals(first)
                || tmpRouteDir.equals(first)
                || sessionLock.equals(name)
                || ScenarioWorldMetadata.fileName.equals(name);
    }

    private static void writeWorld(Path worldRoot, Path dataRoot, String manifestName, String filesDir, String chunksDir, Path routeRoot) throws IOException {
        Properties manifest = new Properties();
        List<Path> files = new ArrayList<>();
        List<Path> chunks = new ArrayList<>();
        Set<String> currentChunks = new HashSet<>();
        Files.createDirectories(dataRoot);
        Files.walkFileTree(worldRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Path relative = worldRoot.relativize(directory);
                if (keepWorldFile(relative)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }

                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Path relative = worldRoot.relativize(file);
                if (keepWorldFile(relative)) {
                    return FileVisitResult.CONTINUE;
                }

                String parent = relative.getNameCount() > 1 ? relative.getParent().getFileName().toString() : "";
                boolean regionFolder = "region".equals(parent) || "entities".equals(parent) || "poi".equals(parent);
                if (regionFolder && regionFile.matcher(relative.getFileName().toString()).matches()) {
                    if (routeRoot != null && !scenarioTrainEntityChunk(relative.getParent())) {
                        return FileVisitResult.CONTINUE;
                    }

                    writeRegionFile(worldRoot, dataRoot, chunksDir, relative, chunks, currentChunks, routeRoot);
                } else if (regionFolder && relative.getFileName().toString().endsWith(".mcc")) {
                    return FileVisitResult.CONTINUE;
                } else {
                    if (routeRoot != null && !scenarioRuntimeStateFile(relative)) {
                        return FileVisitResult.CONTINUE;
                    }

                    Path routeFile = routeRoot == null ? null : routeRoot.resolve(routeFilesDir).resolve(relative);
                    if (routeFile == null || !Files.isRegularFile(routeFile) || Files.mismatch(file, routeFile) >= 0) {
                        Path target = dataRoot.resolve(filesDir).resolve(relative);
                        Files.createDirectories(target.getParent());
                        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                        files.add(relative);
                    }
                }

                return FileVisitResult.CONTINUE;
            }
        });

        List<Path> deletedFiles = new ArrayList<>();
        List<Path> deletedChunks = new ArrayList<>();
        if (routeRoot != null) {
            Path routeFiles = routeRoot.resolve(routeFilesDir);
            if (Files.isDirectory(routeFiles)) {
                Files.walkFileTree(routeFiles, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                        Path relative = routeFiles.relativize(file);
                        if (scenarioRuntimeStateFile(relative) && !Files.isRegularFile(worldRoot.resolve(relative))) {
                            deletedFiles.add(relative);
                        }

                        return FileVisitResult.CONTINUE;
                    }
                });
            }

            Path routeChunks = routeRoot.resolve(routeChunksDir);
            if (Files.isDirectory(routeChunks)) {
                Files.walkFileTree(routeChunks, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                        Path relative = routeChunks.relativize(file);
                        if (scenarioTrainEntityChunk(relative) && !currentChunks.contains(pathText(relative))) {
                            deletedChunks.add(relative);
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        }

        writePathEntries(manifest, "file", files);
        writePathEntries(manifest, "chunk", chunks);
        writePathEntries(manifest, "deletedFile", deletedFiles);
        writePathEntries(manifest, "deletedChunk", deletedChunks);

        try (Writer writer = Files.newBufferedWriter(dataRoot.resolve(manifestName), StandardCharsets.UTF_8)) {
            manifest.store(writer, null);
        }
    }

    private static void applyWorld(Path dataRoot, Path worldRoot, String manifestName, String filesDir, String chunksDir) throws IOException {
        Properties manifest = new Properties();
        try (Reader reader = Files.newBufferedReader(dataRoot.resolve(manifestName), StandardCharsets.UTF_8)) {
            manifest.load(reader);
        }

        for (Path file : pathEntries(manifest, "deletedFile")) {
            delete(worldRoot.resolve(file));
        }

        for (Path file : pathEntries(manifest, "file")) {
            Path target = worldRoot.resolve(file);
            delete(target);
            Files.createDirectories(target.getParent());
            Files.copy(dataRoot.resolve(filesDir).resolve(file), target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        }

        restoreChunks(dataRoot, worldRoot, chunksDir, pathEntries(manifest, "chunk"));
        deleteChunks(worldRoot, pathEntries(manifest, "deletedChunk"));
    }

    private static void writeRegionFile(Path worldRoot, Path dataRoot, String chunksDir, Path relative, List<Path> chunks, Set<String> currentChunks, Path routeRoot) throws IOException {
        Matcher matcher = regionFile.matcher(relative.getFileName().toString());
        matcher.matches();
        int regionX = Integer.parseInt(matcher.group(1));
        int regionZ = Integer.parseInt(matcher.group(2));
        Path folder = relative.getParent();
        try (RegionFile region = new RegionFile(new RegionStorageInfo("scenario", Level.OVERWORLD, pathText(folder)), worldRoot.resolve(relative), worldRoot.resolve(folder), false)) {
            for (int x = 0; x < 32; x++) {
                for (int z = 0; z < 32; z++) {
                    ChunkPos pos = new ChunkPos(regionX * 32 + x, regionZ * 32 + z);
                    if (!region.doesChunkExist(pos)) {
                        continue;
                    }

                    try (DataInputStream input = region.getChunkDataInputStream(pos)) {
                        CompoundTag tag = NbtIo.read(input, NbtAccounter.unlimitedHeap());
                        Path file = folder.resolve(pos.getRegionX() + "." + pos.getRegionZ()).resolve(pos.x + "." + pos.z + ".nbt");
                        if (routeRoot != null) {
                            currentChunks.add(pathText(file));
                        }

                        Path routeChunk = routeRoot == null ? null : routeRoot.resolve(routeChunksDir).resolve(file);
                        if (routeChunk != null && Files.isRegularFile(routeChunk) && tag.equals(NbtIo.readCompressed(routeChunk, NbtAccounter.unlimitedHeap()))) {
                            continue;
                        }

                        Path target = dataRoot.resolve(chunksDir).resolve(file);
                        Files.createDirectories(target.getParent());
                        NbtIo.writeCompressed(tag, target);
                        chunks.add(file);
                    }
                }
            }
        }
    }

    private static void restoreChunks(Path dataRoot, Path worldRoot, String chunksDir, List<Path> chunks) throws IOException {
        chunks.sort(Comparator.comparing(ScenarioWorldSnapshot::pathText));
        RegionFile region = null;
        Path openRegion = null;
        try {
            for (Path chunk : chunks) {
                ChunkPos pos = chunkPos(chunk);
                Path chunkFolder = chunk.getParent().getParent();
                Path folder = worldRoot.resolve(chunkFolder);
                Path regionPath = folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
                if (!regionPath.equals(openRegion)) {
                    if (region != null) {
                        region.close();
                        region = null;
                    }

                    Files.createDirectories(folder);
                    region = new RegionFile(new RegionStorageInfo("scenario", Level.OVERWORLD, pathText(chunkFolder)), regionPath, folder, false);
                    openRegion = regionPath;
                }

                try (DataOutputStream output = region.getChunkDataOutputStream(pos)) {
                    NbtIo.write(NbtIo.readCompressed(dataRoot.resolve(chunksDir).resolve(chunk), NbtAccounter.unlimitedHeap()), output);
                }
            }
        } finally {
            if (region != null) {
                region.close();
            }
        }
    }

    private static void deleteChunks(Path worldRoot, List<Path> chunks) throws IOException {
        chunks.sort(Comparator.comparing(ScenarioWorldSnapshot::pathText));
        RegionFile region = null;
        Path openRegion = null;
        try {
            for (Path chunk : chunks) {
                ChunkPos pos = chunkPos(chunk);
                Path chunkFolder = chunk.getParent().getParent();
                Path folder = worldRoot.resolve(chunkFolder);
                Path regionPath = folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
                if (!regionPath.equals(openRegion)) {
                    if (region != null) {
                        region.close();
                        region = null;
                    }

                    if (!Files.isRegularFile(regionPath)) {
                        continue;
                    }

                    region = new RegionFile(new RegionStorageInfo("scenario", Level.OVERWORLD, pathText(chunkFolder)), regionPath, folder, false);
                    openRegion = regionPath;
                }

                region.clear(pos);
            }
        } finally {
            if (region != null) {
                region.close();
            }
        }
    }

    private static void writePathEntries(Properties manifest, String key, List<Path> paths) {
        paths.sort(Comparator.comparing(ScenarioWorldSnapshot::pathText));
        manifest.setProperty(key + "Count", Integer.toString(paths.size()));
        for (int i = 0; i < paths.size(); i++) {
            manifest.setProperty(key + "." + i, pathText(paths.get(i)));
        }
    }

    private static List<Path> pathEntries(Properties manifest, String key) {
        List<Path> paths = new ArrayList<>();
        int count = Integer.parseInt(manifest.getProperty(key + "Count"));
        for (int i = 0; i < count; i++) {
            paths.add(Path.of(manifest.getProperty(key + "." + i)));
        }

        return paths;
    }

    private static void pruneScenarioManifest(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            return;
        }

        Properties manifest = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            manifest.load(reader);
        }

        boolean changed = false;
        changed |= keepRuntimePathEntries(manifest, "file", true);
        changed |= keepRuntimePathEntries(manifest, "deletedFile", true);
        changed |= keepRuntimePathEntries(manifest, "chunk", false);
        changed |= keepRuntimePathEntries(manifest, "deletedChunk", false);
        if (changed) {
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                manifest.store(writer, null);
            }
        }
    }

    private static boolean keepRuntimePathEntries(Properties manifest, String key, boolean files) {
        int count = Integer.parseInt(manifest.getProperty(key + "Count", "0"));
        List<Path> paths = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Path path = Path.of(manifest.getProperty(key + "." + i));
            boolean runtimePath = files ? scenarioRuntimeStateFile(path) : scenarioTrainEntityChunk(path);
            if (runtimePath) {
                paths.add(path);
            }

            manifest.remove(key + "." + i);
        }

        writePathEntries(manifest, key, paths);
        return paths.size() != count;
    }

    private static boolean keepScenarioPath(Path path, boolean directory) {
        if (path.getNameCount() < 3) {
            return true;
        }

        String name = path.getName(1).toString();
        Path relative = path.subpath(2, path.getNameCount());
        if (scenarioFilesDir.equals(name)) {
            return directory
                    ? relative.getNameCount() == 1 || relative.getNameCount() == 2 && "data".equals(relative.getName(1).toString())
                    : scenarioRuntimeStateFile(relative);
        }

        if (scenarioChunksDir.equals(name)) {
            return directory && relative.getNameCount() == 1 || scenarioTrainEntityChunk(relative);
        }

        return true;
    }

    private static boolean scenarioRuntimeStateFile(Path path) {
        return path.getNameCount() >= 2
                && "data".equals(path.getName(path.getNameCount() - 2).toString())
                && scenarioRuntimeStateFiles.contains(path.getFileName().toString());
    }

    private static boolean scenarioTrainEntityChunk(Path path) {
        for (Path part : path) {
            if ("entities".equals(part.toString())) {
                return true;
            }
        }

        return false;
    }

    private static ChunkPos chunkPos(Path file) {
        String name = file.getFileName().toString();
        int dot = name.indexOf('.');
        int x = Integer.parseInt(name.substring(0, dot));
        int z = Integer.parseInt(name.substring(dot + 1, name.length() - 4));
        return new ChunkPos(x, z);
    }

    static void delete(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }

        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException exception) throws IOException {
                if (exception != null) {
                    throw exception;
                }

                Files.deleteIfExists(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static String pathText(Path path) {
        return path.toString().replace('\\', '/');
    }
}
