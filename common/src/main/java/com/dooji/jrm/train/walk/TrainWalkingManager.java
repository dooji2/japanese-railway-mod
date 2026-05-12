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
    private static final Map<Integer, WalkingState> clientStates = new HashMap<>();
    private static final Map<UUID, Float> serverBodyYaws = new HashMap<>();
    private static final Map<Integer, Float> clientBodyYaws = new HashMap<>();

    private TrainWalkingManager() {
    }

    public static TrainCollisionResolver.LocalBody clientLocalBody(Entity entity) {
        return clientLocalBody(entity, 1.0f);
    }

    public static TrainCollisionResolver.LocalBody clientLocalBody(Entity entity, float partialTicks) {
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

    public static void updateClientStateFromPacket(TrainWalkingSyncPayload payload) {
        if (!payload.mounted()) {
            clientStates.remove(payload.playerEntityId());
            clientBodyYaws.remove(payload.playerEntityId());
            return;
        }

        TrainCollisionResolver.LocalBody body = new TrainCollisionResolver.LocalBody(
                new Vec3(payload.localX(), payload.localY(), payload.localZ()),
                payload.width(),
                payload.height()
        );
        WalkingState oldState = clientStates.get(payload.playerEntityId());
        clientStates.put(payload.playerEntityId(), new WalkingState(
                payload.trainEntityId(),
                oldState == null || oldState.trainEntityId() != payload.trainEntityId() ? body : oldState.localBody(),
                body
        ));
    }

    public static void updateClientMovement(Entity passenger, TrainEntity train, Vec3 inputMovement) {
        if (passenger == null || train == null || inputMovement == null || !passenger.level().isClientSide) {
            return;
        }

        WalkingState state = getWalkingState(passenger, train);
        if (state == null) {
            return;
        }

        TrainCollisionResolver.TrainCollisionContext trainCollisionContext = new TrainCollisionResolver.TrainCollisionContext(train, train.getDefinition().collisionArea());
        TrainCollisionResolver.MoveResult moveResult = TrainCollisionResolver.tryMove(state.localBody(), inputMovement, trainCollisionContext);
        if (moveResult.mountState() != TrainCollisionResolver.MountState.STAY_MOUNTED) {
            return;
        }

        clientStates.put(passenger.getId(), new WalkingState(train.getId(), state.localBody(), moveResult.body()));
    }

    public static void reset() {
        clientStates.clear();
        clientBodyYaws.clear();
    }

    public static void reset(Entity entity) {
        if (entity == null) {
            return;
        }

        clientStates.remove(entity.getId());
        clientBodyYaws.remove(entity.getId());
    }

    public static float rotatePassengerWithBodyYaw(Entity passenger, float bodyYawDeg) {
        if (passenger == null) {
            return 0.0f;
        }

        Float previousYawDeg;
        if (passenger.level().isClientSide) {
            previousYawDeg = clientBodyYaws.put(passenger.getId(), bodyYawDeg);
        } else {
            previousYawDeg = serverBodyYaws.put(passenger.getUUID(), bodyYawDeg);
        }
        if (previousYawDeg == null) {
            return 0.0f;
        }

        return Mth.wrapDegrees(bodyYawDeg - previousYawDeg);
    }

    static TrainCollisionResolver.LocalBody syncedClientLocalBody(Entity entity, TrainEntity train, float partialTicks) {
        WalkingState state = getWalkingState(entity, train);
        if (state == null) {
            return null;
        }

        Vec3 previousFeet = state.previousLocalBody().feetPos();
        Vec3 feet = state.localBody().feetPos();
        return state.localBody().withFeetPos(previousFeet.lerp(feet, partialTicks));
    }

    static void clearRotation(Entity entity) {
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

    private static WalkingState getWalkingState(Entity entity, TrainEntity train) {
        if (entity == null || train == null) {
            return null;
        }

        WalkingState state = clientStates.get(entity.getId());
        if (state == null || state.trainEntityId() != train.getId()) {
            return null;
        }

        return state;
    }

    private record WalkingState(int trainEntityId, TrainCollisionResolver.LocalBody previousLocalBody, TrainCollisionResolver.LocalBody localBody) {
    }
}
