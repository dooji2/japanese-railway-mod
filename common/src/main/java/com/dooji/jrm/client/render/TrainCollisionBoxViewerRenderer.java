package com.dooji.jrm.client.render;

import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.walk.TrainCollisionArea;
import com.dooji.jrm.train.walk.TrainCollisionBox;
import com.dooji.jrm.train.walk.TrainDoorway;
import com.dooji.jrm.train.walk.TrainRamp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

public final class TrainCollisionBoxViewerRenderer {
    private static final double nearbyTrainRange = 24.0;
    private static final double overlayExpand = 0.003;
    private static boolean enabled = false;

    private static final DebugColor floorColor = DebugColor.of(0xE0DE1A);
    private static final DebugColor rampColor = DebugColor.of(0x1AE021);
    private static final DebugColor solidColor = DebugColor.of(0xE01A1A);
    private static final DebugColor doorwayColor = DebugColor.of(0xE08A1A);
    private static final DebugColor playerColor = DebugColor.of(0x1AA7E0);

    private TrainCollisionBoxViewerRenderer() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean enabled) {
        TrainCollisionBoxViewerRenderer.enabled = enabled;
    }

    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 cameraPosition, float partialTicks) {
        if (!enabled) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.level == null || cameraPosition == null) {
            return;
        }

        TrainEntity train = findNearestTrain(client.level.getEntitiesOfClass(
                TrainEntity.class,
                new AABB(cameraPosition, cameraPosition).inflate(nearbyTrainRange),
                candidate -> candidate != null && !candidate.getDefinition().collisionArea().isEmpty()
        ), cameraPosition);
        if (train == null) {
            return;
        }

        TrainCollisionArea collisionArea = train.getDefinition().collisionArea();
        if (collisionArea.isEmpty()) {
            return;
        }

        TrainBodyPose bodyPose = TrainBodyPose.ofBogieEntityIds(train, partialTicks);
        double verticalOffset = previewVerticalOffset(train);
        VertexConsumer lineBuffer = buffers.getBuffer(RenderType.lines());

        poseStack.pushPose();
        poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

        for (TrainCollisionBox floor : collisionArea.floors()) {
            renderBox(poseStack, lineBuffer, bodyPose, floor, floorColor, verticalOffset);
        }

        for (TrainCollisionBox solid : collisionArea.solids()) {
            renderBox(poseStack, lineBuffer, bodyPose, solid, solidColor, verticalOffset);
        }

        for (TrainDoorway doorway : collisionArea.doorways()) {
            renderBox(poseStack, lineBuffer, bodyPose, doorway.asBox(), doorwayColor, verticalOffset);
        }

        for (TrainRamp ramp : collisionArea.ramps()) {
            renderRamp(poseStack, lineBuffer, bodyPose, ramp, rampColor, verticalOffset);
        }

        renderPlayerBody(client.player, train, poseStack, lineBuffer);

        poseStack.popPose();
    }

    private static TrainEntity findNearestTrain(List<TrainEntity> trains, Vec3 cameraPosition) {
        TrainEntity nearest = null;
        double nearestDistanceSqr = Double.POSITIVE_INFINITY;
        for (TrainEntity train : trains) {
            double distanceSqr = train.position().distanceToSqr(cameraPosition);
            if (distanceSqr < nearestDistanceSqr) {
                nearestDistanceSqr = distanceSqr;
                nearest = train;
            }
        }

        return nearest;
    }

    private static void renderBox(PoseStack poseStack, VertexConsumer lineBuffer, TrainBodyPose bodyPose, TrainCollisionBox box, DebugColor color, double verticalOffset) {
        Vec3 min = box.min().subtract(overlayExpand, overlayExpand, overlayExpand);
        Vec3 max = box.max().add(overlayExpand, overlayExpand, overlayExpand);
        Vec3[] corners = new Vec3[]{
                world(bodyPose, min.x, min.y, min.z, verticalOffset),
                world(bodyPose, max.x, min.y, min.z, verticalOffset),
                world(bodyPose, max.x, min.y, max.z, verticalOffset),
                world(bodyPose, min.x, min.y, max.z, verticalOffset),
                world(bodyPose, min.x, max.y, min.z, verticalOffset),
                world(bodyPose, max.x, max.y, min.z, verticalOffset),
                world(bodyPose, max.x, max.y, max.z, verticalOffset),
                world(bodyPose, min.x, max.y, max.z, verticalOffset)
        };
        renderOutline(poseStack, lineBuffer, corners, color);
    }

    private static void renderRamp(PoseStack poseStack, VertexConsumer lineBuffer, TrainBodyPose bodyPose, TrainRamp ramp, DebugColor color, double verticalOffset) {
        double minX = ramp.min().x - overlayExpand;
        double maxX = ramp.max().x + overlayExpand;
        double minY = ramp.min().y - overlayExpand;
        double minZ = ramp.min().z - overlayExpand;
        double maxZ = ramp.max().z + overlayExpand;

        Vec3 localTop0 = new Vec3(minX, ramp.supportHeightAt(new Vec3(minX, 0.0, minZ)) + overlayExpand, minZ);
        Vec3 localTop1 = new Vec3(maxX, ramp.supportHeightAt(new Vec3(maxX, 0.0, minZ)) + overlayExpand, minZ);
        Vec3 localTop2 = new Vec3(maxX, ramp.supportHeightAt(new Vec3(maxX, 0.0, maxZ)) + overlayExpand, maxZ);
        Vec3 localTop3 = new Vec3(minX, ramp.supportHeightAt(new Vec3(minX, 0.0, maxZ)) + overlayExpand, maxZ);
        Vec3[] corners = new Vec3[]{
                world(bodyPose, minX, minY, minZ, verticalOffset),
                world(bodyPose, maxX, minY, minZ, verticalOffset),
                world(bodyPose, maxX, minY, maxZ, verticalOffset),
                world(bodyPose, minX, minY, maxZ, verticalOffset),
                world(bodyPose, localTop0.x, localTop0.y, localTop0.z, verticalOffset),
                world(bodyPose, localTop1.x, localTop1.y, localTop1.z, verticalOffset),
                world(bodyPose, localTop2.x, localTop2.y, localTop2.z, verticalOffset),
                world(bodyPose, localTop3.x, localTop3.y, localTop3.z, verticalOffset)
        };
        renderOutline(poseStack, lineBuffer, corners, color);
    }

    private static Vec3 world(TrainBodyPose bodyPose, double x, double y, double z, double verticalOffset) {
        return bodyPose.localToWorld(new Vec3(x, y, z)).add(0.0, verticalOffset, 0.0);
    }

    private static double previewVerticalOffset(TrainEntity train) {
        if (train == null) {
            return 0.0;
        }

        TrainModelRegistry.TrainModel model = TrainModelRegistry.get(train.getTrainType());
        if (model == null || model.body() == null) {
            return 0.0;
        }

        return model.bodyTransform().offset().y - model.body().bounds().minY();
    }

    private static void renderPlayerBody(LocalPlayer player, TrainEntity train, PoseStack poseStack, VertexConsumer lineBuffer) {
        if (player == null || player.getVehicle() != train) {
            return;
        }

        double radius = player.getBbWidth() * 0.5 + overlayExpand;
        double minY = player.getBoundingBox().minY - overlayExpand;
        double maxY = minY + player.getBbHeight() + overlayExpand * 2.0;
        Vec3 feet = new Vec3(player.getX(), minY, player.getZ());
        Vec3[] corners = new Vec3[]{
                new Vec3(feet.x - radius, minY, feet.z - radius),
                new Vec3(feet.x + radius, minY, feet.z - radius),
                new Vec3(feet.x + radius, minY, feet.z + radius),
                new Vec3(feet.x - radius, minY, feet.z + radius),
                new Vec3(feet.x - radius, maxY, feet.z - radius),
                new Vec3(feet.x + radius, maxY, feet.z - radius),
                new Vec3(feet.x + radius, maxY, feet.z + radius),
                new Vec3(feet.x - radius, maxY, feet.z + radius)
        };
        renderOutline(poseStack, lineBuffer, corners, playerColor);
    }

    private static void renderOutline(PoseStack poseStack, VertexConsumer lineBuffer, Vec3[] corners, DebugColor color) {
        Matrix4f matrix = poseStack.last().pose();

        addLine(lineBuffer, matrix, corners[0], corners[1], color);
        addLine(lineBuffer, matrix, corners[1], corners[2], color);
        addLine(lineBuffer, matrix, corners[2], corners[3], color);
        addLine(lineBuffer, matrix, corners[3], corners[0], color);
        addLine(lineBuffer, matrix, corners[4], corners[5], color);
        addLine(lineBuffer, matrix, corners[5], corners[6], color);
        addLine(lineBuffer, matrix, corners[6], corners[7], color);
        addLine(lineBuffer, matrix, corners[7], corners[4], color);
        addLine(lineBuffer, matrix, corners[0], corners[4], color);
        addLine(lineBuffer, matrix, corners[1], corners[5], color);
        addLine(lineBuffer, matrix, corners[2], corners[6], color);
        addLine(lineBuffer, matrix, corners[3], corners[7], color);
    }

    private static void addLine(VertexConsumer consumer, Matrix4f matrix, Vec3 start, Vec3 end, DebugColor color) {
        Vec3 normal = end.subtract(start);
        double length = normal.length();
        float normalX = length > 1.0e-6 ? (float) (normal.x / length) : 1.0f;
        float normalY = length > 1.0e-6 ? (float) (normal.y / length) : 0.0f;
        float normalZ = length > 1.0e-6 ? (float) (normal.z / length) : 0.0f;

        consumer.addVertex(matrix, (float) start.x, (float) start.y, (float) start.z).setColor(color.red(), color.green(), color.blue(), 1.0f).setNormal(normalX, normalY, normalZ);
        consumer.addVertex(matrix, (float) end.x, (float) end.y, (float) end.z).setColor(color.red(), color.green(), color.blue(), 1.0f).setNormal(normalX, normalY, normalZ);
    }

    private record DebugColor(float red, float green, float blue) {
        private static DebugColor of(int rgb) {
            float red = ((rgb >> 16) & 0xFF) / 255.0f;
            float green = ((rgb >> 8) & 0xFF) / 255.0f;
            float blue = (rgb & 0xFF) / 255.0f;
            return new DebugColor(red, green, blue);
        }
    }
}
