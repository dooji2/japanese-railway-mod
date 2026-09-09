package com.dooji.jrm.train;

import com.dooji.jrm.api.Point;
import com.dooji.jrm.api.Train;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

public final class TrainSnapshotRegistry extends SavedData {
    private static final String dataName = "jrm_train_snapshots";
    private static final Map<ResourceKey<Level>, TrainSnapshotRegistry> clientRegistryByDimension = new HashMap<>();

    private final Map<UUID, Train> trainsById = new LinkedHashMap<>();
    private boolean syncDirty;

    public static TrainSnapshotRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(TrainSnapshotRegistry::new, TrainSnapshotRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new TrainSnapshotRegistry());
    }

    public static Train snapshot(TrainEntity train) {
        if (train == null) {
            return null;
        }

        TrainDefinition definition = train.getDefinition();
        RailAnchor anchor = train.getAnchor();
        RailSegment rail = anchor == null ? null : anchor.railSegment();
        String railKey = "";
        double distanceMeters = 0.0;
        double progress = 0.0;
        Point position = new Point(train.getX(), train.getY(), train.getZ());
        if (rail != null) {
            RailTrace trace = RailTrace.cached(rail);
            distanceMeters = anchor.distanceAlong();
            progress = trace.length() <= 1.0e-9 ? 0.0 : Math.clamp(distanceMeters / trace.length(), 0.0, 1.0);
            railKey = Long.toUnsignedString(RailSegmentIndex.pairKey(rail.startPos(), rail.endPos()));
            Vec3 tracePoint = trace.pointAtDistance(distanceMeters);
            if (tracePoint != null) {
                position = new Point(tracePoint.x, tracePoint.y, tracePoint.z);
            }
        }

        Point direction = train.getRailDirection() == null ? null : new Point(train.getRailDirection().x, train.getRailDirection().y, train.getRailDirection().z);

        return new Train(
                train.getUUID(),
                TrainConsistManager.getConsistId(train),
                train.getTrainType(),
                railKey,
                distanceMeters,
                progress,
                position,
                direction,
                train.getSpeed() * 20.0,
                definition == null ? 0.0 : definition.bodyLength(),
                hasDriverSeat(definition)
        );
    }

    public static void update(TrainEntity train) {
        if (train == null || train.level().isClientSide) {
            return;
        }

        TrainSnapshotRegistry registry = get(train.level());
        Train snapshot = snapshot(train);
        if (snapshot == null || snapshot.id() == null) {
            return;
        }

        Train previous = registry.trainsById.put(snapshot.id(), snapshot);
        if (Objects.equals(previous, snapshot)) {
            return;
        }

        registry.setDirty();
        registry.syncDirty = true;
    }

    public static void remove(Level level, UUID trainId) {
        if (level == null || level.isClientSide || trainId == null) {
            return;
        }

        TrainSnapshotRegistry registry = get(level);
        if (registry.trainsById.remove(trainId) == null) {
            return;
        }

        registry.setDirty();
        registry.syncDirty = true;
    }

    public static void clear() {
        clientRegistryByDimension.clear();
    }

    public boolean isEmpty() {
        return trainsById.isEmpty();
    }

    public List<Train> trains() {
        return trainsById.isEmpty() ? List.of() : List.copyOf(trainsById.values());
    }

    public boolean anyUnloaded(ServerLevel level, Predicate<Train> predicate) {
        for (Train train : trainsById.values()) {
            if (level.getEntity(train.id()) == null && predicate.test(train)) {
                return true;
            }
        }

        return false;
    }

    public Train train(UUID trainId) {
        return trainId == null ? null : trainsById.get(trainId);
    }

    public boolean syncDirty() {
        return syncDirty;
    }

    public void clearSyncDirty() {
        syncDirty = false;
    }

    public void setClientTrains(List<Train> trains) {
        Map<UUID, Train> nextTrainsById = new LinkedHashMap<>();
        if (trains != null) {
            for (Train train : trains) {
                if (train == null || train.id() == null) {
                    continue;
                }

                nextTrainsById.put(train.id(), train);
            }
        }

        if (trainsById.equals(nextTrainsById)) {
            return;
        }

        trainsById.clear();
        trainsById.putAll(nextTrainsById);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag trainList = new ListTag();
        for (Train train : trainsById.values()) {
            if (train == null || train.id() == null) {
                continue;
            }

            CompoundTag trainTag = new CompoundTag();
            trainTag.putUUID("Id", train.id());
            if (train.consistId() != null) {
                trainTag.putUUID("ConsistId", train.consistId());
            }

            trainTag.putString("Type", (train.type() == null ? TrainRegistry.defaultTrainId : train.type()).toString());
            trainTag.putString("RailKey", train.railKey() == null ? "" : train.railKey());
            trainTag.putDouble("DistanceMeters", train.distanceMeters());
            trainTag.putDouble("Progress", train.progress());
            writePoint(trainTag, "Position", train.position());
            writePoint(trainTag, "Direction", train.direction());
            trainTag.putDouble("SpeedMetersPerSecond", train.speedMetersPerSecond());
            trainTag.putDouble("LengthMeters", train.lengthMeters());
            trainTag.putBoolean("Locomotive", train.locomotive());
            trainList.add(trainTag);
        }

        tag.put("Trains", trainList);
        return tag;
    }

    private static TrainSnapshotRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        TrainSnapshotRegistry registry = new TrainSnapshotRegistry();
        ListTag trainList = tag.getList("Trains", Tag.TAG_COMPOUND);
        for (int trainIndex = 0; trainIndex < trainList.size(); trainIndex++) {
            CompoundTag trainTag = trainList.getCompound(trainIndex);
            if (!trainTag.hasUUID("Id")) {
                continue;
            }

            ResourceLocation type = ResourceLocation.tryParse(trainTag.getString("Type"));
            registry.trainsById.put(trainTag.getUUID("Id"), new Train(
                    trainTag.getUUID("Id"),
                    trainTag.hasUUID("ConsistId") ? trainTag.getUUID("ConsistId") : null,
                    type == null ? TrainRegistry.defaultTrainId : type,
                    trainTag.getString("RailKey"),
                    trainTag.getDouble("DistanceMeters"),
                    trainTag.getDouble("Progress"),
                    readPoint(trainTag, "Position"),
                    readPoint(trainTag, "Direction"),
                    trainTag.getDouble("SpeedMetersPerSecond"),
                    trainTag.getDouble("LengthMeters"),
                    trainTag.getBoolean("Locomotive")
            ));
        }

        return registry;
    }

    private static boolean hasDriverSeat(TrainDefinition definition) {
        if (definition == null || definition.seats() == null) {
            return false;
        }

        for (TrainSeatDefinition seat : definition.seats()) {
            if (seat.isDriver()) {
                return true;
            }
        }

        return false;
    }

    private static void writePoint(CompoundTag tag, String key, Point point) {
        if (point == null) {
            return;
        }

        CompoundTag pointTag = new CompoundTag();
        pointTag.putDouble("X", point.x());
        pointTag.putDouble("Y", point.y());
        pointTag.putDouble("Z", point.z());
        tag.put(key, pointTag);
    }

    private static Point readPoint(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_COMPOUND)) {
            return null;
        }

        CompoundTag pointTag = tag.getCompound(key);
        return new Point(pointTag.getDouble("X"), pointTag.getDouble("Y"), pointTag.getDouble("Z"));
    }
}
