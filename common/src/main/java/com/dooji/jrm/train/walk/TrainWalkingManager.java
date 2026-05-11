package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.TrainWalkingSyncPayload;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class TrainWalkingManager {
    private static final Map<Integer, ClientState> clientStates = new HashMap<>();
    private static final Map<UUID, Float> serverBodyYaws = new HashMap<>();
    private static final Map<Integer, Float> clientBodyYaws = new HashMap<>();

    private TrainWalkingManager() {
    }

    public static TrainWalkingResolver.LocalBody clientLocalBody(Entity entity) {
        return clientLocalBody(entity, 1.0f);
    }

    public static TrainWalkingResolver.LocalBody clientLocalBody(Entity entity, float partialTicks) {
        if (entity == null || !(entity.getVehicle() instanceof TrainEntity train)) {
            return null;
        }

        return train.walking().localBodyForPassenger(entity, partialTicks);
    }

    public static boolean isClientWalking(Entity entity) {
        return entity != null
                && entity.getVehicle() instanceof TrainEntity train
                && train.walking().isWalkingPassenger(entity);
    }

    public static void applyClientSync(TrainWalkingSyncPayload payload) {
        if (payload == null) {
            return;
        }

        if (!payload.attached()) {
            clientStates.remove(payload.playerEntityId());
            clientBodyYaws.remove(payload.playerEntityId());
            return;
        }

        TrainWalkingResolver.LocalBody body = new TrainWalkingResolver.LocalBody(
                new Vec3(payload.localX(), payload.localY(), payload.localZ()),
                payload.width(),
                payload.height()
        );
        ClientState previous = clientStates.get(payload.playerEntityId());
        clientStates.put(payload.playerEntityId(), new ClientState(
                payload.trainEntityId(),
                previous == null || previous.trainEntityId() != payload.trainEntityId() ? body : previous.localBody(),
                body
        ));
    }

    public static void predictClient(Entity passenger, TrainEntity train, Vec3 attemptedLocalDelta) {
        if (passenger == null || train == null || attemptedLocalDelta == null || !passenger.level().isClientSide) {
            return;
        }

        ClientState state = syncedClientState(passenger, train);
        if (state == null) {
            return;
        }

        TrainWalkingResolver.Space space = new TrainWalkingResolver.Space(train, train.getDefinition().walkable());
        TrainWalkingResolver.Result result = TrainWalkingResolver.resolve(state.localBody(), attemptedLocalDelta, space);
        if (result.decision() != TrainWalkingResolver.Decision.STAY_ATTACHED) {
            return;
        }

        clientStates.put(passenger.getId(), new ClientState(train.getId(), state.localBody(), result.body()));
    }

    public static void clearClientState() {
        clientStates.clear();
        clientBodyYaws.clear();
    }

    public static void clearClientState(Entity entity) {
        if (entity == null) {
            return;
        }

        clientStates.remove(entity.getId());
        clientBodyYaws.remove(entity.getId());
    }

    public static float rotatePassengerWithBodyYaw(Entity passenger, float bodyYawDegrees) {
        if (passenger == null) {
            return 0.0f;
        }

        Float previous;
        if (passenger.level().isClientSide) {
            previous = clientBodyYaws.put(passenger.getId(), bodyYawDegrees);
        } else {
            previous = serverBodyYaws.put(passenger.getUUID(), bodyYawDegrees);
        }
        if (previous == null) {
            return 0.0f;
        }

        return Mth.wrapDegrees(bodyYawDegrees - previous);
    }

    static TrainWalkingResolver.LocalBody syncedClientLocalBody(Entity entity, TrainEntity train, float partialTicks) {
        ClientState state = syncedClientState(entity, train);
        if (state == null) {
            return null;
        }

        Vec3 previousFeet = state.previousLocalBody().feet();
        Vec3 feet = state.localBody().feet();
        return state.localBody().withFeet(previousFeet.lerp(feet, partialTicks));
    }

    static void clearRotationState(Entity entity) {
        if (entity == null) {
            return;
        }

        if (entity.level() != null && entity.level().isClientSide) {
            clientBodyYaws.remove(entity.getId());
            return;
        }

        serverBodyYaws.remove(entity.getUUID());
    }

    static void clearServerRotationState(UUID playerUuid) {
        if (playerUuid != null) {
            serverBodyYaws.remove(playerUuid);
        }
    }

    private static ClientState syncedClientState(Entity entity, TrainEntity train) {
        if (entity == null || train == null) {
            return null;
        }

        ClientState state = clientStates.get(entity.getId());
        if (state == null || state.trainEntityId() != train.getId()) {
            return null;
        }

        return state;
    }

    private record ClientState(int trainEntityId, TrainWalkingResolver.LocalBody previousLocalBody, TrainWalkingResolver.LocalBody localBody) {
    }
}
