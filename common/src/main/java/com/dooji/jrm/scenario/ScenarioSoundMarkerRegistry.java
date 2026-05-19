package com.dooji.jrm.scenario;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioSoundMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_sound_markers";
    private static final Map<ResourceKey<Level>, ScenarioSoundMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<SoundMarker> markers = new ArrayList<>();
    private int nextMarkerId = 1;

    public static ScenarioSoundMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioSoundMarkerRegistry::new, ScenarioSoundMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioSoundMarkerRegistry());
    }

    public void setMarkers(List<SoundMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        nextMarkerId = 1;
        for (SoundMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
        }

        setDirty();
    }

    public SoundMarker addAndReturn(SoundMarker marker) {
        SoundMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean updateMarker(SoundMarker updatedMarker) {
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

    public List<SoundMarker> markers() {
        return List.copyOf(markers);
    }

    public boolean removeInvalidMarkers(Level level) {
        boolean removed = false;
        for (int markerIndex = markers.size() - 1; markerIndex >= 0; markerIndex--) {
            SoundMarker marker = markers.get(markerIndex);
            if (isValidMarker(level, marker)) {
                continue;
            }

            markers.remove(markerIndex);
            removed = true;
        }

        if (removed) {
            setDirty();
        }

        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (SoundMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("DisplayName", marker.displayName());
            markerTag.putLong("SupportBlockPos", marker.supportBlockPos().asLong());
            markerTag.putDouble("PositionX", marker.position().x);
            markerTag.putDouble("PositionY", marker.position().y);
            markerTag.putDouble("PositionZ", marker.position().z);
            markerTag.putDouble("HorizontalRadius", marker.horizontalRadius());
            markerTag.putDouble("VerticalTop", marker.verticalTop());
            markerTag.putDouble("VerticalBottom", marker.verticalBottom());
            markerTag.putString("SoundId", marker.soundId());
            markerTag.putDouble("IntervalSeconds", marker.intervalSeconds());
            markerList.add(markerTag);
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static ScenarioSoundMarkerRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioSoundMarkerRegistry registry = new ScenarioSoundMarkerRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);
        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);
            int markerId = markerTag.getInt("MarkerId");
            String displayName = markerTag.getString("DisplayName");
            BlockPos supportBlockPos = BlockPos.of(markerTag.getLong("SupportBlockPos"));
            Vec3 position = new Vec3(markerTag.getDouble("PositionX"), markerTag.getDouble("PositionY"), markerTag.getDouble("PositionZ"));
            double horizontalRadius = markerTag.getDouble("HorizontalRadius");
            double verticalTop = markerTag.getDouble("VerticalTop");
            double verticalBottom = markerTag.getDouble("VerticalBottom");
            String soundId = markerTag.getString("SoundId");
            double intervalSeconds = markerTag.getDouble("IntervalSeconds");

            SoundMarker normalizedMarker = registry.normalizeMarker(new SoundMarker(
                    markerId,
                    displayName,
                    supportBlockPos,
                    position,
                    horizontalRadius,
                    verticalTop,
                    verticalBottom,
                    soundId,
                    intervalSeconds
            ));
            registry.markers.add(normalizedMarker);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        return registry;
    }

    private SoundMarker normalizeMarker(SoundMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        String trimmedName = marker.displayName() == null ? "" : marker.displayName().trim();
        String displayName = trimmedName.isEmpty() ? ("Sound" + markerId) : trimmedName;
        BlockPos supportBlockPos = marker.supportBlockPos() == null ? BlockPos.ZERO : marker.supportBlockPos();
        Vec3 position = marker.position() == null ? new Vec3(supportBlockPos.getX() + 0.5, supportBlockPos.getY() + 0.5, supportBlockPos.getZ() + 0.5) : marker.position();
        double horizontalRadius = Double.isFinite(marker.horizontalRadius()) ? Math.max(0.0, marker.horizontalRadius()) : 10.0;
        double verticalTop = Double.isFinite(marker.verticalTop()) ? Math.max(0.0, marker.verticalTop()) : 10.0;
        double verticalBottom = Double.isFinite(marker.verticalBottom()) ? Math.max(0.0, marker.verticalBottom()) : 0.0;
        String soundId = marker.soundId() == null ? "" : marker.soundId().trim();
        double intervalSeconds = Double.isFinite(marker.intervalSeconds()) ? Math.max(0.0, marker.intervalSeconds()) : 0.0;
        return new SoundMarker(markerId, displayName, supportBlockPos, position, horizontalRadius, verticalTop, verticalBottom, soundId, intervalSeconds);
    }

    public static boolean isValidMarker(Level level, SoundMarker marker) {
        if (marker == null || marker.supportBlockPos() == null || marker.position() == null) {
            return false;
        }

        if (!Double.isFinite(marker.position().x) || !Double.isFinite(marker.position().y) || !Double.isFinite(marker.position().z)) {
            return false;
        }

        if (!Double.isFinite(marker.horizontalRadius()) || !Double.isFinite(marker.verticalTop()) || !Double.isFinite(marker.verticalBottom()) || !Double.isFinite(marker.intervalSeconds())) {
            return false;
        }

        if (marker.horizontalRadius() < 0.0 || marker.verticalTop() < 0.0 || marker.verticalBottom() < 0.0 || marker.intervalSeconds() < 0.0) {
            return false;
        }

        return level == null || (level.isLoaded(marker.supportBlockPos()) && !level.getBlockState(marker.supportBlockPos()).isAir());
    }

    public record SoundMarker(int markerId, String displayName, BlockPos supportBlockPos, Vec3 position, double horizontalRadius, double verticalTop, double verticalBottom, String soundId, double intervalSeconds) {}
}
