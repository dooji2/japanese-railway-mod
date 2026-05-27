package com.dooji.jrm.scenario;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;

public final class ScenarioWorldSnapshot {
    private static final String templateDir = "jrm_scenario_template";
    private static final String tmpTemplateDir = "jrm_scenario_template.tmp";
    private static final String sessionLock = "session.lock";

    private ScenarioWorldSnapshot() {
    }

    public static void saveTemplate(Path worldRoot) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path template = templatePath(root);
        Path tmpTemplate = root.resolve(tmpTemplateDir);
        try {
            delete(tmpTemplate);
            Files.createDirectories(tmpTemplate);
            copyWorldToTemplate(root, tmpTemplate);
            delete(template);
            Files.move(tmpTemplate, template, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public static void restoreTemplate(Path worldRoot, ScenarioWorldMetadata.Metadata metadata) {
        Path root = worldRoot.toAbsolutePath().normalize();
        Path template = templatePath(root);
        if (!Files.isDirectory(template)) {
            throw new IllegalStateException("Missing scenario template " + template);
        }

        try {
            clearWorld(root);
            copyTemplateToWorld(template, root);
            ScenarioWorldMetadata.write(root, metadata.withResetPending(false));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Path templatePath(Path worldRoot) {
        return worldRoot.resolve(templateDir);
    }

    private static boolean keepWorldFile(Path path) {
        if (path.getNameCount() == 0) {
            return false;
        }

        String first = path.getName(0).toString();
        String name = path.getFileName().toString();
        return templateDir.equals(first)
                || tmpTemplateDir.equals(first)
                || sessionLock.equals(name)
                || ScenarioWorldMetadata.fileName.equals(name);
    }

    private static void clearWorld(Path worldRoot) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(worldRoot)) {
            for (Path child : stream) {
                if (keepWorldFile(worldRoot.relativize(child))) {
                    continue;
                }

                delete(child);
            }
        }
    }

    private static void copyWorldToTemplate(Path worldRoot, Path templateRoot) throws IOException {
        Files.walkFileTree(worldRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Path relative = worldRoot.relativize(directory);
                if (keepWorldFile(relative)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }

                Files.createDirectories(templateRoot.resolve(relative));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Path relative = worldRoot.relativize(file);
                if (!keepWorldFile(relative)) {
                    Files.copy(file, templateRoot.resolve(relative), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }

                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void copyTemplateToWorld(Path templateRoot, Path worldRoot) throws IOException {
        Files.walkFileTree(templateRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Files.createDirectories(worldRoot.resolve(templateRoot.relativize(directory)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.copy(file, worldRoot.resolve(templateRoot.relativize(file)), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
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
}
