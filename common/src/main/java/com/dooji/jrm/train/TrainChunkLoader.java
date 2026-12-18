package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ForcedChunksSavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TrainChunkLoader {
    private static final Map<ResourceKey<Level>, DimensionState> stateByDimension = new HashMap<>();

    private TrainChunkLoader() {
    }

    public static void update(TrainEntity train) {
        ServerLevel level = (ServerLevel) train.level();
        updateTrainChunks(level, train.getUUID(), desiredChunks(level, train));
    }

    public static void clear(TrainEntity train) {
        ServerLevel level = (ServerLevel) train.level();
        updateTrainChunks(level, train.getUUID(), Set.of());
    }

    private static Set<Long> desiredChunks(ServerLevel level, TrainEntity train) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        TrainEntity lead = consist != null ? consist.lead() : null;
        if (lead != null && !lead.isRemoved() && level.isPositionEntityTicking(lead.blockPosition()) && shouldForceMovement(lead)) {
            if (lead != train) {
                return Set.of();
            }

            Set<Long> chunks = new HashSet<>();
            for (TrainConsist.CarState car : consist.mutableCars()) {
                addChunks(car.train(), chunks);
            }

            return chunks;
        }

        if (!shouldForce(train)) {
            return Set.of();
        }

        Set<Long> chunks = new HashSet<>();
        addChunks(train, chunks);
        return chunks;
    }

    private static void addChunks(TrainEntity train, Set<Long> chunks) {
        int minChunkX = chunkX(train);
        int maxChunkX = minChunkX;
        int minChunkZ = chunkZ(train);
        int maxChunkZ = minChunkZ;

        TrainBogieEntity frontBogie = train.findBogie(train.getFrontBogieUuid());
        if (frontBogie != null) {
            minChunkX = Math.min(minChunkX, chunkX(frontBogie));
            maxChunkX = Math.max(maxChunkX, chunkX(frontBogie));
            minChunkZ = Math.min(minChunkZ, chunkZ(frontBogie));
            maxChunkZ = Math.max(maxChunkZ, chunkZ(frontBogie));
        }

        TrainBogieEntity rearBogie = train.findBogie(train.getRearBogieUuid());
        if (rearBogie != null) {
            minChunkX = Math.min(minChunkX, chunkX(rearBogie));
            maxChunkX = Math.max(maxChunkX, chunkX(rearBogie));
            minChunkZ = Math.min(minChunkZ, chunkZ(rearBogie));
            maxChunkZ = Math.max(maxChunkZ, chunkZ(rearBogie));
        }

        for (int chunkX = minChunkX - 1; chunkX <= maxChunkX + 1; chunkX++) {
            for (int chunkZ = minChunkZ - 1; chunkZ <= maxChunkZ + 1; chunkZ++) {
                chunks.add(ChunkPos.asLong(chunkX, chunkZ));
            }
        }
    }

    private static boolean shouldForce(TrainEntity train) {
        TrainControlState control = train.control();
        return shouldForceMovement(train)
                || doorAnimating(control.getDoorLeftProgress(), control.isDoorLeftTargetOpen())
                || doorAnimating(control.getDoorRightProgress(), control.isDoorRightTargetOpen());
    }

    private static boolean shouldForceMovement(TrainEntity train) {
        UUID consistId = TrainConsistManager.getConsistId(train);
        return Math.abs(train.getSpeed()) > 1.0e-4
                || train.control().getThrottleNotch() != 0
                || consistId != null && ScenarioTrainAiController.isRunning(train.level(), consistId);
    }

    private static boolean doorAnimating(float progress, boolean targetOpen) {
        return targetOpen ? progress < 0.999f : progress > 0.001f;
    }

    private static int chunkX(Entity entity) {
        return new ChunkPos(entity.blockPosition()).x;
    }

    private static int chunkZ(Entity entity) {
        return new ChunkPos(entity.blockPosition()).z;
    }

    private static void updateTrainChunks(ServerLevel level, UUID trainId, Set<Long> desiredChunks) {
        DimensionState dimensionState = stateByDimension.computeIfAbsent(level.dimension(), ignored -> new DimensionState());
        Set<Long> previousChunks = dimensionState.chunksByTrain.get(trainId);
        Set<Long> nextChunks = desiredChunks.isEmpty() ? Set.of() : Set.copyOf(desiredChunks);

        if (previousChunks != null) {
            for (Long chunkKey : previousChunks) {
                if (!nextChunks.contains(chunkKey)) {
                    decrementChunk(level, dimensionState, chunkKey.longValue());
                }
            }
        }

        for (Long chunkKey : nextChunks) {
            if (previousChunks == null || !previousChunks.contains(chunkKey)) {
                incrementChunk(level, dimensionState, chunkKey.longValue());
            }
        }

        if (nextChunks.isEmpty()) {
            dimensionState.chunksByTrain.remove(trainId);
        } else {
            dimensionState.chunksByTrain.put(trainId, nextChunks);
        }

        if (dimensionState.chunksByTrain.isEmpty() && dimensionState.countByChunk.isEmpty()) {
            stateByDimension.remove(level.dimension());
        }
    }

    private static void incrementChunk(ServerLevel level, DimensionState dimensionState, long chunkKey) {
        Integer count = dimensionState.countByChunk.get(chunkKey);
        if (count == null) {
            setChunkForced(level, chunkKey, true);
            dimensionState.countByChunk.put(chunkKey, 1);
            return;
        }

        dimensionState.countByChunk.put(chunkKey, count + 1);
    }

    private static void decrementChunk(ServerLevel level, DimensionState dimensionState, long chunkKey) {
        int count = dimensionState.countByChunk.get(chunkKey);

        if (count <= 1) {
            dimensionState.countByChunk.remove(chunkKey);
            setChunkForced(level, chunkKey, false);
            return;
        }

        dimensionState.countByChunk.put(chunkKey, count - 1);
    }

    private static void setChunkForced(ServerLevel level, long chunkKey, boolean forced) {
        ForcedChunksSavedData data = level.getDataStorage().computeIfAbsent(ForcedChunksSavedData.factory(), "chunks");
        if (forced ? data.getChunks().add(chunkKey) : data.getChunks().remove(chunkKey)) {
            data.setDirty();
            level.getChunkSource().updateChunkForced(new ChunkPos(chunkKey), forced);
        }
    }

    private static final class DimensionState {
        private final Map<UUID, Set<Long>> chunksByTrain = new HashMap<>();
        private final Map<Long, Integer> countByChunk = new HashMap<>();
    }
}
