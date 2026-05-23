package com.dooji.jrm.train.script;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class TrainScriptSourceLoader {
    private TrainScriptSourceLoader() {
    }

    public static String load(ResourceManager manager, ResourceLocation script) throws IOException {
        Resource resource = manager.getResource(script).orElse(null);
        if (resource == null) {
            throw new IOException("Missing script " + script);
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8))) {
            StringBuilder source = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                String importPath = importPath(line);
                if (importPath != null) {
                    source.append(load(manager, resolve(script, importPath)));
                } else {
                    source.append(line).append('\n');
                }
            }

            return source.toString();
        }
    }

    private static String importPath(String line) {
        String trimmed = line.trim();
        if (!trimmed.startsWith("import ") || trimmed.length() < 10) {
            return null;
        }

        char quote = trimmed.charAt(7);
        if (quote != '"' && quote != '\'') {
            return null;
        }

        int end = trimmed.indexOf(quote, 8);
        return end > 8 ? trimmed.substring(8, end) : null;
    }

    private static ResourceLocation resolve(ResourceLocation current, String path) {
        if (path.contains(":")) {
            ResourceLocation parsed = ResourceLocation.tryParse(path);
            if (parsed != null) {
                return parsed;
            }
        }

        if (path.startsWith("./")) {
            path = path.substring(2);
        }

        String currentPath = current.getPath();
        int slash = currentPath.lastIndexOf('/');
        path = (slash >= 0 ? currentPath.substring(0, slash + 1) : "") + path;
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }

            if (part.equals("..")) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }

                continue;
            }

            parts.add(part);
        }

        return ResourceLocation.fromNamespaceAndPath(current.getNamespace(), String.join("/", parts));
    }
}
