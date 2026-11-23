package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.render.ProceduralJunctionGeometry;
import com.dooji.jrm.client.render.TrainEntityRenderer;
import com.dooji.jrm.client.render.cache.RailJunctionRenderCache;
import com.dooji.jrm.client.script.TrainScriptRegistry;
import com.dooji.jrm.client.script.TrainScriptRuntime;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

public final class JRMLearnSceneRenderer {
    private JRMLearnSceneRenderer() {
    }

    public static void render(GuiGraphics guiGraphics, JRMLearnScene scene) {
        ProceduralJunctionGeometry.Frame junctionFrame = scene.junctionFrame();
        for (RailSegment railSegment : scene.railLinks()) {
            RailModelRegistry.RailModel model = RailModelRegistry.get(scene.railNetwork.getModelId(railSegment));
            if (model != null) {
                renderRail(guiGraphics, scene, model, railSegment, junctionFrame.trim(railSegment));
            }
        }

        for (ProceduralJunctionGeometry.Layout layout : junctionFrame.layouts()) {
            RailJunctionRenderCache.renderScene(layout, guiGraphics.pose(), guiGraphics.bufferSource(), scene.packedLight(BlockPos.containing(layout.origin())));
        }

        if (!(scene instanceof JRMLearnRailScene learnScene)) {
            return;
        }

        guiGraphics.bufferSource().endBatch();
        RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();
        double railHeight = railModel != null ? railModel.railHeight() : 0.0;
        for (JRMLearnRailScene.Train train : learnScene.trains()) {
            if (train.time() <= learnScene.time() && learnScene.trainOpacity(train) >= 1.0f) {
                renderTrain(guiGraphics, railHeight, learnScene, train, learnScene.trainBogieHighlight());
            }
        }

        guiGraphics.bufferSource().endBatch();
        for (JRMLearnRailScene.Train train : learnScene.trains()) {
            if (train.time() <= learnScene.time() && learnScene.trainOpacity(train) < 1.0f) {
                renderTrain(guiGraphics, railHeight, learnScene, train, learnScene.trainBogieHighlight());
            }
        }

        JRMLearnRailScene.RailClick railClick = learnScene.activeRailClick();
        if (railClick != null) {
            BlockPos blockPos = railClick.railNode().blockPos();
            renderBlockHighlight(guiGraphics, blockPos, learnScene.getBlockState(blockPos));
        }
    }

    private static void renderBlockHighlight(GuiGraphics guiGraphics, BlockPos blockPos, BlockState state) {
        VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, blockPos, CollisionContext.empty());
        for (AABB box : shape.toAabbs()) {
            DebugRenderer.renderFilledBox(guiGraphics.pose(), guiGraphics.bufferSource(), box.move(blockPos), 0.7f, 1.0f, 0.1f, 0.55f);
        }
    }

    private static void renderTrain(GuiGraphics guiGraphics, double railHeight, JRMLearnRailScene scene, JRMLearnRailScene.Train train, JRMLearnRailScene.TrainBogieHighlight highlight) {
        ResourceLocation trainType = scene.trainType(train);
        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(trainType);
        if (model == null || model.body() == null) {
            return;
        }

        Map<String, Double> scriptVars = new HashMap<>(scene.trainScriptVars(train));
        scriptVars.putIfAbsent("time_sec", scene.time() / 20.0);
        Vec3 position = scene.trainPosition(train);
        renderTrain(guiGraphics, railHeight, model, TrainRegistry.get(trainType), trainType, scene.trainFacing(train), position,
                scene.trainOpacity(train), scriptVars, highlight != null && highlight.train() == train ? highlight : null, true, scene.packedLight(BlockPos.containing(position)));
    }

    public static void renderTrainPreview(GuiGraphics guiGraphics, TrainDefinition definition, boolean inverted, int x, int y, int width, int height) {
        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(definition.id());
        if (model == null || model.body() == null) {
            return;
        }

        ObjModel.Bounds bounds = trainModelBounds(model.body(), model.bodyTransform());
        double minY = bounds.minY() + definition.trackHeightOffset();
        double maxY = bounds.maxY() + definition.trackHeightOffset();
        double minZ = bounds.minZ();
        double maxZ = bounds.maxZ();
        if (model.bogie() != null) {
            ObjModel.Bounds bogieBounds = trainModelBounds(model.bogie(), model.bogieTransform());
            minY = Math.min(minY, bogieBounds.minY());
            maxY = Math.max(maxY, bogieBounds.maxY());
            double frontOffset = definition.resolvedFrontOffset();
            double rearOffset = definition.resolvedRearOffset();
            minZ = Math.min(minZ, bogieBounds.minZ() - Math.max(frontOffset, rearOffset));
            maxZ = Math.max(maxZ, bogieBounds.maxZ() - Math.min(frontOffset, rearOffset));
        }

        double trainLength = Math.max(definition.bodyLength(), maxZ - minZ);
        float scale = (float) Math.min(width / trainLength, height / (maxY - minY));
        double centerY = (minY + maxY) * 0.5;
        double centerZ = (minZ + maxZ) * 0.5;
        Direction facing = inverted ? Direction.WEST : Direction.EAST;

        PoseStack poseStack = guiGraphics.pose();
        guiGraphics.flush();
        poseStack.pushPose();
        poseStack.translate(x + width * 0.5, y + height * 0.5, 200.0);
        poseStack.scale(scale, -scale, scale);
        poseStack.translate(-facing.getStepX() * centerZ, -centerY, 0.0);
        renderTrain(guiGraphics, 0.0, model, definition, definition.id(), facing, Vec3.ZERO, 1.0f, Map.of(), null, false, LightTexture.FULL_BRIGHT);
        guiGraphics.flush();
        poseStack.popPose();
    }

    private static void renderTrain(GuiGraphics guiGraphics, double railHeight, TrainModelRegistry.TrainModel model, TrainDefinition definition,
                                    ResourceLocation trainType, Direction facing, Vec3 position, float opacity, Map<String, Double> scriptVars, JRMLearnRailScene.TrainBogieHighlight highlight, boolean showScriptObjects, int packedLight) {
        float yaw = (float) Math.toDegrees(Math.atan2(facing.getStepX(), facing.getStepZ()));
        TrainScriptRuntime.ScriptResult bodyScripts = TrainScriptRuntime.evaluate(
                model.body(),
                TrainScriptRegistry.getScripts(trainType, TrainScriptTarget.BODY),
                scriptVars
        );

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));

        poseStack.pushPose();
        poseStack.translate(0.0, railHeight + definition.trackHeightOffset(), 0.0);
        renderTrainModel(guiGraphics, model, model.body(), model.bodyTransform(), opacity, false, bodyScripts, showScriptObjects, packedLight);
        poseStack.popPose();
        poseStack.popPose();

        if (model.bogie() != null) {
            TrainScriptRuntime.ScriptResult bogieScripts = TrainScriptRuntime.evaluate(
                    model.bogie(),
                    TrainScriptRegistry.getScripts(trainType, TrainScriptTarget.BOGIE),
                    scriptVars
            );
            renderBogie(guiGraphics, railHeight, model, position, facing, definition.resolvedFrontOffset(), opacity, highlight != null && highlight.front(), bogieScripts, showScriptObjects, packedLight);
            renderBogie(guiGraphics, railHeight, model, position, facing, definition.resolvedRearOffset(), opacity, highlight != null && !highlight.front(), bogieScripts, showScriptObjects, packedLight);
        }
    }

    private static void renderBogie(GuiGraphics guiGraphics, double railHeight, TrainModelRegistry.TrainModel model, Vec3 trainPosition, Direction facing, double offset, float opacity, boolean highlight, TrainScriptRuntime.ScriptResult scripts, boolean showScriptObjects, int packedLight) {
        float yaw = (float) Math.toDegrees(Math.atan2(facing.getStepX(), facing.getStepZ()));
        Vec3 position = trainPosition.add(-facing.getStepX() * offset, 0.0, -facing.getStepZ() * offset);

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        poseStack.translate(0.0, railHeight, 0.0);
        renderTrainModel(guiGraphics, model, model.bogie(), model.bogieTransform(), opacity, highlight, scripts, showScriptObjects, packedLight);
        poseStack.popPose();
    }

    private static ObjModel.Bounds trainModelBounds(ObjModel model, ModelTransform transform) {
        ObjModel.Bounds bounds = model.bounds();
        PoseStack poseStack = new PoseStack();
        applyTransform(poseStack, transform, bounds.minY());
        Matrix4f pose = poseStack.last().pose();

        double halfX = bounds.sizeX() * 0.5;
        double halfY = bounds.sizeY() * 0.5;
        double halfZ = bounds.sizeZ() * 0.5;
        double x = bounds.minX() + halfX;
        double y = bounds.minY() + halfY;
        double z = bounds.minZ() + halfZ;
        double centerX = pose.m00() * x + pose.m10() * y + pose.m20() * z + pose.m30();
        double centerY = pose.m01() * x + pose.m11() * y + pose.m21() * z + pose.m31();
        double centerZ = pose.m02() * x + pose.m12() * y + pose.m22() * z + pose.m32();
        double extentX = Math.abs(pose.m00()) * halfX + Math.abs(pose.m10()) * halfY + Math.abs(pose.m20()) * halfZ;
        double extentY = Math.abs(pose.m01()) * halfX + Math.abs(pose.m11()) * halfY + Math.abs(pose.m21()) * halfZ;
        double extentZ = Math.abs(pose.m02()) * halfX + Math.abs(pose.m12()) * halfY + Math.abs(pose.m22()) * halfZ;
        return new ObjModel.Bounds(centerX - extentX, centerY - extentY, centerZ - extentZ, centerX + extentX, centerY + extentY, centerZ + extentZ);
    }

    private static void applyTransform(PoseStack poseStack, ModelTransform transform, double minY) {
        Vec3 scale = transform.scale();
        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.translate(0.0, -minY, 0.0);
        poseStack.scale((float) scale.x, (float) scale.y, (float) scale.z);
    }

    private static void renderTrainModel(GuiGraphics guiGraphics, TrainModelRegistry.TrainModel trainModel, ObjModel model, ModelTransform transform, float opacity, boolean highlight, TrainScriptRuntime.ScriptResult scripts, boolean showScriptObjects, int packedLight) {
        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        applyTransform(poseStack, transform, model.bounds().minY());
        ObjRenderer.render(model, poseStack, guiGraphics.bufferSource(), packedLight, OverlayTexture.NO_OVERLAY, ObjRenderer.ObjRenderOptions.builder()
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
        if (showScriptObjects) {
            TrainEntityRenderer.renderObjects(scripts, poseStack, guiGraphics.bufferSource(), packedLight, OverlayTexture.NO_OVERLAY, trainModel.backfaceCulling(), opacity);
        }
    }

    private static void renderRail(GuiGraphics guiGraphics, JRMLearnScene scene, RailModelRegistry.RailModel railModel, RailSegment railSegment,
                                   ProceduralJunctionGeometry.SegmentTrim trim) {
        RailTrace railTrace = RailTrace.cached(railSegment);
        RailGeometry.RailCant cant = scene.railNetwork.getCant(railSegment);
        double totalLength = railTrace.length();
        double pieceLength = Math.max(0.05, railModel.pieceLength());
        double startTrim = Math.max(0.0, trim.start());
        double endTrim = Math.max(0.0, trim.end());
        double usableStart = Math.min(startTrim, totalLength);
        double usableEnd = Math.max(usableStart, totalLength - endTrim);
        double halfPieceLength = pieceLength * 0.5;
        boolean replaceRail = startTrim > 0.0 || endTrim > 0.0;
        boolean hasOrdinaryRail = usableEnd - usableStart >= 0.03;
        ObjRenderer.ObjRenderOptions bedOnly = replaceRail ? railModel.nonRailOptions() : null;

        int pieceCount = Math.max(1, (int) Math.ceil(totalLength / pieceLength));
        for (int pieceIndex = 0; pieceIndex <= pieceCount; pieceIndex++) {
            double progress = (double) pieceIndex / pieceCount;
            double distanceAlong = progress * totalLength;
            boolean renderRail = !replaceRail || (hasOrdinaryRail && distanceAlong + halfPieceLength >= usableStart && distanceAlong - halfPieceLength <= usableEnd);
            if (!renderRail && bedOnly == null) {
                continue;
            }

            RailGeometry.RailSample sample = railTrace.sampleAtDistance(distanceAlong, cant);
            Vec3 tangent = sample.tangent();
            float yaw = (float) Math.toDegrees(Math.atan2(tangent.x, tangent.z));
            double horizontalLength = tangent.horizontalDistance();
            float pitch = horizontalLength > 1e-6 ? (float) (-Math.toDegrees(Math.atan2(tangent.y, horizontalLength))) : 0.0f;

            PoseStack poseStack = guiGraphics.pose();
            poseStack.pushPose();
            poseStack.translate(sample.position().x, sample.position().y, sample.position().z);
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            poseStack.mulPose(Axis.ZP.rotationDegrees(sample.rollRadians() * Mth.RAD_TO_DEG));
            int pieceLight = scene.packedLight(BlockPos.containing(sample.position()));
            renderModel(guiGraphics, railModel.model(), railModel.transform(), pieceLength, renderRail ? null : bedOnly, pieceLight);
            poseStack.popPose();
        }
    }

    private static void renderModel(GuiGraphics guiGraphics, ObjModel model, ModelTransform transform, double pieceLength, ObjRenderer.ObjRenderOptions options, int packedLight) {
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
        ObjRenderer.render(model, poseStack, guiGraphics.bufferSource(), packedLight, OverlayTexture.NO_OVERLAY, options);
    }
}
