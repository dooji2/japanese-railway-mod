package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.BmpTextureLoader;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.render.cache.ObjStaticRenderCache;
import com.dooji.jrm.client.render.cache.RailJunctionRenderCache;
import com.dooji.jrm.client.render.cache.RailSegmentRenderCache;
import com.dooji.jrm.util.JRMResources;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RailModelRegistry implements ResourceManagerReloadListener {
    public static final RailModelRegistry instance = new RailModelRegistry();
    private static final ResourceLocation registryId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "rail_models");
    private static final ResourceLocation defaultId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "default");
    private static final Map<ResourceLocation, RailModel> models = new LinkedHashMap<>();
    private static final Map<ResourceLocation, RailModelOption> options = new LinkedHashMap<>();

    public static RailModel getDefault() {
        RailModel model = models.get(defaultId);

        if (model != null) {
            return model;
        }

        return models.values().stream().findFirst().orElse(null);
    }

    public static RailModel get(ResourceLocation modelId) {
        if (modelId != null) {
            RailModel model = models.get(modelId);
            if (model != null) {
                return model;
            }
        }
        
        return getDefault();
    }

    public String getName() {
        return registryId.toString();
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        BmpTextureLoader.reset();
        ObjStaticRenderCache.clear();
        RailSegmentRenderCache.clear();
        RailJunctionRenderCache.clear();
        models.clear();
        options.clear();
        Map<ResourceLocation, Resource> resources = resourceManager.listResources("tracks", path -> path.getPath().endsWith("default.json"));
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8))) {
                JsonObject root = GsonHelper.parse(reader);
                JsonObject types = root.has("track_types") ? GsonHelper.getAsJsonObject(root, "track_types") : new JsonObject();
                for (Map.Entry<String, JsonElement> typeEntry : types.entrySet()) {
                    if (!typeEntry.getValue().isJsonObject()) {
                        continue;
                    }

                    String typeId = typeEntry.getKey();
                    JsonObject type = typeEntry.getValue().getAsJsonObject();
                    JsonObject modelObj = GsonHelper.getAsJsonObject(type, "model");
                    String objRaw = GsonHelper.getAsString(modelObj, "modelFile");
                    String mtlRaw = GsonHelper.getAsString(modelObj, "mtlPath");
                    ResourceLocation objPath = JRMResources.parsePath(objRaw);
                    ResourceLocation mtlPath = JRMResources.parsePath(mtlRaw);
                    ModelTransform transform = ModelTransform.fromJson(modelObj.has("transform") ? GsonHelper.getAsJsonObject(modelObj, "transform") : null);
                    ObjModel model = ObjModel.load(resourceManager, objPath, mtlPath);
                    if (model == null) {
                        Constants.LOGGER.warn("Rail model {} missing OBJ", typeId);
                        continue;
                    }

                    double pieceLength = GsonHelper.getAsDouble(type, "pieceLength", 1.0);
                    double railHeight = GsonHelper.getAsDouble(type, "railHeight", 0.0);
                    double componentHeight = GsonHelper.getAsDouble(type, "componentHeight", 0.0);
                    double gauge = GsonHelper.getAsDouble(type, "gauge");
                    JsonObject proceduralJunctionObject = type.has("proceduralJunction") ? GsonHelper.getAsJsonObject(type, "proceduralJunction") : null;
                    ProceduralJunction proceduralJunction = ProceduralJunction.fromJson(proceduralJunctionObject, gauge);
                    ResourceLocation railModelId = JRMResources.parseId(typeId);

                    JsonObject uiObject = GsonHelper.getAsJsonObject(type, "ui");
                    ResourceLocation icon = JRMResources.parsePath(GsonHelper.getAsString(uiObject, "icon"));
                    ResourceLocation details = JRMResources.parsePath(GsonHelper.getAsString(uiObject, "details"));
                    ResourceLocation descriptionText = JRMResources.parsePath(GsonHelper.getAsString(uiObject, "descriptionText"));

                    ObjRenderer.ObjRenderOptions nonRailOptions = buildNonRailOptions(model, proceduralJunction);
                    models.put(railModelId, new RailModel(model, transform, pieceLength, railHeight, componentHeight, gauge, proceduralJunction, nonRailOptions));
                    options.put(railModelId, new RailModelOption(railModelId, icon, details, descriptionText));
                }
            } catch (Exception e) {
                Constants.LOGGER.warn("Failed to load rail models from {}", entry.getKey(), e);
            }
        }
    }

    public static List<RailModelOption> listOptions() {
        return List.copyOf(options.values());
    }

    private static ObjRenderer.ObjRenderOptions buildNonRailOptions(ObjModel model, ProceduralJunction proceduralJunction) {
        if (proceduralJunction == null) {
            return null;
        }

        Set<String> materials = new HashSet<>(model.materialMeshes().keySet());
        materials.remove(proceduralJunction.railMaterial());

        return materials.isEmpty() ? null : ObjRenderer.ObjRenderOptions.builder().includeMaterials(materials).build();
    }

    public record RailModel(ObjModel model, ModelTransform transform, double pieceLength, double railHeight, double componentHeight, double gauge, ProceduralJunction proceduralJunction, ObjRenderer.ObjRenderOptions nonRailOptions) {}
    public record RailModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
    public record ProceduralJunction(String railMaterial, double gauge, double railFootWidth, double railHeadWidth, double bladeLength, double bladeTaperLength, double bladeOpenGap, double flangewayWidth, double checkRailLength, double wingRailLength) {
        private static ProceduralJunction fromJson(JsonObject json, double gauge) {
            if (json == null) {
                return null;
            }

            return new ProceduralJunction(
                    GsonHelper.getAsString(json, "railMaterial", "rail"),
                    gauge, GsonHelper.getAsDouble(json, "railFootWidth", 0.1227),
                    GsonHelper.getAsDouble(json, "railHeadWidth", 0.0615), GsonHelper.getAsDouble(json, "bladeLength", 4.2),
                    GsonHelper.getAsDouble(json, "bladeTaperLength", 2.0), GsonHelper.getAsDouble(json, "bladeOpenGap", 0.105),
                    GsonHelper.getAsDouble(json, "flangewayWidth", 0.045), GsonHelper.getAsDouble(json, "checkRailLength", 1.6),
                    GsonHelper.getAsDouble(json, "wingRailLength", 1.5)
            );
        }
    }
}
