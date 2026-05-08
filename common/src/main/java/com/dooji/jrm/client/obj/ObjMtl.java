package com.dooji.jrm.client.obj;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ObjMtl {
    public static Map<String, MaterialInfo> load(ResourceManager resourceManager, ResourceLocation mtlId) {
        Map<String, MaterialInfo> materials = new HashMap<>();
        Resource resource = resourceManager.getResource(mtlId).orElse(null);
        if (resource == null) {
            return materials;
        }

        try (InputStream stream = resource.open()) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String currentMaterialName = null;
            int currentColor = 0xFFFFFF;
            float currentOpacity = 1.0f;
            String baseDirectory = directoryOf(mtlId.getPath());

            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                String[] tokens = line.split("\\s+");
                if (tokens.length == 0) {
                    continue;
                }

                if ("newmtl".equals(tokens[0])) {
                    String materialName = line.substring("newmtl".length()).trim();
                    if (!materialName.isEmpty()) {
                        currentMaterialName = materialName;
                        currentColor = 0xFFFFFF;
                        currentOpacity = 1.0f;
                        materials.putIfAbsent(currentMaterialName, new MaterialInfo(null, currentColor, currentOpacity));
                    }
                    continue;
                }

                if ("Kd".equals(tokens[0]) || "Ka".equals(tokens[0])) {
                    if (currentMaterialName != null && tokens.length >= 4) {
                        currentColor = parseColor(tokens[1], tokens[2], tokens[3]);
                        MaterialInfo existing = materials.get(currentMaterialName);
                        ResourceLocation texture = existing != null ? existing.texture() : null;
                        float opacity = existing != null ? existing.opacity() : currentOpacity;
                        materials.put(currentMaterialName, new MaterialInfo(texture, currentColor, opacity));
                    }
                    continue;
                }

                if ("map_Kd".equals(tokens[0])) {
                    if (currentMaterialName == null || tokens.length < 2) {
                        continue;
                    }

                    String texturePath = tokens[tokens.length - 1].replace('\\', '/');
                    ResourceLocation resolvedTexture = resolveTexture(mtlId.getNamespace(), baseDirectory, texturePath);
                    ResourceLocation texture = BmpTextureLoader.loadTexture(resourceManager, resolvedTexture);
                    materials.put(currentMaterialName, new MaterialInfo(texture, currentColor, currentOpacity));
                    continue;
                }

                if ("d".equals(tokens[0]) || "Tr".equals(tokens[0])) {
                    if (currentMaterialName == null || tokens.length < 2) {
                        continue;
                    }

                    currentOpacity = parseOpacity(tokens[1], "Tr".equals(tokens[0]));
                    MaterialInfo existing = materials.get(currentMaterialName);
                    ResourceLocation texture = existing != null ? existing.texture() : null;
                    int color = existing != null ? existing.color() : currentColor;
                    materials.put(currentMaterialName, new MaterialInfo(texture, color, currentOpacity));
                }
            }
        } catch (IOException ignored) {
        }

        return materials;
    }

    private static int parseColor(String redToken, String greenToken, String blueToken) {
        float red = Mth.clamp(Float.parseFloat(redToken), 0.0f, 1.0f);
        float green = Mth.clamp(Float.parseFloat(greenToken), 0.0f, 1.0f);
        float blue = Mth.clamp(Float.parseFloat(blueToken), 0.0f, 1.0f);

        int redByte = (int) (red * 255.0f + 0.5f);
        int greenByte = (int) (green * 255.0f + 0.5f);
        int blueByte = (int) (blue * 255.0f + 0.5f);
        return (redByte << 16) | (greenByte << 8) | blueByte;
    }

    private static float parseOpacity(String opacityToken, boolean invert) {
        float opacity = Mth.clamp(Float.parseFloat(opacityToken), 0.0f, 1.0f);
        return invert ? 1.0f - opacity : opacity;
    }

    private static String directoryOf(String path) {
        int slashIndex = path.lastIndexOf('/');
        if (slashIndex < 0) {
            return "";
        }

        return path.substring(0, slashIndex + 1);
    }

    private static ResourceLocation resolveTexture(String namespace, String baseDirectory, String texturePath) {
        String path = texturePath.startsWith("/") ? texturePath.substring(1) : texturePath;
        if (path.contains(":")) {
            ResourceLocation parsed = ResourceLocation.tryParse(path);
            if (parsed != null) {
                return parsed;
            }

            ResourceLocation lowerParsed = ResourceLocation.tryParse(path.toLowerCase(Locale.ROOT));
            if (lowerParsed != null) {
                return lowerParsed;
            }
        }

        return ResourceLocation.fromNamespaceAndPath(namespace, (baseDirectory + path).toLowerCase(Locale.ROOT));
    }

    public record MaterialInfo(ResourceLocation texture, int color, float opacity) {}
}
