package com.dooji.jrm.client.scenario;

import com.dooji.jrm.network.ScenarioMarkersRequestPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailQuery.RailGroupHit;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryMarker;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.StopAreaSide;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioMarkerClient {
    static final int raycastRange = 48;
    static final double markerRenderRange = 96.0;
    static final List<ScenarioMarkerData> markers = new ArrayList<>();
    static final Map<ScenarioMarkerData, MarkerRenderData> cachedMarkerRenderData = new IdentityHashMap<>();
    static final Map<ScenarioMarkerData, PlatformDoorRenderData> cachedPlatformDoorRenderData = new IdentityHashMap<>();
    private static final Map<GantryConnection, CatenarySpan> cachedCatenarySpans = new IdentityHashMap<>();
    static RailHit currentRailHit;
    static RailGroupHit currentRailGroupHit;
    static Vec3 currentRailPoint;
    static BlockHitResult currentBlockHit;
    static Vec3 currentBlockPoint;
    static RailSegment startRailSegment;
    static double startDistanceAlong;
    static BlockPos pendingLinkBlockPos;
    static PlatformDoorPreview currentPlatformDoorPreview;
    static List<PathSection> previewPathSections = List.of();
    static ScenarioMarkerData hoveredMarker;
    static ResourceKey<Level> markerSyncDimension;
    static boolean useHandled;

    private ScenarioMarkerClient() {
    }

    public static void onClientTick(Minecraft client) {
        ScenarioMarkerInteractionClient.onClientTick(client);
        if (client.player == null || !client.options.keyUse.isDown()) {
            useHandled = false;
        }

        if (client.level != null && canKeepSyncedMarkers(client)) {
            if (markerSyncDimension == null || !markerSyncDimension.equals(client.level.dimension())) {
                markerSyncDimension = client.level.dimension();
                markers.clear();
                cachedMarkerRenderData.clear();
                cachedPlatformDoorRenderData.clear();
                cachedCatenarySpans.clear();
                Services.PLATFORM.sendToServer(new ScenarioMarkersRequestPayload());
            }
        } else {
            markerSyncDimension = null;
            markers.clear();
            cachedMarkerRenderData.clear();
            cachedPlatformDoorRenderData.clear();
            cachedCatenarySpans.clear();
        }

        if ((!ScenarioEditorClient.isMarkerMode() && !ScenarioEditorClient.isMarkerManageMode()) || client.level == null || client.player == null) {
            ScenarioMarkerInteractionClient.clearPreview();
            hoveredMarker = null;
            return;
        }

        ScenarioMarkerInteractionClient.updateInteractionState(client);
    }

    public static boolean onUse() {
        return ScenarioMarkerInteractionClient.onUse();
    }

    public static void render(PoseStack poseStack, Vec3 cameraPosition, MultiBufferSource bufferSource) {
        ScenarioGantryRenderer.render(poseStack, cameraPosition, bufferSource);
        ScenarioGantryWireRenderer.render(poseStack, cameraPosition, bufferSource);
        ScenarioMarkerRenderer.render(poseStack, cameraPosition, bufferSource);
    }

    public static Component selectionHint() {
        return ScenarioMarkerInteractionClient.selectionHint();
    }

    public static Vec3 contactWirePoint(Level level, Vec3 position, RailAnchor railAnchor, double radius) {
        Vec3 closestPoint = null;
        double closestDistanceSquared = radius * radius;
        double lookupDistance = radius + ScenarioGantryMarkerRegistry.maxConnectionDistance;
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() != MarkerType.GANTRY) {
                continue;
            }

            if (marker.gantryMarker().position().subtract(position).horizontalDistanceSqr() > lookupDistance * lookupDistance) {
                continue;
            }

            for (GantryConnection connection : marker.gantryMarker().connections()) {
                if (connection.type() != WireType.CATENARY) {
                    continue;
                }

                CatenarySpan span = catenarySpan(level, marker, connection);
                if (span == null) {
                    continue;
                }

                Vec3 wirePoint = span.contactPoint(position);
                double distanceSquared = wirePoint.subtract(position).horizontalDistanceSqr();
                if (distanceSquared > closestDistanceSquared) {
                    continue;
                }

                if (ScenarioMarkerPaths.contains(span.pathSections(), railAnchor, 0.0)) {
                    closestDistanceSquared = distanceSquared;
                    closestPoint = wirePoint;
                }
            }
        }

        return closestPoint;
    }

    private static CatenarySpan catenarySpan(Level level, ScenarioMarkerData marker, GantryConnection connection) {
        CatenarySpan cachedSpan = cachedCatenarySpans.get(connection);
        if (cachedSpan != null) {
            return cachedSpan;
        }

        ScenarioMarkerData otherMarker = findMarker(MarkerType.GANTRY, connection.otherMarkerId());
        if (otherMarker == null) {
            return null;
        }

        Vec3 firstPoint = ScenarioGantryRenderer.connectionPoint(marker, connection.firstPart());
        Vec3 otherFirstPoint = ScenarioGantryRenderer.connectionPoint(otherMarker, connection.otherFirstPart());
        if (firstPoint == null || otherFirstPoint == null) {
            return null;
        }

        SegmentPoint firstTrackPoint = nearestTrackPoint(marker.gantryMarker(), firstPoint);
        SegmentPoint secondTrackPoint = nearestTrackPoint(otherMarker.gantryMarker(), otherFirstPoint);
        List<PathSection> pathSections = ScenarioRailPathing.buildPathSections(level, firstTrackPoint.railSegment(), firstTrackPoint.distanceAlong(), secondTrackPoint.railSegment(), secondTrackPoint.distanceAlong());
        if (pathSections.isEmpty()) {
            return null;
        }

        CatenarySpan span = new CatenarySpan(firstPoint, otherFirstPoint, pathSections);
        cachedCatenarySpans.put(connection, span);
        return span;
    }

    private static SegmentPoint nearestTrackPoint(GantryMarker marker, Vec3 position) {
        SegmentPoint closestPoint = marker.trackPoints().getFirst();
        double closestDistanceSquared = Double.MAX_VALUE;
        for (SegmentPoint trackPoint : marker.trackPoints()) {
            Vec3 trackPosition = ScenarioMarkerRenderer.segmentPointPosition(null, trackPoint);
            double distanceSquared = trackPosition.subtract(position).horizontalDistanceSqr();
            if (distanceSquared < closestDistanceSquared) {
                closestDistanceSquared = distanceSquared;
                closestPoint = trackPoint;
            }
        }

        return closestPoint;
    }

    public static void applySyncedMarkers(List<ScenarioMarkerData> syncedMarkers) {
        markers.clear();
        markers.addAll(syncedMarkers);
        cachedMarkerRenderData.clear();
        cachedPlatformDoorRenderData.clear();
        cachedCatenarySpans.clear();
        hoveredMarker = null;
    }

    public static void addSyncedMarker(ScenarioMarkerData marker) {
        markers.add(marker);
        ScenarioMarkerInteractionClient.onGantryMarkerCreated(marker);
    }

    public static void updateSyncedMarker(ScenarioMarkerData updatedMarker) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            ScenarioMarkerData marker = markers.get(markerIndex);
            if (marker.markerType() != updatedMarker.markerType() || marker.markerId() != updatedMarker.markerId()) {
                continue;
            }

            markers.set(markerIndex, updatedMarker);
            cachedMarkerRenderData.remove(marker);
            cachedPlatformDoorRenderData.remove(marker);
            if (updatedMarker.markerType() == MarkerType.GANTRY) {
                cachedCatenarySpans.clear();
            }

            if (hoveredMarker != null && hoveredMarker.markerType() == updatedMarker.markerType() && hoveredMarker.markerId() == updatedMarker.markerId()) {
                hoveredMarker = markers.get(markerIndex);
            }

            return;
        }
    }

    public static void removeSyncedMarker(MarkerType markerType, int markerId) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            ScenarioMarkerData marker = markers.get(markerIndex);
            if (marker.markerType() != markerType || marker.markerId() != markerId) {
                continue;
            }

            markers.remove(markerIndex);
            cachedMarkerRenderData.remove(marker);
            cachedPlatformDoorRenderData.remove(marker);
            if (hoveredMarker != null && hoveredMarker.markerType() == markerType && hoveredMarker.markerId() == markerId) {
                hoveredMarker = null;
            }

            if (markerType == MarkerType.GANTRY) {
                cachedCatenarySpans.clear();
                for (int gantryIndex = 0; gantryIndex < markers.size(); gantryIndex++) {
                    ScenarioMarkerData gantryMarker = markers.get(gantryIndex);
                    if (gantryMarker.markerType() != MarkerType.GANTRY) {
                        continue;
                    }

                    GantryMarker updatedMarker = gantryMarker.gantryMarker().withoutConnectionsTo(markerId);
                    if (!updatedMarker.equals(gantryMarker.gantryMarker())) {
                        markers.set(gantryIndex, ScenarioMarkerData.gantry(updatedMarker));
                    }
                }
            }

            return;
        }
    }

    public static String markerName(MarkerType markerType, int markerId) {
        ScenarioMarkerData marker = findMarker(markerType, markerId);
        return marker == null ? "" : marker.displayName();
    }

    static ScenarioMarkerData findMarker(MarkerType markerType, int markerId) {
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() == markerType && marker.markerId() == markerId) {
                return marker;
            }
        }

        return null;
    }

    public static List<MarkerOption> markerOptions(MarkerType markerType) {
        List<MarkerOption> options = new ArrayList<>();
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() != markerType) {
                continue;
            }

            options.add(new MarkerOption(marker.markerId(), marker.displayName(), marker.platformNumber()));
        }

        return options;
    }

    private static boolean canKeepSyncedMarkers(Minecraft client) {
        return client.player != null;
    }

    record MarkerRenderData(List<LineSprite> pathLines, Vec3 startPoint, Vec3 endPoint, Vec3 centerPoint, double markerHeight) {}
    private record CatenarySpan(Vec3 firstPoint, Vec3 secondPoint, List<PathSection> pathSections) {
        Vec3 contactPoint(Vec3 position) {
            double spanX = secondPoint.x - firstPoint.x;
            double spanZ = secondPoint.z - firstPoint.z;
            double progress = Mth.clamp(((position.x - firstPoint.x) * spanX + (position.z - firstPoint.z) * spanZ) / Math.max(spanX * spanX + spanZ * spanZ, 1.0e-9), 0.0, 1.0);
            return firstPoint.lerp(secondPoint, progress).add(0.0, -0.007745, 0.0);
        }
    }
    record PlatformDoorRenderData(List<LineSprite> leftLines, List<LineSprite> rightLines, List<PlatformDoorSample> samples) {}
    record PlatformDoorSample(int platformMarkerId, StopAreaSide side, SegmentPoint point, Vec3 position) {}
    record LineSprite(Vec3 firstPoint, Vec3 secondPoint) {}
    public record MarkerOption(int markerId, String displayName, String platformNumber) {}
    record PlatformDoorPreview(int platformMarkerId, StopAreaSide side, SegmentPoint point, Vec3 position) {}
}
