package com.dooji.jrm.train.format.openbve;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.format.common.ParsedTrainSound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OpenBveSoundCfgParser {
    public static List<ParsedTrainSound> parse(ResourceManager resourceManager, ResourceLocation soundConfigPath) {
        Resource soundConfigResource = resourceManager.getResource(soundConfigPath).orElse(null);
        if (soundConfigResource == null) {
            return List.of();
        }

        List<ParsedTrainSound> sounds = new ArrayList<>();
        String section = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(soundConfigResource.open(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int commentIndex = line.indexOf(';');
                if (commentIndex >= 0) {
                    line = line.substring(0, commentIndex);
                }

                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                if (line.startsWith("[") && line.endsWith("]")) {
                    section = line.substring(1, line.length() - 1).trim();
                    continue;
                }

                int separatorIndex = line.indexOf('=');
                if (separatorIndex <= 0) {
                    continue;
                }

                String soundKey = line.substring(0, separatorIndex).trim();
                String value = line.substring(separatorIndex + 1).trim();
                if (value.isEmpty()) {
                    continue;
                }

                ResourceLocation file = resolveSoundFile(soundConfigPath, value);
                if (file != null) {
                    sounds.add(new ParsedTrainSound(section, soundKey, file));
                }
            }
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to parse openBVE sound config {}", soundConfigPath, exception);
            return List.of();
        }

        return sounds;
    }

    public static ResourceLocation soundEventId(ResourceLocation trainId, String section, String soundKey) {
        String base = trainId.getPath();
        if (!base.endsWith("_car")) {
            base = base + "_car";
        }

        String name = base + "_" + sanitize(section) + "_" + sanitize(soundKey);
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name);
    }

    private static ResourceLocation resolveSoundFile(ResourceLocation soundConfigPath, String rawPath) {
        String path = rawPath.replace('\\', '/').trim();
        int pathSeparatorIndex = path.lastIndexOf('/');
        String filename = pathSeparatorIndex >= 0 ? path.substring(pathSeparatorIndex + 1) : path;
        String base = filename.toLowerCase(Locale.ROOT);
        if (base.endsWith(".wav")) {
            base = base.substring(0, base.length() - 4);
        } else if (base.endsWith(".ogg")) {
            base = base.substring(0, base.length() - 4);
        }

        String trainFolder = soundConfigPath.getPath();
        int trainFolderSeparatorIndex = trainFolder.lastIndexOf('/');
        if (trainFolderSeparatorIndex != -1) {
            trainFolder = trainFolder.substring(0, trainFolderSeparatorIndex);
        }

        String relativePath = "sounds/train/" + trainFolder.replace("trains/", "") + "/" + base;
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, relativePath);
    }

    private static String sanitize(String raw) {
        String out = raw.trim().toLowerCase(Locale.ROOT);
        out = out.replaceAll("[^a-z0-9]+", "_");
        out = out.replaceAll("^_+|_+$", "");
        return out.isEmpty() ? "unknown" : out;
    }
}
