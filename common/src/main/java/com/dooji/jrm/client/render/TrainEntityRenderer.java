package com.dooji.jrm.client.render;

import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.client.script.TrainScriptRegistry;
import com.dooji.jrm.client.script.TrainScriptRuntime;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.door.TrainDoorAxis;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.dooji.jrm.util.JRMMathUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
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

public class TrainEntityRenderer extends EntityRenderer<TrainEntity> {
    private static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

    public TrainEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(TrainEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Vec3 bodyPos = null;
        float bodyYaw = entityYaw;
        float bodyPitch = entity.getXRot();

        TrainBogieEntity front = findBogieById(entity, entity.getFrontBogieEntityId());
        TrainBogieEntity rear = findBogieById(entity, entity.getRearBogieEntityId());

        if (front != null && rear != null) {
            Vec3 frontPos = front.getPosition(partialTicks);
            Vec3 rearPos = rear.getPosition(partialTicks);

            Vec3 center = frontPos.add(rearPos).scale(0.5);
            Vec3 direction = frontPos.subtract(rearPos);

            if (direction.lengthSqr() < 1e-9) {
                direction = new Vec3(Mth.sin(-entityYaw * Mth.DEG_TO_RAD), 0, Mth.cos(-entityYaw * Mth.DEG_TO_RAD));
            }

            direction = direction.normalize();
            bodyYaw = JRMMathUtil.getYawFromVector(direction);
            bodyPitch = JRMMathUtil.getPitchFromVector(direction);

            Vec3 entityInterpolatedPos = entity.getPosition(partialTicks);
            bodyPos = center.subtract(entityInterpolatedPos);
        }

        poseStack.pushPose();

        if (bodyPos != null) {
            poseStack.translate(bodyPos.x, bodyPos.y, bodyPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(bodyPitch));
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entityYaw));
            float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        }

        TrainDefinition trainDefinition = entity.getDefinition();
        double railHeight = 0.0;
        RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();
        if (railModel != null) {
            railHeight = railModel.railHeight();
        }

        poseStack.translate(0.0, railHeight + trainDefinition.bogieOffsetY(), 0.0);

        float heave = entity.getBodyHeave(partialTicks);
        float roll = entity.getBodyRoll(partialTicks);
        float extraPitch = entity.getBodyPitch(partialTicks);
        float sway = entity.getBodySway(partialTicks);
        float huntYaw = entity.getBodyHuntYaw(partialTicks);

        double pivotY = trainDefinition.suspensionPivotY();
        double pivotZ = trainDefinition.suspensionPivotZ();

        poseStack.translate(sway, heave, pivotZ);
        poseStack.translate(0.0, pivotY, 0.0);

        poseStack.mulPose(Axis.ZP.rotationDegrees(roll * Mth.RAD_TO_DEG));
        poseStack.mulPose(Axis.XP.rotationDegrees(extraPitch * Mth.RAD_TO_DEG));
        poseStack.mulPose(Axis.YP.rotationDegrees(huntYaw * Mth.RAD_TO_DEG));
        
        poseStack.translate(0.0, -pivotY, -pivotZ);

        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(entity.getTrainType());
        if (model != null && model.body() != null) {
            Map<String, Vec3> doorOffsets = buildDoorOffsets(entity, trainDefinition, model.body(), partialTicks);
            TrainScriptRuntime.ScriptResult scriptResult = TrainScriptRuntime.evaluate(entity, model.body(), TrainScriptRegistry.getScripts(entity.getTrainType(), TrainScriptTarget.BODY), partialTicks);
            renderModel(model.body(), model.bodyTransform(), poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY,
                    trainDefinition.bodyWidth(), trainDefinition.bodyHeight(), trainDefinition.bodyLength(), model.backfaceCulling(), doorOffsets, null,
                    null, model.additiveMaterials(), scriptResult.hiddenParts(), scriptResult.transforms(), scriptResult.emissive(), scriptResult.emissiveColors(), scriptResult.materialTextures(), scriptResult.screenMaterials());
            if (model.underTrain() != null) {
                renderModel(model.underTrain(), model.underTrainTransform(), poseStack, buffer, packedLight,
                        OverlayTexture.NO_OVERLAY, trainDefinition.bodyWidth(), trainDefinition.bodyHeight(), trainDefinition.bodyLength(),
                        model.backfaceCulling(), null, null, null, model.additiveMaterials(), scriptResult.hiddenParts(), null, null, null, scriptResult.materialTextures(), scriptResult.screenMaterials(), model.body().bounds());
            }

            renderInteriorLights(entity, trainDefinition, model.body(), model.bodyTransform(), poseStack, buffer, model.backfaceCulling(), doorOffsets, scriptResult);
        }

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(TrainEntity entity) {
        return texture;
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
            MultiBufferSource buffer, int packedLight, int packedOverlay, double width, double height, double length,
            boolean backfaceCulling, Map<String, Vec3> offsets, Set<String> includeParts, Set<String> includeMaterials,
            Set<String> additiveMaterials, Set<String> hiddenParts,
            Map<String, ObjTransform> transforms, Map<String, Float> emissive, Map<String, Integer> tints,
            Map<String, ResourceLocation> materialTextures, Set<String> screenMaterials) {
        renderModel(model, transform, poseStack, buffer, packedLight, packedOverlay, width, height, length,
                backfaceCulling, offsets, includeParts, includeMaterials, additiveMaterials, hiddenParts, transforms, emissive, tints, materialTextures, screenMaterials, null);
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, int packedOverlay, double width, double height, double length,
            boolean backfaceCulling, Map<String, Vec3> offsets, Set<String> includeParts, Set<String> includeMaterials,
            Set<String> additiveMaterials, Set<String> hiddenParts,
            Map<String, ObjTransform> transforms, Map<String, Float> emissive, Map<String, Integer> tints,
            Map<String, ResourceLocation> materialTextures, Set<String> screenMaterials, ObjModel.Bounds referenceBounds) {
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

        model.render(poseStack, buffer, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(backfaceCulling)
                .offsets(adjustedOffsets)
                .tints(tints)
                .includeParts(includeParts)
                .includeMaterials(includeMaterials)
                .additiveMaterials(additiveMaterials)
                .hiddenParts(hiddenParts)
                .transforms(transforms)
                .emissive(emissive)
                .materialTextures(materialTextures)
                .screenMaterials(screenMaterials)
                .build());
        poseStack.popPose();
    }

    private static Map<String, Vec3> buildDoorOffsets(TrainEntity entity, TrainDefinition trainDefinition, ObjModel model, float partialTicks) {
        TrainDoorConfig doors = trainDefinition.doors();
        if (doors == null || doors.isEmpty()) {
            return Map.of();
        }

        float left = Mth.lerp(partialTicks, entity.getDoorLeftProgressO(), entity.getDoorLeftProgress());
        float right = Mth.lerp(partialTicks, entity.getDoorRightProgressO(), entity.getDoorRightProgress());
        left = smoothstep(left);
        right = smoothstep(right);
        if (left <= 0.0f && right <= 0.0f) {
            return Map.of();
        }

        Map<String, Vec3> offsets = new HashMap<>();
        Map<String, ObjModel.Bounds> bounds = model.partBounds();
        for (TrainDoorPart part : doors.parts()) {
            if (part.isEmpty()) {
                continue;
            }

            double distance = part.slideDistance();
            if (distance == 0.0) {
                continue;
            }

            int pairSize = part.pairSize();
            int materialCount = part.materials().size();
            for (int i = 0; i < materialCount; i++) {
                String material = part.materials().get(i);
                ObjModel.Bounds meshBounds = bounds.get(material);
                double center = meshBounds != null ? (meshBounds.minX() + meshBounds.maxX()) * 0.5 : 0.0;
                float progress = switch (part.side()) {
                    case LEFT -> left;
                    case RIGHT -> right;
                    case BOTH -> Math.max(left, right);
                    case NONE -> 0.0f;
                };

                if (progress <= 0.0f) {
                    continue;
                }

                double signed = progress * distance;
                double dir = 1.0;
                if (part.side() == TrainDoorSide.LEFT) {
                    dir = -1.0;
                } else if (part.side() == TrainDoorSide.BOTH) {
                    dir = center < 0.0 ? -1.0 : 1.0;
                }

                if (pairSize > 1) {
                    int indexInPair = i % pairSize;
                    if (indexInPair % 2 == 1) {
                        dir = -dir;
                    }
                }

                dir *= part.direction();
                double dx = 0.0;
                double dy = 0.0;
                double dz = 0.0;
                if (part.axis() == TrainDoorAxis.X) {
                    dx = signed * dir;
                } else if (part.axis() == TrainDoorAxis.Y) {
                    dy = signed * dir;
                } else if (part.axis() == TrainDoorAxis.Z) {
                    dz = signed * dir;
                }

                offsets.put(material, new Vec3(dx, dy, dz));
            }
        }

        return offsets.isEmpty() ? Map.of() : offsets;
    }

    private static void renderInteriorLights(TrainEntity entity, TrainDefinition trainDefinition, ObjModel model,
            ModelTransform transform, PoseStack poseStack, MultiBufferSource buffer, boolean backfaceCulling,
            Map<String, Vec3> offsets, TrainScriptRuntime.ScriptResult scripts) {
        if (!entity.areInteriorLightsOn()) {
            return;
        }

        Set<String> interior = resolveInteriorMaterials(model, trainDefinition);
        if (!interior.isEmpty() && scripts != null && !scripts.screenMaterials().isEmpty()) {
            Set<String> filteredInterior = new LinkedHashSet<>(interior);
            filteredInterior.removeAll(scripts.screenMaterials());
            interior = filteredInterior.isEmpty() ? Set.of() : Set.copyOf(filteredInterior);
        }
        if (interior.isEmpty()) {
            return;
        }

        renderModel(model, transform, poseStack, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                trainDefinition.bodyWidth(), trainDefinition.bodyHeight(), trainDefinition.bodyLength(), backfaceCulling, offsets, null, interior,
                Set.of(), Set.of(), scripts.transforms(), scripts.emissive(), scripts.emissiveColors(), scripts.materialTextures(), scripts.screenMaterials());
    }

    private static Set<String> resolveInteriorMaterials(ObjModel model, TrainDefinition trainDefinition) {
        if (model == null || trainDefinition == null || trainDefinition.interiorLights().isEmpty()) {
            return Set.of();
        }

        Map<String, List<String>> materialMeshes = model.materialMeshes();
        Set<String> resolved = new LinkedHashSet<>();
        for (String name : trainDefinition.interiorLights()) {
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
