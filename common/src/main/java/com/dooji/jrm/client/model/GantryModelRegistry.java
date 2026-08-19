package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.BmpTextureLoader;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.render.cache.ObjStaticRenderCache;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GantryModelRegistry implements ResourceManagerReloadListener {
    public static final GantryModelRegistry instance = new GantryModelRegistry();
    private static final ResourceLocation registryId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "gantry_models");
    private static final ResourceLocation defaultId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "1t_gantry");
    private static final Map<ResourceLocation, GantryModel> models = new LinkedHashMap<>();
    private static final Map<ResourceLocation, GantryModelOption> options = new LinkedHashMap<>();

    public static GantryModel getDefault() {
        GantryModel model = models.get(defaultId);

        if (model != null) {
            return model;
        }

        return models.values().stream().findFirst().orElse(null);
    }

    public static GantryModel get(ResourceLocation modelId) {
        if (modelId != null) {
            GantryModel model = models.get(modelId);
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
        models.clear();
        options.clear();
        Map<ResourceLocation, Resource> resources = resourceManager.listResources("gantries", path -> path.getPath().endsWith("default.json"));
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8))) {
                JsonObject root = GsonHelper.parse(reader);
                JsonObject types = root.has("gantry_types") ? GsonHelper.getAsJsonObject(root, "gantry_types") : new JsonObject();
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
                        Constants.LOGGER.warn("Gantry model {} missing OBJ", typeId);
                        continue;
                    }

                    int tracks = GsonHelper.getAsInt(type, "tracks", 1);

                    Map<String, ConnectionPoint> connections = new LinkedHashMap<>();
                    JsonObject connectionObj = GsonHelper.getAsJsonObject(type, "connections");
                    for (Map.Entry<String, JsonElement> connectionEntry : connectionObj.entrySet()) {
                        JsonObject connection = connectionEntry.getValue().getAsJsonObject();
                        String partName = GsonHelper.getAsString(connection, "part");
                        String autoWire = GsonHelper.getAsString(connection, "auto", "");
                        if (!model.partBounds().containsKey(partName)) {
                            Constants.LOGGER.warn("Gantry model {} missing connection part {}", typeId, partName);
                            continue;
                        }

                        connections.put(connectionEntry.getKey(), new ConnectionPoint(partName, autoWire));
                    }

                    ResourceLocation gantryModelId = JRMResources.parseId(typeId);

                    JsonObject uiObject = GsonHelper.getAsJsonObject(type, "ui");
                    ResourceLocation icon = JRMResources.parsePath(GsonHelper.getAsString(uiObject, "icon"));
                    ResourceLocation details = JRMResources.parsePath(GsonHelper.getAsString(uiObject, "details"));
                    ResourceLocation descriptionText = JRMResources.parsePath(GsonHelper.getAsString(uiObject, "descriptionText"));

                    models.put(gantryModelId, new GantryModel(model, transform, tracks, Map.copyOf(connections)));
                    options.put(gantryModelId, new GantryModelOption(gantryModelId, icon, details, descriptionText));
                }
            } catch (Exception e) {
                Constants.LOGGER.warn("Failed to load gantry models from {}", entry.getKey(), e);
            }
        }
    }

    public static List<GantryModelOption> listOptions() {
        return List.copyOf(options.values());
    }

    public record GantryModel(ObjModel model, ModelTransform transform, int tracks, Map<String, ConnectionPoint> connections) {}
    public record ConnectionPoint(String partName, String autoWire) {}
    public record GantryModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
