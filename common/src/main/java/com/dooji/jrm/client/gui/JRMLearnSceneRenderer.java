package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.render.ObjModelBlockEntityRenderer;
import com.dooji.jrm.client.script.TrainScriptRegistry;
import com.dooji.jrm.client.script.TrainScriptRuntime;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNodeBlock;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMBlocks;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class JRMLearnSceneRenderer {
    private JRMLearnSceneRenderer() {
    }

    public static void render(GuiGraphics guiGraphics, JRMLearnRailScene learnScene) {
        RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();

        renderGround(guiGraphics, learnScene);
        for (JRMLearnRailScene.RailNode railNode : learnScene.railNodes()) {
            if (learnScene.isRailNodeVisible(railNode)) {
                renderNode(guiGraphics, railNode);
            }
        }

        for (JRMLearnRailScene.RailLink railLink : learnScene.railLinks()) {
            if (railModel != null && railLink.time() <= learnScene.time()) {
                renderRail(guiGraphics, railModel, railLink);
            }
        }

        guiGraphics.bufferSource().endBatch();
        for (JRMLearnRailScene.Train train : learnScene.trains()) {
            if (train.time() <= learnScene.time() && learnScene.trainOpacity(train) >= 1.0f) {
                renderTrain(guiGraphics, railModel, learnScene, train, learnScene.trainBogieHighlight());
            }
        }

        guiGraphics.bufferSource().endBatch();
        for (JRMLearnRailScene.Train train : learnScene.trains()) {
            if (train.time() <= learnScene.time() && learnScene.trainOpacity(train) < 1.0f) {
                renderTrain(guiGraphics, railModel, learnScene, train, learnScene.trainBogieHighlight());
            }
        }

        JRMLearnRailScene.RailClick railClick = learnScene.activeRailClick();
        if (railClick != null) {
            JRMLearnRailScene.RailNode railNode = railClick.railNode();
            BlockState state = JRMBlocks.railNode.defaultBlockState()
                    .setValue(RailNodeBlock.facing, railNode.facing());
            renderBlockHighlight(guiGraphics, railNode.blockPos(), state);
        }
    }

    private static void renderGround(GuiGraphics guiGraphics, JRMLearnRailScene scene) {
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        for (int x = scene.railStartX() - 1; x <= scene.railEndX() + 1; x++) {
            for (int z = scene.railStartZ() - 1; z <= scene.railEndZ() + 1; z++) {
                renderBlock(guiGraphics, new BlockPos(x, 0, z), grass);
            }
        }
    }

    private static void renderNode(GuiGraphics guiGraphics, JRMLearnRailScene.RailNode railNode) {
        BlockState state = JRMBlocks.railNode.defaultBlockState()
                .setValue(RailNodeBlock.facing, railNode.facing());
        renderBlock(guiGraphics, railNode.blockPos(), state);
    }

    private static void renderBlockHighlight(GuiGraphics guiGraphics, BlockPos blockPos, BlockState state) {
        VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, blockPos, CollisionContext.empty());
        for (AABB box : shape.toAabbs()) {
            DebugRenderer.renderFilledBox(guiGraphics.pose(), guiGraphics.bufferSource(), box.move(blockPos), 0.7f, 1.0f, 0.1f, 0.55f);
        }
    }

    static void renderObjBlock(GuiGraphics guiGraphics, BlockPos blockPos, ObjModelBlockEntity blockEntity) {
        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(blockPos.getX(), blockPos.getY(), blockPos.getZ());
        ObjModelBlockEntityRenderer.renderSceneBlock(blockEntity, poseStack, guiGraphics.bufferSource());
        poseStack.popPose();
    }

    private static void renderBlock(GuiGraphics guiGraphics, BlockPos blockPos, BlockState state) {
        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(blockPos.getX(), blockPos.getY(), blockPos.getZ());
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                state,
                poseStack,
                guiGraphics.bufferSource(),
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY
        );
        poseStack.popPose();
    }

    private static void renderTrain(GuiGraphics guiGraphics, RailModelRegistry.RailModel railModel, JRMLearnRailScene scene, JRMLearnRailScene.Train train, JRMLearnRailScene.TrainBogieHighlight highlight) {
        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(scene.trainType(train));
        if (model == null || model.body() == null) {
            return;
        }

        TrainDefinition definition = TrainRegistry.get(scene.trainType(train));
        Direction facing = scene.trainFacing(train);
        Vec3 position = scene.trainPosition(train);
        float opacity = scene.trainOpacity(train);
        float yaw = (float) Math.toDegrees(Math.atan2(facing.getStepX(), facing.getStepZ()));
        double railHeight = railModel != null ? railModel.railHeight() : 0.0;
        TrainScriptRuntime.ScriptResult bodyScripts = TrainScriptRuntime.evaluate(
                model.body(),
                TrainScriptRegistry.getScripts(scene.trainType(train), TrainScriptTarget.BODY),
                scene.trainScriptVars(train)
        );

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));

        poseStack.pushPose();
        poseStack.translate(0.0, railHeight + definition.trackHeightOffset(), 0.0);
        renderTrainModel(guiGraphics, model, model.body(), model.bodyTransform(), opacity, false, bodyScripts);
        poseStack.popPose();
        poseStack.popPose();

        if (model.bogie() != null) {
            TrainScriptRuntime.ScriptResult bogieScripts = TrainScriptRuntime.evaluate(
                    model.bogie(),
                    TrainScriptRegistry.getScripts(scene.trainType(train), TrainScriptTarget.BOGIE),
                    scene.trainScriptVars(train)
            );
            renderBogie(guiGraphics, railModel, model, position, facing, definition.resolvedFrontOffset(), opacity, highlight != null && highlight.train() == train && highlight.front(), bogieScripts);
            renderBogie(guiGraphics, railModel, model, position, facing, definition.resolvedRearOffset(), opacity, highlight != null && highlight.train() == train && !highlight.front(), bogieScripts);
        }
    }

    private static void renderBogie(GuiGraphics guiGraphics, RailModelRegistry.RailModel railModel, TrainModelRegistry.TrainModel model, Vec3 trainPosition, Direction facing, double offset, float opacity, boolean highlight, TrainScriptRuntime.ScriptResult scripts) {
        double railHeight = railModel != null ? railModel.railHeight() : 0.0;
        float yaw = (float) Math.toDegrees(Math.atan2(facing.getStepX(), facing.getStepZ()));
        Vec3 position = trainPosition.add(-facing.getStepX() * offset, 0.0, -facing.getStepZ() * offset);

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        poseStack.translate(0.0, railHeight, 0.0);
        renderTrainModel(guiGraphics, model, model.bogie(), model.bogieTransform(), opacity, highlight, scripts);
        poseStack.popPose();
    }

    private static void renderTrainModel(GuiGraphics guiGraphics, TrainModelRegistry.TrainModel trainModel, ObjModel model, ModelTransform transform, float opacity, boolean highlight, TrainScriptRuntime.ScriptResult scripts) {
        ObjModel.Bounds bounds = model.bounds();
        Vec3 scale = transform.scale();
        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.translate(0.0, -bounds.minY(), 0.0);
        poseStack.scale((float) scale.x, (float) scale.y, (float) scale.z);
        ObjRenderer.render(model, poseStack, guiGraphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(trainModel.backfaceCulling())
                .additiveMaterials(trainModel.additiveMaterials())
                .translucentMaterials(trainModel.translucentMaterials())
                .hiddenParts(scripts.hiddenParts())
                .transforms(scripts.transforms())
                .emissive(scripts.emissive())
                .tints(scripts.emissiveColors())
                .materialTextures(scripts.materialTextures())
                .screenBrightness(scripts.screenBrightness())
                .screenMaterials(scripts.screenMaterials())
                .fullBrightParts(scripts.fullBrightParts())
                .fullBrightMaterials(scripts.fullBrightMaterials())
                .ambientLighting(true)
                .build(), opacity);
        if (highlight) {
            ObjRenderer.renderBoundsHighlight(model, poseStack, guiGraphics.bufferSource(), 0.7f, 1.0f, 0.1f, 0.55f);
        }

        poseStack.popPose();
    }

    private static void renderRail(GuiGraphics guiGraphics, RailModelRegistry.RailModel railModel, JRMLearnRailScene.RailLink railLink) {
        RailSegment rail = new RailSegment(
                railLink.firstNode().blockPos(),
                railLink.secondNode().blockPos(),
                railLink.firstNode().facing(),
                railLink.secondNode().facing().getOpposite()
        );

        RailTrace railTrace = RailTrace.build(rail, RailTrace.sampleCount(rail));
        double pieceLength = Math.max(0.05, railModel.pieceLength());
        int pieceCount = Math.max(1, (int) Math.ceil(railTrace.length() / pieceLength));

        for (int pieceIndex = 0; pieceIndex <= pieceCount; pieceIndex++) {
            double distance = pieceIndex * railTrace.length() / pieceCount;
            RailGeometry.RailSample sample = railTrace.sampleAtDistance(distance);
            Vec3 tangent = sample.tangent();
            float yaw = (float) Math.toDegrees(Math.atan2(tangent.x, tangent.z));
            double horizontalLength = Math.sqrt(tangent.x * tangent.x + tangent.z * tangent.z);
            float pitch = horizontalLength > 1.0e-6 ? (float) -Math.toDegrees(Math.atan2(tangent.y, horizontalLength)) : 0;

            PoseStack poseStack = guiGraphics.pose();
            poseStack.pushPose();
            poseStack.translate(sample.position().x, sample.position().y, sample.position().z);
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            renderModel(guiGraphics, railModel.model(), railModel.transform(), pieceLength);
            poseStack.popPose();
        }
    }

    private static void renderModel(GuiGraphics guiGraphics, ObjModel model, ModelTransform transform, double pieceLength) {
        ObjModel.Bounds bounds = model.bounds();
        Vec3 scale = transform.scale();
        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();

        PoseStack poseStack = guiGraphics.pose();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.scale((float) scale.x, (float) scale.y, (float) (pieceLength * scale.z / Math.max(bounds.sizeZ(), 1.0e-6)));
        ObjRenderer.render(model, poseStack, guiGraphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }
}
