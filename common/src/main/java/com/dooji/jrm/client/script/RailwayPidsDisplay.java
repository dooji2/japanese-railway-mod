package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.PidsModelRegistry.PidsModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsArrivalData;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsLineData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailwayPidsDisplay {
    private static final int maxCachedScreens = 32;
    private static final ObjRenderer.ObjRenderOptions defaultOptions = ObjRenderer.ObjRenderOptions.builder()
            .backfaceCulling(true)
            .build();
    private static final LinkedHashMap<DisplayKey, RailwayPidsDisplay> displays = new LinkedHashMap<>(16, 0.75f, true);
    private static final List<ResourceLocation> freeTextures = new ArrayList<>();
    private static int nextTextureId;
    private final PidsModel model;
    private final Map<String, ScriptDrawSurface> surfaces = new HashMap<>();
    private final Map<String, Float> screenBrightness = new HashMap<>();
    private final Set<String> fullBrightMaterials = new HashSet<>();
    private ObjRenderer.ObjRenderOptions options;

    private RailwayPidsDisplay(PidsModel model) {
        this.model = model;
    }

    public static ObjRenderer.ObjRenderOptions renderOptions(ObjModelBlockEntity blockEntity, PidsModel model) {
        DisplayKey key = new DisplayKey(blockEntity.railwayPidsModelId(), blockEntity.railwayPidsFirstArrival(), blockEntity.railwayPidsSecondArrival(), blockEntity.railwayPidsWatchedPlatformCount(), blockEntity.railwayPidsDirectionHeading(), blockEntity.railwayPidsLineData());
        RailwayPidsDisplay display = displays.get(key);
        if (display != null) {
            return display.options;
        }

        display = new RailwayPidsDisplay(model);
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            Scriptable scope = ScriptObjects.createPidsScope(context, display, key.firstArrival(), key.secondArrival(), key.platformCount(), key.directionHeading(), key.lineData());
            model.script().program().exec(context, scope, scope);

            Map<String, Integer> tints = new HashMap<>();
            Map<String, ResourceLocation> materialTextures = new HashMap<>();
            for (Map.Entry<String, ScriptDrawSurface> entry : display.surfaces.entrySet()) {
                entry.getValue().upload();
                tints.put(entry.getKey(), 0xFFFFFF);
                materialTextures.put(entry.getKey(), entry.getValue().texture());
            }

            ResourceLocation texture = materialTextures.get(model.screenMaterial());
            if (texture != null && model.model().materialBounds().containsKey("platform_number")) {
                tints.put("platform_number", 0xFFFFFF);
                materialTextures.putIfAbsent("platform_number", texture);
            }

            display.options = ObjRenderer.ObjRenderOptions.builder()
                    .backfaceCulling(true)
                    .tints(tints)
                    .materialTextures(materialTextures)
                    .screenBrightness(display.screenBrightness)
                    .fullBrightMaterials(display.fullBrightMaterials)
                    .build();
        } catch (RuntimeException exception) {
            display.release();
            display.options = defaultOptions;
            Constants.LOGGER.warn("Failed to render PIDS script for {}", key.modelId(), exception);
        } finally {
            Context.exit();
        }

        if (displays.size() >= maxCachedScreens) {
            RailwayPidsDisplay removed = displays.pollFirstEntry().getValue();
            RenderSystem.recordRenderCall(removed::release);
        }

        displays.put(key, display);
        return display.options;
    }

    ScriptDrawSurface drawMaterial(String material, int width, int height, double brightnessPercent, boolean fullBright) {
        if (!model.model().materialMeshes().containsKey(material)) {
            return null;
        }

        ScriptDrawSurface surface = surfaces.get(material);
        if (surface == null) {
            ResourceLocation texture;
            if (freeTextures.isEmpty()) {
                texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dynamic/pids/" + nextTextureId++);
            } else {
                texture = freeTextures.remove(freeTextures.size() - 1);
            }

            surface = new ScriptDrawSurface(texture, width, height);
            surfaces.put(material, surface);
        }

        screenBrightness.put(material, (float) Mth.clamp(brightnessPercent / 100.0, 0.0, 1.0));
        if (fullBright) {
            fullBrightMaterials.add(material);
        } else {
            fullBrightMaterials.remove(material);
        }

        return surface;
    }

    public static void clear() {
        for (RailwayPidsDisplay display : displays.values()) {
            display.release();
        }

        displays.clear();
    }

    private void release() {
        for (ScriptDrawSurface surface : surfaces.values()) {
            surface.close();
            freeTextures.add(surface.texture());
        }

        surfaces.clear();
    }

    private record DisplayKey(ResourceLocation modelId, RailwayPidsArrivalData firstArrival, RailwayPidsArrivalData secondArrival, int platformCount, String directionHeading, RailwayPidsLineData lineData) {}
}
