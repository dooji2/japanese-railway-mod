package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.TrainWalkingSyncPayload;
import com.dooji.jrm.train.TrainBodyPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TrainWalkingManager {
    private static final Map<UUID, UUID> serverTrains = new HashMap<>();
    private static final Map<Integer, RemoteState> remoteStates = new HashMap<>();
    private static ClientState clientState;
    private static int clientEnterCooldown;

    private TrainWalkingManager() {
    }

    public static TrainEntity clientTrain(Entity player) {
        if (clientState == null || !(player.level().getEntity(clientState.trainEntityId) instanceof TrainEntity train)) {
            return null;
        }

        return train;
    }

    public static TrainCollisionResolver.LocalBody clientBody() {
        return clientState.body;
    }

    public static boolean isClientWalking() {
        return clientState != null;
    }

    public static boolean isClientConfirmed() {
        return clientState.confirmed;
    }

    public static boolean tickClientEnterCooldown() {
        if (clientEnterCooldown <= 0) {
            return true;
        }

        clientEnterCooldown--;
        return false;
    }

    public static void beginClientWalking(TrainEntity train, TrainCollisionResolver.LocalBody body) {
        clientState = new ClientState(train.getId(), body);
    }

    public static boolean tickClientWalking() {
        if (clientState.confirmed) {
            return true;
        }

        if (clientState.pendingTicks >= 40) {
            clientEnterCooldown = 10;
            return false;
        }

        clientState.pendingTicks++;
        return true;
    }

    public static void updateClientStateFromPacket(TrainWalkingSyncPayload payload, Entity localPlayer) {
        if (localPlayer == null || payload.playerEntityId() != localPlayer.getId()) {
            updateRemoteState(payload);
            return;
        }

        if (payload.trainEntityId() < 0) {
            clientState = null;
            clientEnterCooldown = 10;
            return;
        }

        TrainCollisionResolver.LocalBody body = new TrainCollisionResolver.LocalBody(
                new Vec3(payload.localX(), payload.localY(), payload.localZ())
        );

        if (clientState == null || clientState.trainEntityId != payload.trainEntityId()) {
            clientState = new ClientState(payload.trainEntityId(), body);
        } else {
            clientState.body = body;
        }

        clientState.confirmed = true;
        clientState.pendingTicks = 0;
    }

    public static void resetClient() {
        clientState = null;
        remoteStates.clear();
        clientEnterCooldown = 0;
    }

    public static void clearClientState() {
        clientState = null;
    }

    public static boolean claimServerPlayer(UUID playerUuid, UUID trainUuid) {
        UUID currentTrain = serverTrains.putIfAbsent(playerUuid, trainUuid);
        return currentTrain == null || currentTrain.equals(trainUuid);
    }

    public static boolean isServerWalking(UUID playerUuid) {
        return serverTrains.containsKey(playerUuid);
    }

    public static void releaseServerPlayer(UUID playerUuid, UUID trainUuid) {
        serverTrains.remove(playerUuid, trainUuid);
    }

    public static Float clientLastBodyYawDelta(TrainEntity train) {
        if (clientState == null || train == null || clientState.trainEntityId != train.getId()) {
            return null;
        }

        return clientState.bodyYawDelta;
    }

    public static float clientBodyYawDelta(float bodyYaw) {
        Float previousBodyYaw = clientState.bodyYaw;
        clientState.bodyYaw = bodyYaw;
        clientState.bodyYawDelta = previousBodyYaw == null ? 0.0f : Mth.wrapDegrees(bodyYaw - previousBodyYaw);
        return clientState.bodyYawDelta;
    }

    public static Vec3 remoteRenderOffset(Entity entity, float partialTicks) {
        RemoteState state = remoteStates.get(entity.getId());
        if (state == null || entity.isPassenger() || !(entity.level().getEntity(state.trainEntityId) instanceof TrainEntity train)) {
            return null;
        }

        Vec3 localFeet = state.previousFeet.lerp(state.feet, partialTicks);
        Vec3 worldFeet = TrainBodyPose.ofBogieEntityIds(train, partialTicks).localToWorld(localFeet);
        return worldFeet.subtract(entity.getPosition(partialTicks));
    }

    private static void updateRemoteState(TrainWalkingSyncPayload payload) {
        if (payload.trainEntityId() < 0) {
            remoteStates.remove(payload.playerEntityId());
            return;
        }

        Vec3 feet = new Vec3(payload.localX(), payload.localY(), payload.localZ());
        RemoteState previous = remoteStates.get(payload.playerEntityId());
        remoteStates.put(payload.playerEntityId(), new RemoteState(
                payload.trainEntityId(),
                previous == null || previous.trainEntityId != payload.trainEntityId() ? feet : previous.feet,
                feet
        ));
    }

    private static final class ClientState {
        private final int trainEntityId;
        private TrainCollisionResolver.LocalBody body;
        private boolean confirmed;
        private int pendingTicks;
        private Float bodyYaw;
        public float bodyYawDelta = 0;

        private ClientState(int trainEntityId, TrainCollisionResolver.LocalBody body) {
            this.trainEntityId = trainEntityId;
            this.body = body;
        }
    }

    private record RemoteState(int trainEntityId, Vec3 previousFeet, Vec3 feet) {
    }
}
