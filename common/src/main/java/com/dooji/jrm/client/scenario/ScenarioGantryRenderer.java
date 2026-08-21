package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.model.GantryModelRegistry;
import com.dooji.jrm.client.model.GantryModelRegistry.GantryModel;
import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.rail.RailQuery.RailGroupHit;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class ScenarioGantryRenderer {
    private static final ObjRenderer.ObjRenderOptions renderOptions = ObjRenderer.ObjRenderOptions.builder()
            .backfaceCulling(true)
            .build();

    private ScenarioGantryRenderer() {
    }

    static void render(PoseStack poseStack, Vec3 cameraPosition, MultiBufferSource buffers) {
        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        double renderDistance = client.options.renderDistance().get() * 16.0;
        double maxDistanceSquared = renderDistance * renderDistance;
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.GANTRY || marker.gantryMarker().position().distanceToSqr(cameraPosition) > maxDistanceSquared) {
                continue;
            }

            GantryModel gantryModel = GantryModelRegistry.get(marker.gantryMarker().modelId());
            if (gantryModel == null) {
                continue;
            }

            renderModel(gantryModel, marker.gantryMarker().position(), marker.gantryMarker().yaw(), poseStack, cameraPosition, buffers, level);
        }

        if (client.player != null && ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() == MarkerType.GANTRY && ScenarioMarkerClient.currentRailGroupHit != null) {
            GantryModel gantryModel = GantryModelRegistry.get(ScenarioEditorClient.activeGantryModelId());
            if (gantryModel != null) {
                float yaw = gantryYaw(ScenarioMarkerClient.currentRailGroupHit, gantryModel.tracks(), client.player.getEyePosition(), client.player.getViewVector(1.0f));
                renderModel(gantryModel, ScenarioMarkerClient.currentRailGroupHit.position(), yaw, poseStack, cameraPosition, buffers, level);
            }
        }
    }

    private static void renderModel(GantryModel gantryModel, Vec3 position, float yaw, PoseStack poseStack, Vec3 cameraPosition, MultiBufferSource buffers, Level level) {
        poseStack.pushPose();
        poseStack.translate(position.x - cameraPosition.x, position.y - cameraPosition.y, position.z - cameraPosition.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        applyTransform(poseStack, gantryModel.transform());
        ObjModel.Bounds bounds = gantryModel.model().bounds();
        Vector3f lightPos = poseStack.last().pose().transformPosition(new Vector3f(
                (float) ((bounds.minX() + bounds.maxX()) * 0.5),
                (float) ((bounds.minY() + bounds.maxY()) * 0.5),
                (float) ((bounds.minZ() + bounds.maxZ()) * 0.5)
        ));

        int packedLight = LevelRenderer.getLightColor(level, BlockPos.containing(lightPos.x() + cameraPosition.x, lightPos.y() + cameraPosition.y, lightPos.z() + cameraPosition.z));
        ObjRenderer.renderOptimized(gantryModel.model(), poseStack, buffers, packedLight, OverlayTexture.NO_OVERLAY, renderOptions);
        poseStack.popPose();
    }

    static Vec3 connectionPoint(ScenarioMarkerData marker, String partName) {
        GantryModel gantryModel = GantryModelRegistry.get(marker.gantryMarker().modelId());
        if (gantryModel == null) {
            return null;
        }

        ObjModel.Bounds bounds = gantryModel.model().partBounds().get(partName);
        if (bounds == null) {
            return null;
        }

        Vector3f point = modelMatrix(gantryModel, marker.gantryMarker().position(), marker.gantryMarker().yaw()).transformPosition(new Vector3f(
                (float) ((bounds.minX() + bounds.maxX()) * 0.5),
                (float) bounds.minY(),
                (float) ((bounds.minZ() + bounds.maxZ()) * 0.5)
        ));
        return new Vec3(point.x(), point.y(), point.z());
    }

    static float gantryYaw(RailGroupHit railGroupHit, int trackCount, Vec3 rayOrigin, Vec3 rayDirection) {
        Vec3 tangent = new Vec3(railGroupHit.tangent().x, 0.0, railGroupHit.tangent().z);
        if (trackCount == 1) {
            Vec3 side = new Vec3(-tangent.z, 0.0, tangent.x);
            Vec3 rayPoint = rayOrigin.add(rayDirection.scale(railGroupHit.rayDistance()));
            double sideOffset = rayPoint.subtract(railGroupHit.position()).dot(side);
            if (Math.abs(sideOffset) < 1.0e-6) {
                sideOffset = rayOrigin.subtract(railGroupHit.position()).dot(side);
            }

            if (sideOffset < 0.0) {
                tangent = tangent.scale(-1.0);
            }
        }

        return (float) Math.toDegrees(Math.atan2(tangent.x, tangent.z));
    }

    static Matrix4f modelMatrix(GantryModel gantryModel, Vec3 position, float yaw) {
        PoseStack poseStack = new PoseStack();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        applyTransform(poseStack, gantryModel.transform());
        return new Matrix4f(poseStack.last().pose());
    }

    private static void applyTransform(PoseStack poseStack, ModelTransform transform) {
        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();
        Vec3 scale = transform.scale();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.scale((float) scale.x, (float) scale.y, (float) scale.z);
    }
}
