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
    private static final String routeDir = "jrm_route";
    private static final String tmpRouteDir = "jrm_route.tmp";
    private static final String routeManifest = ".jrm_route.properties";
    private static final String scenarioManifest = ".jrm_scenario.properties";
    private static final String scenariosDir = "scenarios";
    private static final String scenario = "1";
    private static final String routeFilesDir = "route_files";
    private static final String routeChunksDir = "route_chunks";
    private static final String scenarioFilesDir = "scenario_files";
    private static final String scenarioChunksDir = "scenario_chunks";
    private static final String sessionLock = "session.lock";
    private static final Pattern regionFile = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");

    private ScenarioWorldSnapshot() {
    }

    public static void saveRoute(Path worldRoot) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path route = root.resolve(routeDir);
        Path tmpRoute = root.resolve(tmpRouteDir);
        try {
            delete(tmpRoute);
            if (Files.isRegularFile(route.resolve(routeManifest))) {
                Path scenarioPath = route.resolve(scenariosDir).resolve(scenario);
                Path tmpScenario = tmpRoute.resolve(scenariosDir).resolve(scenario);
                writeWorld(root, tmpScenario, scenarioManifest, scenarioFilesDir, scenarioChunksDir, route);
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

    public static void restoreRoute(Path worldRoot, ScenarioWorldMetadata.Metadata metadata) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path route = root.resolve(routeDir);
        if (!Files.isDirectory(route)) {
            throw new IllegalStateException("Missing JRM route " + route);
        }

        try {
            Path scenarioPath = route.resolve(scenariosDir).resolve(scenario);
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
                for (Path child : stream) {
                    if (keepWorldFile(root.relativize(child))) {
                        continue;
                    }

                    delete(child);
                }
            }

            applyWorld(route, root, routeManifest, routeFilesDir, routeChunksDir);
            if (Files.isRegularFile(scenarioPath.resolve(scenarioManifest))) {
                applyWorld(scenarioPath, root, scenarioManifest, scenarioFilesDir, scenarioChunksDir);
            }

            ScenarioWorldMetadata.write(root, metadata.withResetPending(false));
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
        return routeDir.equals(first)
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
                    writeRegionFile(worldRoot, dataRoot, chunksDir, relative, chunks, currentChunks, routeRoot);
                } else if (regionFolder && relative.getFileName().toString().endsWith(".mcc")) {
                    return FileVisitResult.CONTINUE;
                } else {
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
                        if (!Files.isRegularFile(worldRoot.resolve(relative))) {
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
                        if (!currentChunks.contains(pathText(relative))) {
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

    private static ChunkPos chunkPos(Path file) {
        String name = file.getFileName().toString();
        int dot = name.indexOf('.');
        int x = Integer.parseInt(name.substring(0, dot));
        int z = Integer.parseInt(name.substring(dot + 1, name.length() - 4));
        return new ChunkPos(x, z);
    }

    private static void delete(Path path) throws IOException {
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
