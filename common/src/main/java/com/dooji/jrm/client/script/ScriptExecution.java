package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.ObjBlockModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.util.JRMResources;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ScriptExecution {
    private final Map<String, Double> vars = new HashMap<>();
    private final Map<String, String> stringVars = new HashMap<>();
    private final Map<String, ObjTransform> transforms = new HashMap<>();
    private final Map<String, Float> emissive = new HashMap<>();
    private final Map<String, Integer> emissiveColors = new HashMap<>();
    private final List<TrainScriptRuntime.ScriptObj> objects = new ArrayList<>();
    private final Map<String, ScriptDrawSurface> drawSurfacesByMaterial = new HashMap<>();
    private final Map<String, Float> screenBrightnessByMaterial = new HashMap<>();
    private final Set<String> fullBrightParts = new LinkedHashSet<>();
    private final Set<String> fullBrightMaterials = new LinkedHashSet<>();
    private final Set<String> hiddenParts = new LinkedHashSet<>();
    private final Map<String, ObjTransform> transformsView = Collections.unmodifiableMap(transforms);
    private final Map<String, Float> emissiveView = Collections.unmodifiableMap(emissive);
    private final Map<String, Integer> emissiveColorsView = Collections.unmodifiableMap(emissiveColors);
    private final Set<String> fullBrightPartsView = Collections.unmodifiableSet(fullBrightParts);
    private final Set<String> fullBrightMaterialsView = Collections.unmodifiableSet(fullBrightMaterials);
    private final Set<String> hiddenPartsView = Collections.unmodifiableSet(hiddenParts);
    private final Map<String, List<String>> patternCache = new HashMap<>();
    private final Map<String, Matrix4f> boneTransforms = new HashMap<>();
    private final ObjModel model;
    private final ScriptTrainData trainData;
    private final String drawOwnerKey;
    private String activeScriptId = "script";

    ScriptExecution(TrainEntity train, TrainBogieEntity bogie, ObjModel model, float partialTicks) {
        this.model = model;
        trainData = new ScriptTrainData(train, bogie, model, vars, stringVars);
        int trainId = train != null ? train.getId() : -1;
        int bogieId = bogie != null ? bogie.getId() : -1;
        drawOwnerKey = trainId + ":" + bogieId + ":" + System.identityHashCode(model);
        trainData.init(partialTicks);
    }

    public Map<String, ObjTransform> transforms() {
        return transformsView;
    }

    Map<String, Double> vars() {
        return vars;
    }

    Map<String, String> stringVars() {
        return stringVars;
    }

    public Map<String, Float> emissive() {
        return emissiveView;
    }

    public Map<String, Integer> emissiveColors() {
        return emissiveColorsView;
    }

    public List<TrainScriptRuntime.ScriptObj> objects() {
        return objects;
    }

    public Set<String> hiddenParts() {
        return hiddenPartsView;
    }

    public Set<String> fullBrightParts() {
        return fullBrightPartsView;
    }

    public Set<String> fullBrightMaterials() {
        return fullBrightMaterialsView;
    }

    public Map<String, ResourceLocation> materialTextures() {
        if (drawSurfacesByMaterial.isEmpty()) {
            return Map.of();
        }

        Map<String, ResourceLocation> textures = new HashMap<>();
        for (Map.Entry<String, ScriptDrawSurface> entry : drawSurfacesByMaterial.entrySet()) {
            entry.getValue().upload();
            textures.put(entry.getKey(), entry.getValue().texture());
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

    public Map<String, Float> screenBrightness() {
        if (drawSurfacesByMaterial.isEmpty()) {
            return Map.of();
        }

        Map<String, Float> brightness = new HashMap<>();
        for (Map.Entry<String, ScriptDrawSurface> entry : drawSurfacesByMaterial.entrySet()) {
            if (entry.getValue().uploaded()) {
                brightness.put(entry.getKey(), screenBrightnessByMaterial.getOrDefault(entry.getKey(), 1.0f));
            }
        }

        return brightness.isEmpty() ? Map.of() : brightness;
    }

    public void setActiveScriptId(String scriptId) {
        if (scriptId != null && !scriptId.isBlank()) {
            activeScriptId = scriptId;
        }
    }

    Object getTrainPropertyValue(String name) {
        return trainData.getPropertyValue(name);
    }

    Object getInputPropertyValue(String name) {
        return trainData.getInputPropertyValue(name);
    }

    Double contactWireY(double x, double y, double z) {
        return trainData.contactWireY(x, y, z);
    }

    ScriptPathData pathData(double behindDistanceM, double aheadDistanceM) {
        return trainData.pathData(behindDistanceM, aheadDistanceM);
    }

    String currentRouteStopName(int stopIndex) {
        return trainData.currentRouteStopName(stopIndex);
    }

    String currentRouteStopPlatform(int stopIndex) {
        return trainData.currentRouteStopPlatform(stopIndex);
    }

    String routeStopName(int stopIndex) {
        return trainData.routeStopName(stopIndex);
    }

    String routeStopPlatform(int stopIndex) {
        return trainData.routeStopPlatform(stopIndex);
    }

    ScriptDrawSurface drawMaterial(String material, int width, int height, double brightnessPercent, boolean fullBright) {
        String normalizedMaterial = material == null ? "" : material.trim();
        if (normalizedMaterial.isEmpty()) {
            normalizedMaterial = "default";
        }

        screenBrightnessByMaterial.put(normalizedMaterial, (float) Mth.clamp(brightnessPercent / 100.0, 0.0, 1.0));
        if (fullBright) {
            fullBrightMaterials.add(normalizedMaterial);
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

    public void rotate(String pattern, double degrees) {
        if (degrees == 0.0) {
            return;
        }

        for (String part : resolvePattern(pattern)) {
            ObjTransform current = transforms.get(part);
            if (current == null || current.axis().lengthSqr() <= 1.0e-9) {
                continue;
            }

            transforms.put(part, current.withAxisRotation(current.axisRotationDeg() + degrees));
        }
    }

    public void axis(String pattern, double x, double y, double z, double axisX, double axisY, double axisZ) {
        Vec3 pivot = new Vec3(x, y, z);
        Vec3 axis = new Vec3(axisX, axisY, axisZ);
        for (String part : resolvePattern(pattern)) {
            ObjModel.Bounds bounds = model.partBounds().get(part);
            if (bounds == null) {
                continue;
            }

            Vec3 defaultPivot = new Vec3((bounds.minX() + bounds.maxX()) * 0.5, (bounds.minY() + bounds.maxY()) * 0.5, (bounds.minZ() + bounds.maxZ()) * 0.5);
            ObjTransform current = transforms.getOrDefault(part, new ObjTransform(Vec3.ZERO, Vec3.ZERO, defaultPivot));
            transforms.put(part, current.withAxis(pivot, axis));
        }
    }

    public void bone(String name, String parent, List<String> parts, double pivotX, double pivotY, double pivotZ, ScriptAxis axis, double rotation) {
        String boneName = activeScriptId + ":" + name;
        Matrix4f parentTransform = parent.isEmpty() ? null : boneTransforms.get(activeScriptId + ":" + parent);
        if (!parent.isEmpty() && parentTransform == null) {
            return;
        }

        Matrix4f transform = parentTransform == null ? new Matrix4f() : new Matrix4f(parentTransform);
        transform.translate((float) pivotX, (float) pivotY, (float) pivotZ);
        switch (axis) {
            case X -> transform.rotateX((float) (rotation * Mth.DEG_TO_RAD));
            case Y -> transform.rotateY((float) (rotation * Mth.DEG_TO_RAD));
            case Z -> transform.rotateZ((float) (rotation * Mth.DEG_TO_RAD));
        }

        transform.translate((float) -pivotX, (float) -pivotY, (float) -pivotZ);
        boneTransforms.put(boneName, transform);

        Quaternionf combinedRotation = transform.getNormalizedRotation(new Quaternionf());
        Vector3f localOffset = transform.getTranslation(new Vector3f());
        combinedRotation.transformInverse(localOffset);
        Vector3f rotationDegrees = combinedRotation.getEulerAnglesXYZ(new Vector3f()).mul(Mth.RAD_TO_DEG);
        ObjTransform boneTransform = new ObjTransform(new Vec3(localOffset.x, localOffset.y, localOffset.z), new Vec3(rotationDegrees.x, rotationDegrees.y, rotationDegrees.z), Vec3.ZERO);
        for (String part : parts) {
            transforms.put(part, boneTransform);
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

    public void renderObj(String name, String model, double x, double y, double z, double rx, double ry, double rz, double scale) {
        ObjModel objModel = resolveObjModel(model);
        if (objModel != null) {
            addObject(new TrainScriptRuntime.ScriptObj(name, objModel, new Vec3(x, y, z), new Vec3(rx, ry, rz), scale, null, null, false, false));
        }
    }

    public boolean renderCoupledObj(String name, String model, TrainCouplerEnd end, double x, double y, double z, boolean shared, boolean hasOtherPos, double otherX, double otherY, double otherZ, boolean rigid) {
        if (!trainData.canRenderCoupledObj(end)) {
            return false;
        }

        ObjModel objModel = resolveObjModel(model);
        if (objModel == null || !rigid && objModel.bounds().maxZ() <= objModel.bounds().minZ()) {
            return false;
        }

        Vec3 pos = new Vec3(x, y, z);
        Vec3 otherPos = hasOtherPos ? new Vec3(otherX, otherY, otherZ) : pos;
        addObject(new TrainScriptRuntime.ScriptObj(name, objModel, pos, Vec3.ZERO, 1.0, end, otherPos, shared, rigid));
        return true;
    }

    private static ObjModel resolveObjModel(String model) {
        String modelValue = model == null ? "" : model.trim();
        ResourceLocation modelId = modelValue.isEmpty() ? null : JRMResources.parseId(modelValue);
        return modelId != null ? ObjBlockModelRegistry.get(modelId) : null;
    }

    private void addObject(TrainScriptRuntime.ScriptObj object) {
        objects.add(object);
        patternCache.clear();
    }

    public void buttonPress(String pattern, ScriptAxis axis, double startSeconds, double untilSeconds, double distance, double rotX, double rotY, double rotZ) {
        double time = vars.getOrDefault("time_sec", 0.0);
        if (time < startSeconds) {
            return;
        }

        double remaining = untilSeconds - vars.getOrDefault("time_sec", 0.0);
        if (remaining <= 0.0) {
            return;
        }

        double press = Mth.clamp((time - startSeconds) / 0.08, 0.0, 1.0);
        double release = Mth.clamp(remaining / 0.08, 0.0, 1.0);
        double amount = distance * Math.min(press, release);
        Vec3 direction = switch (axis) {
            case X -> new Vec3(1.0, 0.0, 0.0);
            case Y -> new Vec3(0.0, 1.0, 0.0);
            case Z -> new Vec3(0.0, 0.0, 1.0);
        };
        direction = direction.xRot((float) (rotX * Mth.DEG_TO_RAD)).yRot((float) (rotY * Mth.DEG_TO_RAD)).zRot((float) (rotZ * Mth.DEG_TO_RAD));
        offset(pattern, direction.x * amount, direction.y * amount, direction.z * amount);
    }

    public void emissive(String pattern, double value, Integer color, boolean fullBright) {
        applyEmissive(resolvePattern(pattern), value, color, fullBright);
    }

    public void emissiveMaterial(String pattern, double value, Integer color, boolean fullBright) {
        applyMaterialEmissive(resolveMaterial(pattern), value, color, fullBright);
    }

    private void applyEmissive(List<String> parts, double value, Integer color, boolean fullBright) {
        float glow = (float) Mth.clamp(value, 0.0, 1.0);
        if (glow <= 0.0f) {
            return;
        }

        for (String part : parts) {
            float current = emissive.getOrDefault(part, 0.0f);
            emissive.put(part, Math.max(current, glow));
            if (fullBright) {
                fullBrightParts.add(part);
            }

            if (color != null) {
                emissiveColors.put(part, color & 0xFFFFFF);
            }
        }
    }

    private void applyMaterialEmissive(List<String> materials, double value, Integer color, boolean fullBright) {
        float glow = (float) Mth.clamp(value, 0.0, 1.0);
        if (glow <= 0.0f) {
            return;
        }

        for (String material : materials) {
            float current = emissive.getOrDefault(material, 0.0f);
            emissive.put(material, Math.max(current, glow));
            if (fullBright) {
                fullBrightMaterials.add(material);
            }

            if (color != null) {
                emissiveColors.put(material, color & 0xFFFFFF);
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

    private List<String> resolveMaterial(String pattern) {
        Set<String> resolved = new LinkedHashSet<>();
        Map<String, List<String>> materialMeshes = model.materialMeshes();
        if (materialMeshes.containsKey(pattern)) {
            resolved.add(pattern);
        } else {
            boolean hasWildcard = pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0;
            for (String material : materialMeshes.keySet()) {
                if (hasWildcard ? globMatch(pattern, material) : material.startsWith(pattern)) {
                    resolved.add(material);
                }
            }
        }

        return resolved.isEmpty() ? List.of() : List.copyOf(resolved);
    }

    private List<String> resolvePattern(String pattern) {
        if (patternCache.containsKey(pattern)) {
            return patternCache.get(pattern);
        }

        Set<String> resolved = new LinkedHashSet<>();
        Map<String, ObjModel.Bounds> bounds = new HashMap<>(model.partBounds());
        for (TrainScriptRuntime.ScriptObj object : objects) {
            bounds.put(object.name(), object.model().bounds());
        }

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
