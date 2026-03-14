package com.dooji.jrm.client.render;

import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.render.cache.RailSegmentRenderCache;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNodeBlock;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.util.JRMMathUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RailNodeBlockEntityRenderer implements BlockEntityRenderer<RailNodeBlockEntity> {
    public RailNodeBlockEntityRenderer(BlockEntityRendererProvider.Context rendererContext) {
    }

    @Override
    public void render(RailNodeBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return;
        }

        List<BlockPos> linkedPositions = blockEntity.getLinkPositions();
        if (linkedPositions.isEmpty()) {
            return;
        }

        Set<Long> renderedSegmentKeys = new HashSet<>();
        for (BlockPos otherPos : linkedPositions) {
            if (blockEntity.getBlockPos().asLong() > otherPos.asLong()) {
                continue;
            }

            long pos1Long = blockEntity.getBlockPos().asLong();
            long pos2Long = otherPos.asLong();
            long segmentKey = pos1Long < pos2Long ? (pos1Long * 31L) ^ pos2Long : (pos2Long * 31L) ^ pos1Long;
            if (!renderedSegmentKeys.add(segmentKey)) {
                continue;
            }

            BlockState startState = blockEntity.getBlockState();
            BlockState endState = level.getBlockState(otherPos);
            if (!(endState.getBlock() instanceof RailNodeBlock)) {
                continue;
            }

            Direction startDir = startState.getValue(RailNodeBlock.facing);
            Direction endDir = endState.getValue(RailNodeBlock.facing).getOpposite();
            RailSegment railSegment = new RailSegment(blockEntity.getBlockPos(), otherPos, startDir, endDir);

            ResourceLocation modelId = RailNodeBlockEntity.getSegmentModelId(level, railSegment);
            RailModelRegistry.RailModel railModel = RailModelRegistry.get(modelId);
            if (railModel == null || railModel.model() == null) {
                continue;
            }

            if (RailSegmentRenderCache.renderSegment(level, blockEntity.getBlockPos(), railSegment, railModel, packedOverlay, poseStack)) {
                continue;
            }

            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double totalLength = railTrace.length();
            double pieceLength = Math.max(0.05, railModel.pieceLength());
            int pieceCount = Math.max(1, (int) Math.ceil(totalLength / pieceLength));
            BlockPos origin = blockEntity.getBlockPos();
            for (int i = 0; i <= pieceCount; i++) {
                double t = pieceCount > 0 ? (double) i / pieceCount : 0.0;
                double distance = t * totalLength;
                RailGeometry.RailSample sample = railTrace.sampleAtDistance(distance);
                Vec3 position = sample.position();
                Vec3 tangent = sample.tangent();
                float yaw = JRMMathUtil.getYawFromVector(tangent);
                float pitch = JRMMathUtil.getPitchFromVector(tangent);
                poseStack.pushPose();
                poseStack.translate(position.x - origin.getX(), position.y - origin.getY(), position.z - origin.getZ());
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
                BlockPos lightPos = BlockPos.containing(position.x, position.y, position.z);
                int pieceLight = LevelRenderer.getLightColor(level, lightPos);
                renderModel(railModel.model(), railModel.transform(), poseStack, buffers, pieceLight, packedOverlay, pieceLength);
                poseStack.popPose();
            }
        }
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay, double pieceLength) {
        ObjModel.Bounds bounds = model.bounds();
        double sizeZ = Math.max(bounds.sizeZ(), 1e-6);
        double scaleZ = pieceLength / sizeZ;
        Vec3 scale = transform.scale();
        float scaleX = (float) scale.x;
        float scaleY = (float) scale.y;
        float scaleAlongSegment = (float) (scaleZ * scale.z);
        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.scale(scaleX, scaleY, scaleAlongSegment);
        model.render(poseStack, buffers, packedLight, packedOverlay);
    }

    @Override
    public boolean shouldRender(RailNodeBlockEntity blockEntity, Vec3 cameraPos) {
        List<BlockPos> linkedPositions = blockEntity.getLinkPositions();
        if (linkedPositions.isEmpty()) {
            return BlockEntityRenderer.super.shouldRender(blockEntity, cameraPos);
        }

        int chunkDistance = Minecraft.getInstance().options.renderDistance().get();
        double maxDistance = Math.max(16, chunkDistance) * 16.0;
        if (Vec3.atCenterOf(blockEntity.getBlockPos()).closerThan(cameraPos, maxDistance)) {
            return true;
        }

        for (BlockPos linkPos : linkedPositions) {
            if (Vec3.atCenterOf(linkPos).closerThan(cameraPos, maxDistance)) {
                return true;
            }
        }
        
        return false;
    }
}
