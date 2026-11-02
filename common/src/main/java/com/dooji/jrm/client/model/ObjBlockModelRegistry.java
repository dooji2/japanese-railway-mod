package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.BmpTextureLoader;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.render.RailwayPidsRenderHelper;
import com.dooji.jrm.client.render.cache.ObjStaticRenderCache;
import com.dooji.jrm.client.script.ScriptObjects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class ObjBlockModelRegistry implements ResourceManagerReloadListener {
    public static final ObjBlockModelRegistry instance = new ObjBlockModelRegistry();
    private static final Map<ResourceLocation, ObjModel> models = new LinkedHashMap<>();

    public static ObjModel get(ResourceLocation modelId) {
        return models.get(modelId);
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        BmpTextureLoader.reset();
        ObjStaticRenderCache.clear();
        RailwayPidsRenderHelper.onResourcesReloaded();
        ScriptObjects.clearAssetCaches();
        models.clear();
        Map<String, ResourceLocation> objByFolder = new HashMap<>();
        Map<String, ResourceLocation> mtlByFolder = new HashMap<>();
        Map<ResourceLocation, Resource> resources = resourceManager.listResources("models/obj", path -> path.getPath().endsWith(".obj") || path.getPath().endsWith(".mtl"));
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            ResourceLocation resourceLocation = entry.getKey();
            String resourcePath = resourceLocation.getPath();

            int lastSlashIndex = resourcePath.lastIndexOf('/');
            if (lastSlashIndex < 0) {
                continue;
            }

            String folderPath = resourcePath.substring(0, lastSlashIndex);
            if (resourcePath.endsWith(".obj")) {
                ResourceLocation existingObj = objByFolder.put(folderPath, resourceLocation);
                if (existingObj != null && !existingObj.equals(resourceLocation)) {
                    Constants.LOGGER.warn("OBJ model folder {} has multiple OBJ files: {} and {}", folderPath, existingObj, resourceLocation);
                }
            } else if (resourcePath.endsWith(".mtl")) {
                ResourceLocation existingMtl = mtlByFolder.put(folderPath, resourceLocation);
                if (existingMtl != null && !existingMtl.equals(resourceLocation)) {
                    Constants.LOGGER.warn("OBJ model folder {} has multiple MTL files: {} and {}", folderPath, existingMtl, resourceLocation);
                }
            }
        }

        for (Map.Entry<String, ResourceLocation> entry : objByFolder.entrySet()) {
            String folderPath = entry.getKey();
            ResourceLocation objLocation = entry.getValue();
            ResourceLocation mtlLocation = mtlByFolder.get(folderPath);

            if (mtlLocation == null) {
                Constants.LOGGER.warn("OBJ model {} missing MTL", objLocation);
                continue;
            }

            String modelPath = relativeModelPath(folderPath);
            if (modelPath == null) {
                Constants.LOGGER.warn("Skipping OBJ model {} with unexpected folder {}", objLocation, folderPath);
                continue;
            }

            ResourceLocation modelId = ResourceLocation.fromNamespaceAndPath(objLocation.getNamespace(), modelPath);
            ObjModel model = ObjModel.load(resourceManager, objLocation, mtlLocation);
            if (model == null) {
                continue;
            }

            models.put(modelId, model);
        }

        PidsModelRegistry.reload(resourceManager);
        TracksideModelRegistry.reload(resourceManager);
    }

    public String getName() {
        return Constants.MOD_ID + ":obj_block_models";
    }

    private static String relativeModelPath(String folderPath) {
        String prefix = "models/obj/";
        if (!folderPath.startsWith(prefix) || folderPath.length() <= prefix.length()) {
            return null;
        }

        return folderPath.substring(prefix.length());
    }
}
