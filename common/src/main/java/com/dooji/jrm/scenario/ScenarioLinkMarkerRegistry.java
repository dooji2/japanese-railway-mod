package com.dooji.jrm.scenario;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.obj.ObjCrossingBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.rail.RailCrossingRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.signal.RailSignalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ScenarioLinkMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_link_markers";
    private static final Map<ResourceKey<Level>, ScenarioLinkMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<LinkMarker> markers = new ArrayList<>();
    private int nextMarkerId = 1;

    public static ScenarioLinkMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioLinkMarkerRegistry::new, ScenarioLinkMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioLinkMarkerRegistry());
    }

    public static boolean isLinkableBlock(Level level, BlockPos blockPos) {
        if (level == null || blockPos == null || !level.isLoaded(blockPos)) {
            return false;
        }

        BlockEntity blockEntity = level.getBlockEntity(blockPos);
        if (blockEntity instanceof AbstractSpeedLimitSignBlockEntity) {
            return true;
        }

        return blockEntity instanceof ObjModelBlockEntity
                && (level.getBlockState(blockPos).getBlock() instanceof ObjSignalBlock
                || level.getBlockState(blockPos).getBlock() instanceof ObjCrossingBlock);
    }

    public static void refreshLinkedBlock(Level level, BlockPos linkedBlockPos) {
        if (linkedBlockPos == null || !level.isLoaded(linkedBlockPos)) {
            return;
        }

        BlockEntity blockEntity = level.getBlockEntity(linkedBlockPos);
        if (blockEntity instanceof AbstractSpeedLimitSignBlockEntity speedLimitSign) {
            speedLimitSign.updateRailNetwork();
            return;
        }

        if (blockEntity instanceof ObjModelBlockEntity objModel && level.getBlockState(linkedBlockPos).getBlock() instanceof ObjSignalBlock) {
            RailSignalRegistry railSignalRegistry = RailSignalRegistry.get(level);
            RailSignalRegistry.SignalMarkerState previousMarkerState = railSignalRegistry.markerState(linkedBlockPos);
            railSignalRegistry.updateSignal(level, linkedBlockPos, objModel.getPlacementYaw());
            ScenarioMapPushManager.markDirty(level);
            if (!Objects.equals(previousMarkerState, railSignalRegistry.markerState(linkedBlockPos))) {
                ScriptSync.broadcastTrack((ServerLevel) level);
            }
            return;
        }

        if (blockEntity instanceof ObjModelBlockEntity && level.getBlockState(linkedBlockPos).getBlock() instanceof ObjCrossingBlock) {
            RailCrossingRegistry.get(level).updateCrossing(level, linkedBlockPos);
            return;
        }

        RailSegmentRegistry railSegmentRegistry = RailSegmentRegistry.get(level);
        RailSignalRegistry railSignalRegistry = RailSignalRegistry.get(level);
        boolean removedSpeedLimitMarkers = !railSegmentRegistry.markerStatesForSign(linkedBlockPos).isEmpty();
        boolean removedSignalMarker = railSignalRegistry.markerState(linkedBlockPos) != null;
        railSegmentRegistry.removeMarkersForSign(linkedBlockPos);
        railSignalRegistry.removeSignal(linkedBlockPos);
        RailCrossingRegistry.get(level).removeCrossing(linkedBlockPos);
        if (removedSpeedLimitMarkers || removedSignalMarker) {
            ScriptSync.broadcastTrack((ServerLevel) level);
        }
    }

    public void setMarkers(List<LinkMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        nextMarkerId = 1;
        for (LinkMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
        }

        setDirty();
    }

    public LinkMarker addAndReturn(LinkMarker marker) {
        return addAndReturn(null, marker);
    }

    public LinkMarker addAndReturn(Level level, LinkMarker marker) {
        LinkMarker normalized = normalizeMarker(marker);
        if (level == null || normalized.linkedBlockPos() == null || !level.isLoaded(normalized.linkedBlockPos()) || !(level.getBlockState(normalized.linkedBlockPos()).getBlock() instanceof ObjCrossingBlock)) {
            for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
                LinkMarker existing = markers.get(markerIndex);
                if (!existing.linkedBlockPos().equals(normalized.linkedBlockPos())) {
                    continue;
                }

                LinkMarker replacement = new LinkMarker(existing.markerId(), normalized.displayName(), normalized.linkedBlockPos(), normalized.point());
                markers.set(markerIndex, replacement);
                setDirty();
                return replacement;
            }
        }

        markers.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean updateMarker(LinkMarker updatedMarker) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            if (markers.get(markerIndex).markerId() != updatedMarker.markerId()) {
                continue;
            }

            markers.set(markerIndex, normalizeMarker(updatedMarker));
            setDirty();
            return true;
        }

        return false;
    }

    public boolean removeMarker(int markerId) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            if (markers.get(markerIndex).markerId() != markerId) {
                continue;
            }

            markers.remove(markerIndex);
            setDirty();
            return true;
        }

        return false;
    }

    public boolean removeByLinkedBlockPos(BlockPos linkedBlockPos) {
        if (linkedBlockPos == null) {
            return false;
        }

        boolean removed = markers.removeIf(marker -> marker.linkedBlockPos().equals(linkedBlockPos));
        if (removed) {
            setDirty();
        }

        return removed;
    }

    public LinkMarker marker(int markerId) {
        for (LinkMarker marker : markers) {
            if (marker.markerId() == markerId) {
                return marker;
            }
        }

        return null;
    }

    public LinkMarker findByLinkedBlockPos(BlockPos linkedBlockPos) {
        for (LinkMarker marker : markers) {
            if (marker.linkedBlockPos().equals(linkedBlockPos)) {
                return marker;
            }
        }

        return null;
    }

    public List<LinkMarker> findAllByLinkedBlockPos(BlockPos linkedBlockPos) {
        if (linkedBlockPos == null) {
            return List.of();
        }

        List<LinkMarker> linkedMarkers = new ArrayList<>();
        for (LinkMarker marker : markers) {
            if (marker.linkedBlockPos().equals(linkedBlockPos)) {
                linkedMarkers.add(marker);
            }
        }

        return linkedMarkers.isEmpty() ? List.of() : List.copyOf(linkedMarkers);
    }

    public List<LinkMarker> markers() {
        return List.copyOf(markers);
    }

    public boolean removeInvalidMarkers(Level level) {
        boolean removed = false;
        List<BlockPos> affectedBlocks = new ArrayList<>();
        for (int markerIndex = markers.size() - 1; markerIndex >= 0; markerIndex--) {
            LinkMarker marker = markers.get(markerIndex);
            if (isValidMarker(level, marker)) {
                continue;
            }

            affectedBlocks.add(marker.linkedBlockPos());
            markers.remove(markerIndex);
            removed = true;
        }

        if (removed) {
            setDirty();
            for (BlockPos affectedBlock : affectedBlocks) {
                refreshLinkedBlock(level, affectedBlock);
            }
        }

        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (LinkMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("DisplayName", marker.displayName());
            markerTag.putLong("LinkedBlockPos", marker.linkedBlockPos().asLong());

            CompoundTag pointTag = new CompoundTag();
            ScenarioMarkerPaths.saveRailSegment(pointTag, marker.point().railSegment());
            pointTag.putDouble("Distance", marker.point().distanceAlong());
            markerTag.put("Point", pointTag);
            markerList.add(markerTag);
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static ScenarioLinkMarkerRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioLinkMarkerRegistry registry = new ScenarioLinkMarkerRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);
        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);
            int markerId = markerTag.getInt("MarkerId");
            String displayName = markerTag.getString("DisplayName");
            BlockPos linkedBlockPos = BlockPos.of(markerTag.getLong("LinkedBlockPos"));
            CompoundTag pointTag = markerTag.getCompound("Point");
            SegmentPoint point = new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(pointTag), pointTag.getDouble("Distance"));
            LinkMarker normalizedMarker = registry.normalizeMarker(new LinkMarker(markerId, displayName, linkedBlockPos, point));
            registry.markers.add(normalizedMarker);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        return registry;
    }

    private LinkMarker normalizeMarker(LinkMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        String displayName = marker.displayName() == null ? "" : marker.displayName().trim();
        return new LinkMarker(markerId, displayName, marker.linkedBlockPos(), marker.point());
    }

    private static boolean isValidMarker(Level level, LinkMarker marker) {
        if (marker == null || marker.linkedBlockPos() == null || marker.point() == null) {
            return false;
        }

        RailSegment railSegment = marker.point().railSegment();
        if (railSegment == null) {
            return false;
        }

        if (!level.isLoaded(marker.linkedBlockPos()) || !level.isLoaded(railSegment.startPos()) || !level.isLoaded(railSegment.endPos())) {
            return true;
        }

        if (!ScenarioPlatformMarkerRegistry.isValidSegmentPoint(level, marker.point())) {
            return false;
        }

        return isLinkableBlock(level, marker.linkedBlockPos());
    }

    public record LinkMarker(int markerId, String displayName, BlockPos linkedBlockPos, SegmentPoint point) {}
}
