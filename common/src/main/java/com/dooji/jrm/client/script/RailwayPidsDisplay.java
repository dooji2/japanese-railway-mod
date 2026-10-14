package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.PidsModelRegistry.PidsModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsRowDisplay;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailwayPidsDisplay {
    private static final int maxCachedScreens = 32;
    private static final LinkedHashMap<DisplayKey, RailwayPidsDisplay> displays = new LinkedHashMap<>(16, 0.75f, true);
    private static final List<ResourceLocation> freeTextures = new ArrayList<>();
    private static int nextTextureId;
    private final String screenMaterial;
    private ScriptDrawSurface surface;
    private ObjRenderer.ObjRenderOptions options;
    private float screenBrightness;
    private boolean fullBright;

    private RailwayPidsDisplay(String screenMaterial) {
        this.screenMaterial = screenMaterial;
    }

    public static ObjRenderer.ObjRenderOptions renderOptions(ObjModelBlockEntity blockEntity, PidsModel model) {
        DisplayKey key = new DisplayKey(blockEntity.railwayPidsModelId(), blockEntity.railwayPidsFirstRow(), blockEntity.railwayPidsSecondRow(), blockEntity.railwayPidsWatchedPlatformCount(), blockEntity.railwayPidsDirectionHeading(), blockEntity.railwayPidsPlatformNumber());
        RailwayPidsDisplay display = displays.get(key);
        if (display != null) {
            return display.options;
        }

        display = new RailwayPidsDisplay(model.screenMaterial());
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            Scriptable scope = ScriptObjects.createPidsScope(context, display, key.firstRow(), key.secondRow(), key.platformCount(), key.directionHeading(), key.platformNumber());
            model.script().program().exec(context, scope, scope);
            if (display.surface != null) {
                display.surface.upload();
            }
        } catch (RuntimeException exception) {
            display.release();
            Constants.LOGGER.warn("Failed to render PIDS script for {}", key.modelId(), exception);
        } finally {
            Context.exit();
        }

        ObjRenderer.ObjRenderOptions.Builder options = ObjRenderer.ObjRenderOptions.builder().backfaceCulling(true);
        if (display.surface != null) {
            ResourceLocation texture = display.surface.texture();
            Map<String, Integer> tints = new HashMap<>();
            Map<String, ResourceLocation> materialTextures = new HashMap<>();
            tints.put(display.screenMaterial, 0xFFFFFF);
            materialTextures.put(display.screenMaterial, texture);
            if (model.model().materialBounds().containsKey("platform_number")) {
                tints.put("platform_number", 0xFFFFFF);
                materialTextures.put("platform_number", texture);
            }

            options.tints(tints)
                    .materialTextures(materialTextures)
                    .screenBrightness(Map.of(display.screenMaterial, display.screenBrightness));
            if (display.fullBright) {
                options.fullBrightMaterials(Set.of(display.screenMaterial));
            }
        }

        display.options = options.build();
        if (displays.size() >= maxCachedScreens) {
            RailwayPidsDisplay removed = displays.pollFirstEntry().getValue();
            RenderSystem.recordRenderCall(removed::release);
        }

        displays.put(key, display);
        return display.options;
    }

    ScriptDrawSurface drawMaterial(String material, int width, int height, double brightnessPercent, boolean fullBright) {
        if (!screenMaterial.equals(material)) {
            return null;
        }

        if (surface == null) {
            ResourceLocation texture;
            if (freeTextures.isEmpty()) {
                texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dynamic/pids/" + nextTextureId++);
            } else {
                texture = freeTextures.remove(freeTextures.size() - 1);
            }

            surface = new ScriptDrawSurface(texture, width, height);
        }

        screenBrightness = (float) Mth.clamp(brightnessPercent / 100.0, 0.0, 1.0);
        this.fullBright = fullBright;
        return surface;
    }

    public static void clear() {
        for (RailwayPidsDisplay display : displays.values()) {
            display.release();
        }

        displays.clear();
    }

    private void release() {
        if (surface != null) {
            surface.close();
            freeTextures.add(surface.texture());
            surface = null;
        }
    }

    private record DisplayKey(ResourceLocation modelId, RailwayPidsRowDisplay firstRow, RailwayPidsRowDisplay secondRow, int platformCount, String directionHeading, String platformNumber) {}
}
