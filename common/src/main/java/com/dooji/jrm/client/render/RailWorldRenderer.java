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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

public final class RailWorldRenderer {
    private RailWorldRenderer() {
    }

    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 cameraPosition) {
        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        if (level == null) {
            return;
        }

        int renderDistanceChunks = client.options.renderDistance().get();
        double renderDistanceBlocks = Math.max(16, renderDistanceChunks) * 16.0;
        int chunkRadius = Math.max(1, renderDistanceChunks);
        int centerChunkX = BlockPos.containing(cameraPosition).getX() >> 4;
        int centerChunkZ = BlockPos.containing(cameraPosition).getZ() >> 4;
        Set<Long> renderedSegmentKeys = new HashSet<>();
        for (int chunkX = centerChunkX - chunkRadius; chunkX <= centerChunkX + chunkRadius; chunkX++) {
            for (int chunkZ = centerChunkZ - chunkRadius; chunkZ <= centerChunkZ + chunkRadius; chunkZ++) {
                LevelChunk levelChunk = level.getChunk(chunkX, chunkZ);
                for (BlockEntity blockEntity : levelChunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
                        continue;
                    }

                    renderConnectedSegments(level, poseStack, buffers, cameraPosition, renderDistanceBlocks, renderedSegmentKeys, railNode);
                }
            }
        }
    }

    private static void renderConnectedSegments(Level level, PoseStack poseStack, MultiBufferSource buffers, Vec3 cameraPosition, double renderDistanceBlocks, Set<Long> renderedSegmentKeys, RailNodeBlockEntity railNode) {
        BlockPos startPos = railNode.getBlockPos();
        if (!Vec3.atCenterOf(startPos).closerThan(cameraPosition, renderDistanceBlocks)) {
            boolean hasNearbyLink = false;
            for (BlockPos linkPos : railNode.getLinkPositions()) {
                if (Vec3.atCenterOf(linkPos).closerThan(cameraPosition, renderDistanceBlocks)) {
                    hasNearbyLink = true;
                    break;
                }
            }

            if (!hasNearbyLink) {
                return;
            }
        }

        for (BlockPos endPos : railNode.getLinkPositions()) {
            long segmentKey = segmentKey(startPos, endPos);
            if (!renderedSegmentKeys.add(segmentKey)) {
                continue;
            }

            BlockEntity otherBlockEntity = level.getBlockEntity(endPos);
            if (!(otherBlockEntity instanceof RailNodeBlockEntity otherNode) || !otherNode.hasLink(startPos)) {
                continue;
            }

            RailSegment railSegment = createSegment(level, startPos, endPos);
            if (railSegment == null) {
                continue;
            }

            renderSegment(level, poseStack, buffers, cameraPosition, railSegment);
        }
    }

    private static void renderSegment(Level level, PoseStack poseStack, MultiBufferSource buffers, Vec3 cameraPosition, RailSegment railSegment) {
        ResourceLocation modelId = RailNodeBlockEntity.getSegmentModelId(level, railSegment);
        RailModelRegistry.RailModel railModel = RailModelRegistry.get(modelId);
        if (railModel == null || railModel.model() == null) {
            return;
        }

        BlockPos origin = railSegment.startPos();
        int packedOverlay = OverlayTexture.NO_OVERLAY;
        poseStack.pushPose();
        poseStack.translate(origin.getX() - cameraPosition.x, origin.getY() - cameraPosition.y, origin.getZ() - cameraPosition.z);
        if (!RailSegmentRenderCache.renderSegment(level, origin, railSegment, railModel, packedOverlay, poseStack)) {
            renderUncachedSegment(level, poseStack, buffers, origin, railSegment, railModel, packedOverlay);
        }
        
        poseStack.popPose();
    }

    private static void renderUncachedSegment(Level level, PoseStack poseStack, MultiBufferSource buffers, BlockPos origin, RailSegment railSegment, RailModelRegistry.RailModel railModel, int packedOverlay) {
        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        double totalLength = railTrace.length();
        double pieceLength = Math.max(0.05, railModel.pieceLength());
        int pieceCount = Math.max(1, (int) Math.ceil(totalLength / pieceLength));
        for (int pieceIndex = 0; pieceIndex <= pieceCount; pieceIndex++) {
            double progress = pieceCount > 0 ? (double) pieceIndex / pieceCount : 0.0;
            double distanceAlong = progress * totalLength;
            RailGeometry.RailSample sample = railTrace.sampleAtDistance(distanceAlong);
            Vec3 position = sample.position();
            Vec3 tangent = sample.tangent();
            float yaw = JRMMathUtil.getYawFromVector(tangent);
            float pitch = JRMMathUtil.getPitchFromVector(tangent);
            BlockPos lightPos = BlockPos.containing(position.x, position.y, position.z);
            int packedLight = LevelRenderer.getLightColor(level, lightPos);

            poseStack.pushPose();
            poseStack.translate(position.x - origin.getX(), position.y - origin.getY(), position.z - origin.getZ());
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            renderModel(railModel.model(), railModel.transform(), poseStack, buffers, packedLight, packedOverlay, pieceLength);
            poseStack.popPose();
        }
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay, double pieceLength) {
        ObjModel.Bounds bounds = model.bounds();
        double sizeZ = Math.max(bounds.sizeZ(), 1.0e-6);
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

    private static RailSegment createSegment(Level level, BlockPos startPos, BlockPos endPos) {
        BlockState startState = level.getBlockState(startPos);
        BlockState endState = level.getBlockState(endPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            return null;
        }

        Direction startFacing = startState.getValue(RailNodeBlock.facing);
        Direction endFacing = endState.getValue(RailNodeBlock.facing).getOpposite();
        if (startPos.asLong() <= endPos.asLong()) {
            return new RailSegment(startPos, endPos, startFacing, endFacing);
        }

        return new RailSegment(endPos, startPos, endFacing.getOpposite(), startFacing.getOpposite());
    }

    private static long segmentKey(BlockPos firstPos, BlockPos secondPos) {
        long firstLong = firstPos.asLong();
        long secondLong = secondPos.asLong();
        if (firstLong < secondLong) {
            return (firstLong * 31L) ^ secondLong;
        }

        return (secondLong * 31L) ^ firstLong;
    }
}
