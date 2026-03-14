package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.BmpTextureLoader;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.util.JRMResourceUtil;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        models.clear();
        options.clear();
        Map<ResourceLocation, Resource> resources = resourceManager.listResources("tracks", path -> path.getPath().endsWith("default.json"));
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(entry.getValue().open()))) {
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
                    ResourceLocation objPath = parsePath(objRaw);
                    ResourceLocation mtlPath = parsePath(mtlRaw);
                    ModelTransform transform = ModelTransform.fromJson(modelObj.has("transform") ? GsonHelper.getAsJsonObject(modelObj, "transform") : null);
                    ObjModel model = ObjModel.load(resourceManager, objPath, mtlPath);
                    if (model == null) {
                        Constants.LOGGER.warn("Rail model {} missing OBJ", typeId);
                        continue;
                    }

                    double pieceLength = GsonHelper.getAsDouble(type, "pieceLength", 1.0);
                    double railHeight = GsonHelper.getAsDouble(type, "railHeight", 0.0);
                    double componentHeight = GsonHelper.getAsDouble(type, "componentHeight", 0.0);
                    ResourceLocation railModelId = parseId(typeId);

                    JsonObject uiObject = GsonHelper.getAsJsonObject(type, "ui");
                    ResourceLocation icon = parsePath(GsonHelper.getAsString(uiObject, "icon"));
                    ResourceLocation details = parsePath(GsonHelper.getAsString(uiObject, "details"));
                    ResourceLocation descriptionText = parsePath(GsonHelper.getAsString(uiObject, "descriptionText"));

                    models.put(railModelId, new RailModel(model, transform, pieceLength, railHeight, componentHeight));
                    options.put(railModelId, new RailModelOption(railModelId, icon, details, descriptionText));
                }
            } catch (Exception e) {
                Constants.LOGGER.warn("Failed to load rail models from {}", entry.getKey(), e);
            }
        }
    }

    private static ResourceLocation parsePath(String value) {
        return JRMResourceUtil.parsePath(value);
    }

    private static ResourceLocation parseId(String value) {
        return JRMResourceUtil.parseId(value);
    }

    public static List<RailModelOption> listOptions() {
        return List.copyOf(options.values());
    }

    public record RailModel(ObjModel model, ModelTransform transform, double pieceLength, double railHeight, double componentHeight) {}
    public record RailModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
