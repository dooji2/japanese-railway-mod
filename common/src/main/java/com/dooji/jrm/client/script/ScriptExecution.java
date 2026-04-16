package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ScriptExecution {
    private final Map<String, Double> vars = new HashMap<>();
    private final Map<String, String> stringVars = new HashMap<>();
    private final Map<String, Object> objectVars = new HashMap<>();
    private final Map<String, ObjTransform> transforms = new HashMap<>();
    private final Map<String, Float> emissive = new HashMap<>();
    private final Map<String, Integer> emissiveColors = new HashMap<>();
    private final Map<String, ScriptDrawSurface> drawSurfacesByMaterial = new HashMap<>();
    private final Set<String> hiddenParts = new LinkedHashSet<>();
    private final Map<String, ObjTransform> transformsView = Collections.unmodifiableMap(transforms);
    private final Map<String, Float> emissiveView = Collections.unmodifiableMap(emissive);
    private final Map<String, Integer> emissiveColorsView = Collections.unmodifiableMap(emissiveColors);
    private final Set<String> hiddenPartsView = Collections.unmodifiableSet(hiddenParts);
    private final Map<String, List<String>> patternCache = new HashMap<>();
    private final ObjModel model;
    private final ScriptObjects objects;
    private final ScriptTrainData trainData;
    private final String drawOwnerKey;
    private String activeScriptId = "script";

    ScriptExecution(TrainEntity train, ObjModel model, float partialTicks) {
        this.model = model;
        objects = new ScriptObjects(this, objectVars);
        trainData = new ScriptTrainData(train, model, vars, stringVars);
        int trainId = train != null ? train.getId() : -1;
        drawOwnerKey = trainId + ":" + System.identityHashCode(model);
        objects.initObjects();
        trainData.init(partialTicks);
    }

    public Map<String, ObjTransform> transforms() {
        return transformsView;
    }

    public Map<String, Float> emissive() {
        return emissiveView;
    }

    public Map<String, Integer> emissiveColors() {
        return emissiveColorsView;
    }

    public Set<String> hiddenParts() {
        return hiddenPartsView;
    }

    public Map<String, ResourceLocation> materialTextures() {
        if (drawSurfacesByMaterial.isEmpty()) {
            return Map.of();
        }

        Map<String, ResourceLocation> textures = new HashMap<>();
        for (Map.Entry<String, ScriptDrawSurface> entry : drawSurfacesByMaterial.entrySet()) {
            if (entry.getValue().uploaded()) {
                textures.put(entry.getKey(), entry.getValue().texture());
            }
        }

        return textures;
    }

    public Set<String> screenMaterials() {
        if (drawSurfacesByMaterial.isEmpty()) {
            return Set.of();
        }

        Set<String> materials = new LinkedHashSet<>();
        for (Map.Entry<String, ScriptDrawSurface> entry : drawSurfacesByMaterial.entrySet()) {
            if (entry.getValue().uploaded()) {
                materials.add(entry.getKey());
            }
        }

        return materials;
    }

    public void setActiveScriptId(String scriptId) {
        if (scriptId != null && !scriptId.isBlank()) {
            activeScriptId = scriptId;
        }
    }

    ScriptValue getValue(String name) {
        if (objectVars.containsKey(name)) {
            return ScriptValue.object(objectVars.get(name));
        }

        if (stringVars.containsKey(name)) {
            return ScriptValue.text(stringVars.get(name));
        }

        return ScriptValue.number(vars.getOrDefault(name, 0.0));
    }

    void setValue(String name, ScriptValue value) {
        if (value.object() != null) {
            objectVars.put(name, value.object());
            vars.remove(name);
            stringVars.remove(name);
        } else if (value.text() != null) {
            stringVars.put(name, value.asText());
            vars.remove(name);
            objectVars.remove(name);
        } else {
            vars.put(name, value.asNumber());
            stringVars.remove(name);
            objectVars.remove(name);
        }
    }

    ScriptValue getMemberValue(ScriptValue target, String name) {
        return objects.getMemberValue(target, name);
    }

    ScriptValue callValue(ScriptValue callee, List<ScriptValue> args) {
        return objects.callValue(callee, args);
    }

    ScriptValue getTrainPropertyValue(String name) {
        return trainData.getPropertyValue(name);
    }

    ScriptPathData pathData(double behindDistanceM, double aheadDistanceM) {
        return trainData.pathData(behindDistanceM, aheadDistanceM);
    }

    ScriptDrawSurface drawMaterial(String material, int width, int height) {
        String normalizedMaterial = material == null ? "" : material.trim();
        if (normalizedMaterial.isEmpty()) {
            normalizedMaterial = "default";
        }

        ScriptDrawSurface surface = ScriptDrawSurface.get(drawOwnerKey, normalizedMaterial, width, height);
        drawSurfacesByMaterial.put(normalizedMaterial, surface);
        return surface;
    }

    public void rotate(String pattern, ScriptAxis axis, double degrees) {
        if (degrees == 0.0) {
            return;
        }

        for (String part : resolvePattern(pattern)) {
            ObjModel.Bounds bounds = model.partBounds().get(part);
            if (bounds == null) {
                continue;
            }

            Vec3 pivot = new Vec3((bounds.minX() + bounds.maxX()) * 0.5, (bounds.minY() + bounds.maxY()) * 0.5, (bounds.minZ() + bounds.maxZ()) * 0.5);
            ObjTransform current = transforms.getOrDefault(part, new ObjTransform(Vec3.ZERO, Vec3.ZERO, pivot));
            Vec3 rot = current.rotationDeg();
            double rx = rot.x;
            double ry = rot.y;
            double rz = rot.z;
            switch (axis) {
                case X -> rx += degrees;
                case Y -> ry += degrees;
                case Z -> rz += degrees;
            }

            transforms.put(part, current.withRotation(new Vec3(rx, ry, rz)));
        }
    }

    public void offset(String pattern, double x, double y, double z) {
        if (x == 0.0 && y == 0.0 && z == 0.0) {
            return;
        }

        for (String part : resolvePattern(pattern)) {
            ObjModel.Bounds bounds = model.partBounds().get(part);
            if (bounds == null) {
                continue;
            }

            Vec3 pivot = new Vec3((bounds.minX() + bounds.maxX()) * 0.5, (bounds.minY() + bounds.maxY()) * 0.5, (bounds.minZ() + bounds.maxZ()) * 0.5);
            ObjTransform current = transforms.getOrDefault(part, new ObjTransform(Vec3.ZERO, Vec3.ZERO, pivot));
            Vec3 offset = current.offset();
            transforms.put(part, current.withOffset(new Vec3(offset.x + x, offset.y + y, offset.z + z)));
        }
    }

    public void emissive(String pattern, double value, Integer color) {
        float glow = (float) Mth.clamp(value, 0.0, 1.0);
        if (glow <= 0.0f) {
            return;
        }

        for (String part : resolvePattern(pattern)) {
            float current = emissive.getOrDefault(part, 0.0f);
            emissive.put(part, Math.max(current, glow));
            if (color != null) {
                emissiveColors.put(part, color & 0xFFFFFF);
            }
        }
    }

    public void setPartVisible(String pattern, boolean visible) {
        for (String part : resolvePattern(pattern)) {
            if (visible) {
                hiddenParts.remove(part);
            } else {
                hiddenParts.add(part);
            }
        }
    }

    public void log(String message) {
        logInternal(message);
    }

    void log(String message, ScriptValue value) {
        if (value == null) {
            logInternal(message);
            return;
        }

        logInternal(message + " " + value.asText());
    }

    void log(ScriptValue value) {
        if (value != null) {
            logInternal(value.asText());
        }
    }

    private List<String> resolvePattern(String pattern) {
        if (patternCache.containsKey(pattern)) {
            return patternCache.get(pattern);
        }

        Set<String> resolved = new LinkedHashSet<>();
        Map<String, ObjModel.Bounds> bounds = model.partBounds();
        boolean hasWildcard = pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0;
        if (!hasWildcard && bounds.containsKey(pattern)) {
            resolved.add(pattern);
        } else {
            for (String name : bounds.keySet()) {
                if (hasWildcard ? globMatch(pattern, name) : name.startsWith(pattern)) {
                    resolved.add(name);
                }
            }
        }

        List<String> resolvedParts = resolved.isEmpty() ? List.of() : List.copyOf(resolved);
        patternCache.put(pattern, resolvedParts);
        return resolvedParts;
    }

    private static boolean globMatch(String pattern, String value) {
        int patternIndex = 0;
        int valueIndex = 0;
        int starPatternIndex = -1;
        int matchedValueIndex = 0;
        while (valueIndex < value.length()) {
            if (patternIndex < pattern.length()) {
                char patternChar = pattern.charAt(patternIndex);
                if (patternChar == '?' || patternChar == value.charAt(valueIndex)) {
                    patternIndex++;
                    valueIndex++;
                    continue;
                }

                if (patternChar == '*') {
                    starPatternIndex = patternIndex++;
                    matchedValueIndex = valueIndex;
                    continue;
                }
            }

            if (starPatternIndex != -1) {
                patternIndex = starPatternIndex + 1;
                valueIndex = ++matchedValueIndex;
                continue;
            }

            return false;
        }

        while (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
            patternIndex++;
        }

        return patternIndex == pattern.length();
    }

    private void logInternal(String message) {
        if (message == null) {
            return;
        }

        Constants.LOGGER.info("[JRM Scripting] ({}) {}", activeScriptId, message);
    }
}
