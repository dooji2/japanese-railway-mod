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
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Set;

public class TrainBogieEntityRenderer extends EntityRenderer<TrainBogieEntity> {
    private static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/misc/white.png");

    public TrainBogieEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(TrainBogieEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        float yaw = entity.getClientRenderYaw(partialTicks);
        float pitch = entity.getClientRenderPitch(partialTicks);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));

        TrainEntity train = entity.getTrain();
        ResourceLocation trainType = entity.getTrainType();
        TrainDefinition trainDefinition = entity.getDefinition();
        if (train != null) {
            trainType = train.getTrainType();
            trainDefinition = train.getDefinition();
        }

        double railHeight = 0.0;
        RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();
        if (railModel != null) {
            railHeight = railModel.railHeight();
        }

        poseStack.translate(0.0, railHeight, 0.0);
        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(trainType);
        if (model != null && model.bogie() != null) {
            TrainScriptRuntime.ScriptResult scriptResult = TrainScriptRuntime.evaluate(train, entity, model.bogie(), TrainScriptRegistry.getScripts(trainType, TrainScriptTarget.BOGIE), partialTicks);
            renderModel(model.bogie(), model.bogieTransform(), poseStack, buffer, packedLight,
                    OverlayTexture.NO_OVERLAY, trainDefinition.bogieWidth(), trainDefinition.bogieHeight(), trainDefinition.bogieLength(),
                    model.backfaceCulling(), scriptResult.transforms(), scriptResult.emissive(),
                    scriptResult.emissiveColors(), scriptResult.materialTextures(), scriptResult.screenMaterials());
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(TrainBogieEntity entity) {
        return texture;
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, int packedOverlay, double width, double height, double length,
            boolean backfaceCulling, Map<String, ObjTransform> transforms, Map<String, Float> emissive,
            Map<String, Integer> tints, Map<String, ResourceLocation> materialTextures, Set<String> screenMaterials) {
        poseStack.pushPose();
        ObjModel.Bounds bounds = model.bounds();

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
        poseStack.translate(0.0, -bounds.minY(), 0.0);
        poseStack.scale(scaleX, scaleY, scaleZ);
        model.render(poseStack, buffer, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(backfaceCulling)
                .tints(tints)
                .transforms(transforms)
                .emissive(emissive)
                .materialTextures(materialTextures)
                .screenMaterials(screenMaterials)
                .build());
        poseStack.popPose();
    }
}
