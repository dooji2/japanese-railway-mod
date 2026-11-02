package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.TracksideModelRegistry.TracksideModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.obj.ObjDualRouteSignalBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.behavior.CrossingBehavior;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlockEntity;
import com.dooji.jrm.signal.RailSignalRegistry.SignalRouteAspects;
import com.dooji.jrm.signal.SignalAspect;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class TracksideScriptRuntime {
    private static final int maxCachedDisplays = 32;
    private static final ObjRenderer.ObjRenderOptions defaultOptions = ObjRenderer.ObjRenderOptions.builder()
            .backfaceCulling(true)
            .build();
    private static final LinkedHashMap<DisplayKey, TracksideScriptRuntime> displays = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<ObjModelBlockEntity, TracksideScriptRuntime> crossingAnimations = new WeakHashMap<>();
    private static final List<ResourceLocation> freeTextures = new ArrayList<>();
    private static int nextTextureId;
    private final TracksideModel model;
    private final Map<String, ScriptDrawSurface> surfaces = new HashMap<>();
    private final Map<String, ResourceLocation> materialTextures = new HashMap<>();
    private final Map<String, Float> screenBrightness = new HashMap<>();
    private final Map<String, Integer> tints = new HashMap<>();
    private final Map<String, Float> emissive = new HashMap<>();
    private final Set<String> fullBrightMaterials = new HashSet<>();
    private final Map<String, ObjTransform> transforms = new HashMap<>();
    private Map<String, ObjTransform> animatedTransforms;
    private ObjRenderer.ObjRenderOptions options;
    private boolean hasAnimation;
    private Scriptable scope;
    private Function animate;

    private TracksideScriptRuntime(TracksideModel model) {
        this.model = model;
    }

    public static ObjRenderer.ObjRenderOptions renderOptions(DirectionalSpeedLimitSignBlockEntity blockEntity, TracksideModel model) {
        if (model.script() == null) {
            return defaultOptions;
        }

        return display(model, Map.of("speed_limit", blockEntity.getSpeedLimit()), blockEntity.getOverlayId()).options;
    }

    public static ObjRenderer.ObjRenderOptions renderOptions(ObjModelBlockEntity blockEntity, TracksideModel model, float partialTick) {
        if (model.script() == null) {
            return defaultOptions;
        }

        SignalRouteAspects signalAspects = blockEntity.signalAspects();
        if (signalAspects != null) {
            String aspect = aspectName(signalAspects.forwardAspect());
            Map<String, String> data = blockEntity.getBlockState().getBlock() instanceof ObjDualRouteSignalBlock
                    ? Map.of("aspect", aspect, "diverging_aspect", aspectName(signalAspects.divergingAspect()))
                    : Map.of("aspect", aspect);
            return display(model, data, "").options;
        }

        long gameTime = blockEntity.getLevel().getGameTime();
        boolean crossingActive = blockEntity.isCrossingActive();
        boolean flashPhase = crossingActive && CrossingBehavior.isFirstLampPhase(gameTime);
        Map<String, Boolean> data = Map.of("crossing_active", crossingActive, "flash_phase", flashPhase);
        TracksideScriptRuntime display = display(model, data, "");
        if (!display.hasAnimation) {
            return display.options;
        }

        TracksideScriptRuntime animation = crossingAnimations.get(blockEntity);
        if (animation == null || animation.model != model) {
            animation = new TracksideScriptRuntime(model);
            animation.loadAnimation(data);
            crossingAnimations.put(blockEntity, animation);
        }

        return animation.animate(display, data, blockEntity.barrierAngleDeg(partialTick), gameTime + (double) partialTick);
    }

    private static String aspectName(SignalAspect aspect) {
        return aspect == null ? "off" : aspect.name().toLowerCase(Locale.ROOT);
    }

    private static TracksideScriptRuntime display(TracksideModel model, Map<String, ?> data, String overlayId) {
        DisplayKey key = new DisplayKey(model, data, overlayId);
        TracksideScriptRuntime display = displays.get(key);
        if (display != null) {
            return display;
        }

        display = new TracksideScriptRuntime(model);
        Context context = Context.enter();
        try {
            Scriptable scope = display.runScript(context, data, overlayId);
            for (Map.Entry<String, ScriptDrawSurface> entry : display.surfaces.entrySet()) {
                entry.getValue().upload();
                display.materialTextures.put(entry.getKey(), entry.getValue().texture());
            }

            display.hasAnimation = ScriptableObject.getProperty(scope, "animate") instanceof Function;
            display.options = display.buildOptions(display.transforms);
        } catch (RuntimeException exception) {
            display.release();
            display.options = defaultOptions;
            Constants.LOGGER.warn("Failed to render trackside script for {}", model.script().scriptId(), exception);
        } finally {
            Context.exit();
        }

        if (displays.size() >= maxCachedDisplays) {
            TracksideScriptRuntime removed = displays.pollFirstEntry().getValue();
            RenderSystem.recordRenderCall(removed::release);
        }

        displays.put(key, display);
        return display;
    }

    ScriptDrawSurface drawMaterial(String material, int width, int height, double brightnessPercent, boolean fullBright) {
        if (animatedTransforms != null || !model.model().materialMeshes().containsKey(material)) {
            return null;
        }

        ScriptDrawSurface surface = surfaces.get(material);
        if (surface == null) {
            ResourceLocation texture;
            if (freeTextures.isEmpty()) {
                texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dynamic/trackside/" + nextTextureId++);
            } else {
                texture = freeTextures.remove(freeTextures.size() - 1);
            }

            surface = new ScriptDrawSurface(texture, width, height);
            surfaces.put(material, surface);
        }

        tints.put(material, 0xFFFFFF);
        screenBrightness.put(material, (float) Mth.clamp(brightnessPercent / 100.0, 0.0, 1.0));
        if (fullBright) {
            fullBrightMaterials.add(material);
        } else {
            fullBrightMaterials.remove(material);
        }

        return surface;
    }

    void emissiveMaterial(String material, double brightness, Integer color, boolean fullBright) {
        if (animatedTransforms != null) {
            return;
        }

        if (color != null) {
            tints.put(material, color);
        }

        float glow = (float) Mth.clamp(brightness, 0.0, 1.0);
        if (glow <= 0.0f) {
            return;
        }

        emissive.put(material, Math.max(emissive.getOrDefault(material, 0.0f), glow));
        if (fullBright) {
            fullBrightMaterials.add(material);
        }
    }

    void rotate(String part, ScriptAxis axis, double degrees, Vec3 pivot) {
        Map<String, ObjTransform> partTransforms = animatedTransforms == null ? transforms : animatedTransforms;
        ObjTransform current = partTransforms.get(part);
        Vec3 rotation = current != null && current.pivot().equals(pivot) ? current.rotationDeg() : Vec3.ZERO;
        Vec3 nextRotation = switch (axis) {
            case X -> rotation.add(degrees, 0.0, 0.0);
            case Y -> rotation.add(0.0, degrees, 0.0);
            case Z -> rotation.add(0.0, 0.0, degrees);
        };
        partTransforms.put(part, new ObjTransform(Vec3.ZERO, nextRotation, pivot));
    }

    private Scriptable runScript(Context context, Map<String, ?> data, String overlayId) {
        context.setLanguageVersion(Context.VERSION_ES6);
        Scriptable scope = ScriptObjects.createTracksideScope(context, this, data, overlayId);
        model.script().program().exec(context, scope, scope);
        return scope;
    }

    private void loadAnimation(Map<String, Boolean> data) {
        Context context = Context.enter();
        try {
            Scriptable scope = runScript(context, data, "");
            if (ScriptableObject.getProperty(scope, "animate") instanceof Function animate) {
                this.scope = scope;
                this.animate = animate;
            }
        } catch (RuntimeException exception) {
            Constants.LOGGER.warn("Failed to load trackside animation for {}", model.script().scriptId(), exception);
        } finally {
            release();
            Context.exit();
        }
    }

    private ObjRenderer.ObjRenderOptions animate(TracksideScriptRuntime baseDisplay, Map<String, Boolean> data, float barrierAngleDegrees, double gameTime) {
        if (animate == null) {
            return baseDisplay.options;
        }

        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            ScriptObjects.putGlobals(scope, data);

            animatedTransforms = new HashMap<>(baseDisplay.transforms);
            animate.call(context, scope, scope, new Object[]{barrierAngleDegrees, gameTime});
            return baseDisplay.buildOptions(animatedTransforms);
        } catch (RuntimeException exception) {
            animate = null;
            Constants.LOGGER.warn("Failed to animate trackside script for {}", model.script().scriptId(), exception);
            return baseDisplay.options;
        } finally {
            animatedTransforms = null;
            Context.exit();
        }
    }

    private ObjRenderer.ObjRenderOptions buildOptions(Map<String, ObjTransform> transforms) {
        return ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(true)
                .tints(tints)
                .transforms(transforms)
                .emissive(emissive)
                .materialTextures(materialTextures)
                .screenBrightness(screenBrightness)
                .fullBrightMaterials(fullBrightMaterials)
                .build();
    }

    public static void clear() {
        for (TracksideScriptRuntime display : displays.values()) {
            display.release();
        }

        displays.clear();
        crossingAnimations.clear();
    }

    private void release() {
        for (ScriptDrawSurface surface : surfaces.values()) {
            surface.close();
            freeTextures.add(surface.texture());
        }

        surfaces.clear();
    }

    private record DisplayKey(TracksideModel model, Map<String, ?> data, String overlayId) {}
}
