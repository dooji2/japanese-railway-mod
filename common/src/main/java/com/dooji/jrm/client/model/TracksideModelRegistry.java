package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.script.TracksideScriptRuntime;
import com.dooji.jrm.client.script.TrainScript;
import com.dooji.jrm.client.script.TrainScriptParser;
import com.dooji.jrm.registry.JRMBlocks;
import com.dooji.jrm.train.script.TrainScriptSourceLoader;
import com.dooji.jrm.util.JRMResources;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.state.BlockState;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TracksideModelRegistry {
    private static final Map<ResourceLocation, Map<ResourceLocation, TracksideModel>> models = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Map<ResourceLocation, TracksideModelOption>> options = new LinkedHashMap<>();

    private TracksideModelRegistry() {
    }

    public static TracksideModel get(BlockState blockState, ResourceLocation modelId) {
        if (modelId == null) {
            return null;
        }

        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(blockState.getBlock());
        return models.getOrDefault(blockId, Map.of()).get(modelId);
    }

    public static List<TracksideModelOption> listOptions(ResourceLocation blockId) {
        List<TracksideModelOption> modelOptions = new ArrayList<>();
        modelOptions.add(new TracksideModelOption(blockId, null, null, null));
        modelOptions.addAll(options.getOrDefault(blockId, Map.of()).values());
        return List.copyOf(modelOptions);
    }

    static void reload(ResourceManager resourceManager) {
        TracksideScriptRuntime.clear();
        models.clear();
        options.clear();
        Map<ResourceLocation, Resource> resources = resourceManager.listResources("trackside", path -> path.getPath().endsWith("/model.json"));
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            ResourceLocation resourceLocation = entry.getKey();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8))) {
                JsonObject root = GsonHelper.parse(reader);
                ResourceLocation blockId = JRMResources.parseId(GsonHelper.getAsString(root, "block"));
                ResourceLocation modelId = JRMResources.parseId(GsonHelper.getAsString(root, "id"));
                if (!JRMBlocks.supportsTracksideModel(BuiltInRegistries.BLOCK.get(blockId))) {
                    Constants.LOGGER.warn("Trackside model {} targets unsupported block {}", modelId, blockId);
                    continue;
                }

                if (blockId.equals(modelId)) {
                    Constants.LOGGER.warn("Trackside model {} uses the default model ID", modelId);
                    continue;
                }

                JsonObject modelObj = GsonHelper.getAsJsonObject(root, "model");
                ResourceLocation objPath = JRMResources.parsePath(GsonHelper.getAsString(modelObj, "obj"));
                ResourceLocation mtlPath = JRMResources.parsePath(GsonHelper.getAsString(modelObj, "mtl"));
                ObjModel model = ObjModel.load(resourceManager, objPath, mtlPath);
                if (model == null) {
                    continue;
                }

                String anchorPartPrefix = GsonHelper.getAsString(modelObj, "anchorPart", "");
                String scriptFile = GsonHelper.getAsString(root, "script", "");
                TrainScript script = null;
                if (!scriptFile.isEmpty()) {
                    String folder = resourceLocation.getPath().substring(0, resourceLocation.getPath().lastIndexOf('/'));
                    ResourceLocation scriptPath = JRMResources.parseScriptPath(scriptFile, resourceLocation.getNamespace(), folder);
                    script = TrainScriptParser.parse(modelId.toString(), TrainScriptSourceLoader.load(resourceManager, scriptPath));
                }

                JsonObject ui = GsonHelper.getAsJsonObject(root, "ui");
                ResourceLocation icon = JRMResources.parsePath(GsonHelper.getAsString(ui, "icon"));
                ResourceLocation details = JRMResources.parsePath(GsonHelper.getAsString(ui, "details"));
                ResourceLocation descriptionText = JRMResources.parsePath(GsonHelper.getAsString(ui, "descriptionText"));
                models.computeIfAbsent(blockId, key -> new LinkedHashMap<>()).put(modelId, new TracksideModel(model, anchorPartPrefix, script));
                options.computeIfAbsent(blockId, key -> new LinkedHashMap<>()).put(modelId, new TracksideModelOption(modelId, icon, details, descriptionText));
            } catch (Exception exception) {
                Constants.LOGGER.warn("Failed to load trackside model from {}", resourceLocation, exception);
            }
        }
    }

    public record TracksideModel(ObjModel model, String anchorPartPrefix, TrainScript script) {}
    public record TracksideModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
