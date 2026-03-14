package com.dooji.jrm.client.sound;

import com.dooji.jrm.Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OpenBveSoundParser {
    public static List<ParsedSound> parse(ResourceManager resourceManager, ResourceLocation cfgPath) {
        Resource resource = resourceManager.getResource(cfgPath).orElse(null);
        if (resource == null) {
            return List.of();
        }

        List<ParsedSound> sounds = new ArrayList<>();
        String section = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith(";") || line.startsWith("#")) {
                    continue;
                }

                if (line.startsWith("[") && line.endsWith("]")) {
                    section = line.substring(1, line.length() - 1).trim();
                    continue;
                }

                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }

                String soundKey = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if (value.isEmpty()) {
                    continue;
                }

                ResourceLocation file = resolveSoundFile(cfgPath, value);
                if (file != null) {
                    sounds.add(new ParsedSound(section, soundKey, file));
                }
            }
        } catch (Exception ignored) {
            return List.of();
        }

        return sounds;
    }

    public static ResourceLocation soundEventId(ResourceLocation trainId, String section, String soundKey) {
        String name = trainId.getPath() + "_" + sanitize(section) + "_" + sanitize(soundKey);
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name);
    }

    private static ResourceLocation resolveSoundFile(ResourceLocation cfgPath, String rawPath) {
        String path = rawPath.replace('\\', '/').trim();
        int lastSlashIndex = path.lastIndexOf('/');
        if (lastSlashIndex == -1) {
            return null;
        }

        String filename = path.substring(lastSlashIndex + 1);
        String base = filename.toLowerCase(Locale.ROOT);
        if (base.endsWith(".wav")) {
            base = base.substring(0, base.length() - 4);
        } else if (base.endsWith(".ogg")) {
            base = base.substring(0, base.length() - 4);
        }

        String trainFolder = cfgPath.getPath();
        int slash = trainFolder.lastIndexOf('/');
        if (slash != -1) {
            trainFolder = trainFolder.substring(0, slash);
        }
        
        String rel = "sounds/train/" + trainFolder.replace("trains/", "") + "/" + base;
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, rel);
    }

    private static String sanitize(String raw) {
        String out = raw.trim().toLowerCase(Locale.ROOT);
        out = out.replaceAll("[^a-z0-9]+", "_");
        out = out.replaceAll("^_+|_+$", "");
        return out.isEmpty() ? "unknown" : out;
    }

    public record ParsedSound(String section, String soundKey, ResourceLocation file) {}
}
