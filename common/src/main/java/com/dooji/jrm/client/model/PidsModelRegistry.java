package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.script.RailwayPidsDisplay;
import com.dooji.jrm.client.script.TrainScript;
import com.dooji.jrm.client.script.TrainScriptParser;
import com.dooji.jrm.train.script.TrainScriptSourceLoader;
import com.dooji.jrm.util.JRMResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PidsModelRegistry {
    private static final ResourceLocation legacyId = JRMResources.parseId("railway_pids_1980");
    private static final Map<ResourceLocation, PidsModel> models = new LinkedHashMap<>();
    private static final Map<ResourceLocation, PidsModelOption> options = new LinkedHashMap<>();

    private PidsModelRegistry() {
    }

    public static PidsModel get(ResourceLocation modelId) {
        PidsModel model = models.get(modelId);
        if (model != null) {
            return model;
        }

        return models.get(legacyId);
    }

    public static List<PidsModelOption> listOptions() {
        return List.copyOf(options.values());
    }

    static void reload(ResourceManager manager) {
        RailwayPidsDisplay.clear();
        models.clear();
        options.clear();
        models.put(legacyId, new PidsModel(ObjBlockModelRegistry.get(legacyId), null, "", ""));
        options.put(legacyId, new PidsModelOption(legacyId,
                JRMResources.parsePath("textures/item/railway_pids_1980.png"), JRMResources.parsePath("textures/gui/pids/railway_pids_1980.png"),
                JRMResources.parsePath("pids/railway_pids_1980/description.txt")));

        Map<ResourceLocation, Resource> resources = manager.listResources("pids", path -> path.getPath().endsWith("/pids.json"));
        for (Map.Entry<ResourceLocation, Resource> file : resources.entrySet()) {
            ResourceLocation pidsFile = file.getKey();
            String folder = pidsFile.getPath().substring(0, pidsFile.getPath().lastIndexOf('/'));
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getValue().open(), StandardCharsets.UTF_8))) {
                JsonObject root = GsonHelper.parse(reader);
                JsonArray pidsModels = root.has("pids") ? GsonHelper.getAsJsonArray(root, "pids") : new JsonArray();
                for (JsonElement el : pidsModels) {
                    if (!el.isJsonObject()) {
                        continue;
                    }

                    JsonObject pids = el.getAsJsonObject();
                    String idRaw = GsonHelper.getAsString(pids, "id", "");
                    if (idRaw.isEmpty()) {
                        continue;
                    }

                    ResourceLocation pidsId = JRMResources.parseId(idRaw);
                    if (legacyId.equals(pidsId)) {
                        continue;
                    }

                    JsonObject modelObj = GsonHelper.getAsJsonObject(pids, "model");
                    ResourceLocation objPath = JRMResources.parsePath(GsonHelper.getAsString(modelObj, "obj"));
                    ResourceLocation mtlPath = JRMResources.parsePath(GsonHelper.getAsString(modelObj, "mtl"));
                    ObjModel model = ObjModel.load(manager, objPath, mtlPath);
                    String screenMaterial = GsonHelper.getAsString(pids, "screenMaterial", "screen");
                    if (model == null || !model.materialMeshes().containsKey(screenMaterial)) {
                        Constants.LOGGER.warn("PIDS model {} is missing its OBJ or screen material {}", pidsId, screenMaterial);
                        continue;
                    }

                    ResourceLocation scriptPath = JRMResources.parseScriptPath(GsonHelper.getAsString(pids, "script"), pidsFile.getNamespace(), folder);
                    TrainScript script = TrainScriptParser.parse(pidsId.toString(), TrainScriptSourceLoader.load(manager, scriptPath));
                    JsonObject ui = GsonHelper.getAsJsonObject(pids, "ui");
                    ResourceLocation icon = JRMResources.parsePath(GsonHelper.getAsString(ui, "icon"));
                    ResourceLocation details = JRMResources.parsePath(GsonHelper.getAsString(ui, "details"));
                    ResourceLocation descriptionText = JRMResources.parsePath(GsonHelper.getAsString(ui, "descriptionText"));
                    String directionHeadingLabel = GsonHelper.getAsString(ui, "directionHeadingLabel", "screen.jrm.railway_pids.direction_heading");
                    models.put(pidsId, new PidsModel(model, script, screenMaterial, directionHeadingLabel));
                    options.put(pidsId, new PidsModelOption(pidsId, icon, details, descriptionText));
                }
            } catch (Exception exception) {
                Constants.LOGGER.warn("Failed to load PIDS models from {}", file.getKey(), exception);
            }
        }
    }

    public record PidsModel(ObjModel model, TrainScript script, String screenMaterial, String directionHeadingLabel) {}
    public record PidsModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
