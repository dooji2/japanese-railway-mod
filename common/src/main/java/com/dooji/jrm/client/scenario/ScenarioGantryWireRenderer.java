package com.dooji.jrm.client.scenario;

import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class ScenarioGantryWireRenderer {
    private ScenarioGantryWireRenderer() {
    }

    static void render(PoseStack poseStack, Vec3 cameraPosition, MultiBufferSource buffers) {
        Minecraft client = Minecraft.getInstance();
        double renderDistance = client.options.renderDistance().get() * 16.0;
        double maxDistanceSquared = renderDistance * renderDistance;
        double lookupDistance = renderDistance + ScenarioGantryMarkerRegistry.maxConnectionDistance;
        poseStack.pushPose();
        poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
        VertexConsumer wireBuffer = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f matrix = poseStack.last().pose();
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.GANTRY) {
                continue;
            }

            double distanceSquared = marker.gantryMarker().position().distanceToSqr(cameraPosition);
            if (distanceSquared > lookupDistance * lookupDistance) {
                continue;
            }

            for (GantryConnection connection : marker.gantryMarker().connections()) {
                ScenarioMarkerData otherMarker = ScenarioMarkerClient.findMarker(MarkerType.GANTRY, connection.otherMarkerId());
                if (otherMarker == null) {
                    continue;
                }

                Vec3 start = marker.gantryMarker().position();
                Vec3 span = otherMarker.gantryMarker().position().subtract(start);
                double closestProgress = Mth.clamp(cameraPosition.subtract(start).dot(span) / Math.max(span.lengthSqr(), 1.0e-9), 0.0, 1.0);
                if (start.add(span.scale(closestProgress)).distanceToSqr(cameraPosition) > maxDistanceSquared) {
                    continue;
                }

                Vec3 firstPoint = ScenarioGantryRenderer.connectionPoint(marker, connection.firstPart());
                Vec3 otherFirstPoint = ScenarioGantryRenderer.connectionPoint(otherMarker, connection.otherFirstPart());
                if (firstPoint == null || otherFirstPoint == null) {
                    continue;
                }

                if (connection.type() == WireType.AUXILIARY) {
                    renderCurve(wireBuffer, matrix, cameraPosition, firstPoint, otherFirstPoint, sag(firstPoint, otherFirstPoint, 1.375, 14_700.0), 0.016);
                    continue;
                }

                Vec3 secondPoint = ScenarioGantryRenderer.connectionPoint(marker, connection.secondPart());
                Vec3 otherSecondPoint = ScenarioGantryRenderer.connectionPoint(otherMarker, connection.otherSecondPart());
                if (secondPoint == null || otherSecondPoint == null) {
                    continue;
                }

                double messengerSag = sag(secondPoint, otherSecondPoint, 1.511 + 1.090, 19_600.0);
                renderCurve(wireBuffer, matrix, cameraPosition, firstPoint, otherFirstPoint, 0.0, 0.01549);
                renderCurve(wireBuffer, matrix, cameraPosition, secondPoint, otherSecondPoint, messengerSag, 0.015);
                int dropperCount = Math.max(1, (int) Math.ceil(firstPoint.distanceTo(otherFirstPoint) / 5.0));
                for (int dropperIndex = 0; dropperIndex < dropperCount; dropperIndex++) {
                    double progress = (dropperIndex + 0.5) / dropperCount;
                    renderSegment(wireBuffer, matrix, cameraPosition, firstPoint.lerp(otherFirstPoint, progress), curvePoint(secondPoint, otherSecondPoint, progress, messengerSag), 0.006);
                }
            }
        }

        poseStack.popPose();
    }

    private static void renderCurve(VertexConsumer wireBuffer, Matrix4f matrix, Vec3 cameraPosition, Vec3 first, Vec3 second, double wireSag, double width) {
        int segmentCount = Math.max(1, (int) Math.ceil(first.distanceTo(second) / 2.5));
        Vec3 previousPoint = first;
        for (int segmentIndex = 1; segmentIndex <= segmentCount; segmentIndex++) {
            double progress = (double) segmentIndex / segmentCount;
            Vec3 point = curvePoint(first, second, progress, wireSag);
            renderSegment(wireBuffer, matrix, cameraPosition, previousPoint, point, width);
            previousPoint = point;
        }
    }

    private static void renderSegment(VertexConsumer wireBuffer, Matrix4f matrix, Vec3 cameraPosition, Vec3 start, Vec3 end, double width) {
        Vec3 direction = end.subtract(start);
        double length = direction.length();
        if (length < 1.0e-6) {
            return;
        }

        Vec3 side = direction.cross(cameraPosition.subtract(start.add(end).scale(0.5)));
        if (side.lengthSqr() < 1.0e-9) {
            Vec3 reference = Math.abs(direction.y / length) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
            side = direction.cross(reference);
        }

        side = side.normalize().scale(width * 0.5);
        wireBuffer.addVertex(matrix, (float) (start.x + side.x), (float) (start.y + side.y), (float) (start.z + side.z)).setColor(0, 0, 0, 255);
        wireBuffer.addVertex(matrix, (float) (end.x + side.x), (float) (end.y + side.y), (float) (end.z + side.z)).setColor(0, 0, 0, 255);
        wireBuffer.addVertex(matrix, (float) (end.x - side.x), (float) (end.y - side.y), (float) (end.z - side.z)).setColor(0, 0, 0, 255);
        wireBuffer.addVertex(matrix, (float) (start.x - side.x), (float) (start.y - side.y), (float) (start.z - side.z)).setColor(0, 0, 0, 255);
    }

    private static Vec3 curvePoint(Vec3 first, Vec3 second, double progress, double wireSag) {
        return first.lerp(second, progress).add(0.0, -4.0 * wireSag * progress * (1.0 - progress), 0.0);
    }

    private static double sag(Vec3 first, Vec3 second, double massKgPerMeter, double tensionNewtons) {
        double x = second.x - first.x;
        double z = second.z - first.z;
        return massKgPerMeter * 9.80665 * (x * x + z * z) / (8.0 * tensionNewtons);
    }
}
