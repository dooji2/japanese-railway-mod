package com.dooji.jrm.client.render;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.ObjBlockModelRegistry;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.client.script.TrainScriptRegistry;
import com.dooji.jrm.client.script.TrainScriptRuntime;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.door.TrainDoorAxis;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.dooji.jrm.util.JRMMath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class TrainEntityRenderer extends EntityRenderer<TrainEntity> {
    private static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

    public TrainEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(TrainEntity entity, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
        if (isHidden(entity)) {
            return false;
        }

        int renderDistanceChunks = JRMClientConfig.trainRenderDistanceChunks();
        if (renderDistanceChunks == 0) {
            return super.shouldRender(entity, frustum, cameraX, cameraY, cameraZ);
        }

        int renderDistance = renderDistanceChunks * 16;
        return entity.distanceToSqr(cameraX, cameraY, cameraZ) <= renderDistance * renderDistance && (entity.noCulling || frustum.isVisible(entity.getBoundingBoxForCulling().inflate(0.5)));
    }

    static boolean isHidden(TrainEntity train) {
        Minecraft client = Minecraft.getInstance();
        if (!JRMClientConfig.hideCurrentConsist() || train == null || !(client.player.getVehicle() instanceof TrainSeatEntity seat) || !seat.getSeatType().isDriver()) {
            return false;
        }

        TrainEntity currentTrain = seat.getTrain();
        if (currentTrain == null) {
            return false;
        }

        UUID consistId = currentTrain.getConsistId();
        return train == currentTrain || consistId != null && consistId.equals(train.getConsistId());
    }

    @Override
    public void render(TrainEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Vec3 bodyPos = null;
        float bodyYaw = entityYaw;
        float bodyPitch = entity.getXRot();
        float railRoll = 0.0f;

        TrainBogieEntity front = findBogieById(entity, entity.getFrontBogieEntityId());
        TrainBogieEntity rear = findBogieById(entity, entity.getRearBogieEntityId());

        if (front != null && rear != null) {
            Vec3 frontPos = front.getPosition(partialTicks);
            Vec3 rearPos = rear.getPosition(partialTicks);

            Vec3 center = TrainBodyPose.centerPosition(frontPos, rearPos, entity.getBodyCenterProgress());
            Vec3 direction = frontPos.subtract(rearPos);

            if (direction.lengthSqr() < 1e-9) {
                direction = new Vec3(Mth.sin(-entityYaw * Mth.DEG_TO_RAD), 0, Mth.cos(-entityYaw * Mth.DEG_TO_RAD));
            }

            direction = direction.normalize();
            bodyYaw = JRMMath.getYawFromVector(direction);
            bodyPitch = JRMMath.getPitchFromVector(direction);
            railRoll = (front.getRailRoll(partialTicks) + rear.getRailRoll(partialTicks)) * 0.5f;

            Vec3 entityInterpolatedPos = entity.getPosition(partialTicks);
            bodyPos = center.subtract(entityInterpolatedPos);
        }

        poseStack.pushPose();

        if (bodyPos != null) {
            poseStack.translate(bodyPos.x, bodyPos.y, bodyPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(bodyPitch));
            poseStack.mulPose(Axis.ZP.rotationDegrees(railRoll * Mth.RAD_TO_DEG));
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entityYaw));
            float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        }

        TrainDefinition def = entity.getDefinition();
        double railHeight = 0.0;
        RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();
        if (railModel != null) {
            railHeight = railModel.railHeight();
        }

        poseStack.translate(0.0, railHeight + def.trackHeightOffset(), 0.0);

        float heave = entity.getBodyHeave(partialTicks);
        float roll = entity.getBodyRoll(partialTicks);
        float extraPitch = entity.getBodyPitch(partialTicks);
        float sway = entity.getBodySway(partialTicks);
        float huntYaw = entity.getBodyHuntYaw(partialTicks);

        double pivotY = def.suspensionPivotY();
        double pivotZ = def.suspensionPivotZ();

        poseStack.translate(sway, heave, pivotZ);
        poseStack.translate(0.0, pivotY, 0.0);

        poseStack.mulPose(Axis.ZP.rotationDegrees(roll * Mth.RAD_TO_DEG));
        poseStack.mulPose(Axis.XP.rotationDegrees(extraPitch * Mth.RAD_TO_DEG));
        poseStack.mulPose(Axis.YP.rotationDegrees(huntYaw * Mth.RAD_TO_DEG));
        
        poseStack.translate(0.0, -pivotY, -pivotZ);

        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(entity.getTrainType());
        if (model != null && model.body() != null) {
            Map<String, Vec3> doorOffsets = buildDoorOffsets(entity, def, partialTicks);
            TrainScriptRuntime.ScriptResult scriptResult = TrainScriptRuntime.evaluate(entity, model.body(), TrainScriptRegistry.getScripts(entity.getTrainType(), TrainScriptTarget.BODY), partialTicks);
            renderModel(model.body(), model.bodyTransform(), poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY,
                    model.backfaceCulling(), doorOffsets, null,
                    null, model.additiveMaterials(), model.translucentMaterials(), scriptResult.hiddenParts(), scriptResult.transforms(), scriptResult.emissive(), scriptResult.emissiveColors(), scriptResult.materialTextures(), scriptResult.screenBrightness(), scriptResult.screenMaterials(), scriptResult.fullBrightParts(), scriptResult.fullBrightMaterials());
            renderObjects(scriptResult, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, model.backfaceCulling(), 1.0f);

            renderInteriorLights(entity, def, model.body(), model.bodyTransform(), poseStack, buffer, model.backfaceCulling(), doorOffsets, scriptResult, model.translucentMaterials());
        }

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(TrainEntity entity) {
        return texture;
    }

    public static void renderObjects(TrainScriptRuntime.ScriptResult scripts, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, boolean backfaceCulling, float opacity) {
        for (TrainScriptRuntime.ScriptObj object : scripts.objects()) {
            ObjModel model = ObjBlockModelRegistry.get(object.modelId());
            if (model == null || scripts.hiddenParts().contains(object.name())) {
                continue;
            }

            poseStack.pushPose();
            Vec3 pos = object.pos();
            Vec3 rot = object.rot();
            float scale = (float) object.scale();
            ObjTransform transform = scripts.transforms().get(object.name());
            poseStack.translate(pos.x, pos.y, pos.z);
            poseStack.mulPose(Axis.XP.rotationDegrees((float) rot.x));
            poseStack.mulPose(Axis.YP.rotationDegrees((float) rot.y));
            poseStack.mulPose(Axis.ZP.rotationDegrees((float) rot.z));
            poseStack.scale(scale, scale, scale);
            if (transform != null) {
                Vec3 pivot = transform.pivot();
                if (transform.hasRotation()) {
                    poseStack.translate(pivot.x, pivot.y, pivot.z);
                    Vec3 objectRot = transform.rotationDeg();
                    poseStack.mulPose(Axis.XP.rotationDegrees((float) objectRot.x));
                    poseStack.mulPose(Axis.YP.rotationDegrees((float) objectRot.y));
                    poseStack.mulPose(Axis.ZP.rotationDegrees((float) objectRot.z));
                    poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
                }

                Vec3 objectOffset = transform.offset();
                poseStack.translate(objectOffset.x, objectOffset.y, objectOffset.z);
            }

            ObjRenderer.ObjRenderOptions options = ObjRenderer.ObjRenderOptions.builder()
                    .backfaceCulling(backfaceCulling)
                    .emissive(scripts.emissive().containsKey(object.name()) ? Map.of(object.name(), scripts.emissive().get(object.name())) : Map.of())
                    .tints(scripts.emissiveColors().containsKey(object.name()) ? Map.of(object.name(), scripts.emissiveColors().get(object.name())) : Map.of())
                    .fullBrightParts(scripts.fullBrightParts().contains(object.name()) ? Set.of(object.name()) : Set.of())
                    .build();
            if (opacity < 1.0f) {
                ObjRenderer.render(model, poseStack, buffer, packedLight, packedOverlay, options, opacity);
            } else {
                ObjRenderer.renderOptimized(model, poseStack, buffer, packedLight, packedOverlay, options);
            }
            poseStack.popPose();
        }
    }

    private TrainBogieEntity findBogieById(TrainEntity train, int bogieEntityId) {
        if (bogieEntityId == -1 || train.level() == null) {
            return null;
        }

        Entity bogieEntity = train.level().getEntity(bogieEntityId);
        if (bogieEntity instanceof TrainBogieEntity trainBogieEntity) {
            return trainBogieEntity;
        }

        return null;
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets, Set<String> includeParts, Set<String> includeMaterials,
            Set<String> additiveMaterials, Set<String> translucentMaterials, Set<String> hiddenParts,
            Map<String, ObjTransform> transforms, Map<String, Float> emissive, Map<String, Integer> tints,
            Map<String, ResourceLocation> materialTextures, Map<String, Float> screenBrightness, Set<String> screenMaterials, Set<String> fullBrightParts, Set<String> fullBrightMaterials) {
        renderModel(model, transform, poseStack, buffer, packedLight, packedOverlay,
                backfaceCulling, offsets, includeParts, includeMaterials, additiveMaterials, translucentMaterials, hiddenParts, transforms, emissive, tints, materialTextures, screenBrightness, screenMaterials, fullBrightParts, fullBrightMaterials, null);
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets, Set<String> includeParts, Set<String> includeMaterials,
            Set<String> additiveMaterials, Set<String> translucentMaterials, Set<String> hiddenParts,
            Map<String, ObjTransform> transforms, Map<String, Float> emissive, Map<String, Integer> tints,
            Map<String, ResourceLocation> materialTextures, Map<String, Float> screenBrightness, Set<String> screenMaterials, Set<String> fullBrightParts, Set<String> fullBrightMaterials, ObjModel.Bounds referenceBounds) {
        poseStack.pushPose();

        ObjModel.Bounds bounds = model.bounds();
        ObjModel.Bounds alignmentBounds = referenceBounds != null ? referenceBounds : bounds;

        Vec3 scale = transform.scale();
        float scaleX = (float) scale.x;
        float scaleY = (float) scale.y;
        float scaleZ = (float) scale.z;

        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();

        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.translate(0.0, -alignmentBounds.minY(), 0.0);
        poseStack.scale(scaleX, scaleY, scaleZ);

        Map<String, Vec3> adjustedOffsets = offsets;
        if (offsets != null && !offsets.isEmpty()) {
            adjustedOffsets = new HashMap<>();
            double invX = scaleX == 0.0 ? 0.0 : 1.0 / scaleX;
            double invY = scaleY == 0.0 ? 0.0 : 1.0 / scaleY;
            double invZ = scaleZ == 0.0 ? 0.0 : 1.0 / scaleZ;
            for (Map.Entry<String, Vec3> entry : offsets.entrySet()) {
                Vec3 materialOffset = entry.getValue();
                adjustedOffsets.put(entry.getKey(), new Vec3(materialOffset.x * invX, materialOffset.y * invY, materialOffset.z * invZ));
            }
        }

        ObjRenderer.renderOptimized(model, poseStack, buffer, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(backfaceCulling)
                .offsets(adjustedOffsets)
                .tints(tints)
                .includeParts(includeParts)
                .includeMaterials(includeMaterials)
                .additiveMaterials(additiveMaterials)
                .translucentMaterials(translucentMaterials)
                .hiddenParts(hiddenParts)
                .transforms(transforms)
                .emissive(emissive)
                .materialTextures(materialTextures)
                .screenBrightness(screenBrightness)
                .screenMaterials(screenMaterials)
                .fullBrightParts(fullBrightParts)
                .fullBrightMaterials(fullBrightMaterials)
                .build());
        poseStack.popPose();
    }

    private static Map<String, Vec3> buildDoorOffsets(TrainEntity entity, TrainDefinition def, float partialTicks) {
        TrainDoorConfig doors = def.doors();
        if (doors == null || doors.isEmpty()) {
            return Map.of();
        }

        Map<String, Vec3> offsets = new HashMap<>();
        for (TrainDoorPart door : doors.parts()) {
            if (door.isEmpty()) {
                continue;
            }

            float progress = Mth.lerp(partialTicks, entity.control().getDoorProgressO(door.id()), entity.control().getDoorProgress(door.id()));
            progress = smoothstep(progress);
            double distance = door.slideDistance();
            if (progress <= 0.0f || distance == 0.0) {
                continue;
            }

            for (int i = 0; i < door.parts().size(); i++) {
                String part = door.parts().get(i);
                double signed = progress * distance;
                double dir = door.side() == TrainDoorSide.LEFT ? -1.0 : 1.0;
                if (i % 2 == 1) {
                    dir = -dir;
                }

                dir *= door.direction();
                double dx = 0.0;
                double dy = 0.0;
                double dz = 0.0;
                if (door.axis() == TrainDoorAxis.X) {
                    dx = signed * dir;
                } else if (door.axis() == TrainDoorAxis.Y) {
                    dy = signed * dir;
                } else if (door.axis() == TrainDoorAxis.Z) {
                    dz = signed * dir;
                }

                offsets.put(part, new Vec3(dx, dy, dz));
            }
        }

        return offsets.isEmpty() ? Map.of() : offsets;
    }

    private static void renderInteriorLights(TrainEntity entity, TrainDefinition def, ObjModel model,
            ModelTransform transform, PoseStack poseStack, MultiBufferSource buffer, boolean backfaceCulling,
            Map<String, Vec3> offsets, TrainScriptRuntime.ScriptResult scripts, Set<String> translucentMaterials) {
        if (!entity.control().areInteriorLightsOn()) {
            return;
        }

        Set<String> interior = resolveInteriorMaterials(model, def);
        if (!interior.isEmpty() && scripts != null && !scripts.screenMaterials().isEmpty()) {
            Set<String> filteredInterior = new LinkedHashSet<>(interior);
            filteredInterior.removeAll(scripts.screenMaterials());
            interior = filteredInterior.isEmpty() ? Set.of() : Set.copyOf(filteredInterior);
        }
        if (interior.isEmpty()) {
            return;
        }

        renderModel(model, transform, poseStack, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                backfaceCulling, offsets, null, interior,
                Set.of(), translucentMaterials, Set.of(), scripts.transforms(), scripts.emissive(), scripts.emissiveColors(), scripts.materialTextures(), scripts.screenBrightness(), scripts.screenMaterials(), scripts.fullBrightParts(), scripts.fullBrightMaterials());
    }

    private static Set<String> resolveInteriorMaterials(ObjModel model, TrainDefinition def) {
        if (model == null || def == null || def.interiorLights().isEmpty()) {
            return Set.of();
        }

        Map<String, List<String>> materialMeshes = model.materialMeshes();
        Set<String> resolved = new LinkedHashSet<>();
        for (String name : def.interiorLights()) {
            String prefix = interiorPrefix(name);
            if (materialMeshes.containsKey(prefix)) {
                resolved.add(prefix);
                continue;
            }

            for (Map.Entry<String, List<String>> entry : materialMeshes.entrySet()) {
                if (entry.getKey().startsWith(prefix)) {
                    resolved.add(entry.getKey());
                }
            }
        }

        return resolved.isEmpty() ? Set.of() : Set.copyOf(resolved);
    }

    private static String interiorPrefix(String value) {
        if (value.endsWith("*")) {
            return value.substring(0, value.length() - 1);
        }
        
        return value;
    }

    private static float smoothstep(float value) {
        float clamped = Mth.clamp(value, 0.0f, 1.0f);
        return clamped * clamped * (3.0f - 2.0f * clamped);
    }
}
