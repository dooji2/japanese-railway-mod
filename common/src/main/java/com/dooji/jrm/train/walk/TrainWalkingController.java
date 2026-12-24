package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.TrainWalkingSyncPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.TrainDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;

public final class TrainWalkingController {
    static final int inputTimeoutTicks = 5;
    static final double walkSpeed = 0.18;

    private final TrainEntity train;
    private final Map<UUID, PlayerState> states = new HashMap<>();
    private final Map<UUID, TrainCollisionResolver.LocalBody> pendingSavedBodies = new HashMap<>();

    public TrainWalkingController(TrainEntity train) {
        this.train = train;
    }

    public void tickServer() {
        if (train.getDefinition().collisionArea().isEmpty()) {
            clearPlayers();
            return;
        }

        restorePlayers();
        tickPlayers();
    }

    public TrainCollisionResolver.LocalBody findEntryBody(Entity player) {
        if (!inScanArea(player)) {
            return null;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainCollisionResolver.TrainCollisionContext collisionContext = getCollisionContext();
        TrainCollisionResolver.LocalBody body = localBody(player, pose);
        TrainDoorway doorway = TrainCollisionResolver.openDoorwayAtBody(collisionContext, body);
        return doorway == null ? null : findInsideBody(collisionContext, body, doorway);
    }

    public boolean enterPlayer(ServerPlayer player, Vec3 localFeet, float strafe, float forward) {
        if (!canEnter(player) || !inScanArea(player) || !Double.isFinite(localFeet.x) || !Double.isFinite(localFeet.y) || !Double.isFinite(localFeet.z)) {
            return false;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainCollisionResolver.TrainCollisionContext collisionContext = getCollisionContext();
        TrainCollisionResolver.LocalBody requestedBody = new TrainCollisionResolver.LocalBody(localFeet);
        TrainCollisionResolver.LocalBody actualBody = localBody(player, pose);
        TrainDoorway doorway = TrainCollisionResolver.openDoorwayAtBody(collisionContext, actualBody);
        if (doorway == null) {
            return false;
        }

        if (requestedBody.feetPos().distanceToSqr(actualBody.feetPos()) > 16.0) {
            return false;
        }

        TrainCollisionResolver.LocalBody body = findInsideBody(collisionContext, requestedBody, doorway);
        if (body == null || !TrainWalkingManager.claimServerPlayer(player.getUUID(), train.getUUID())) {
            return false;
        }

        PlayerState state = new PlayerState(player.getUUID(), body);
        if (!train.level().tickRateManager().isEntityFrozen(train)) {
            state.queueInput(inputMovement(player.getYRot(), strafe, forward, pose), train.level().getServer().getTickCount());
        }

        states.put(player.getUUID(), state);
        place(player, state, pose);
        stop(player);
        sendBody(player, body);
        return true;
    }

    public Vec3 dismountPlayer(ServerPlayer player) {
        PlayerState state = states.get(player.getUUID());
        if (state == null) {
            return null;
        }

        if (!player.isShiftKeyDown() || shouldClear(player)) {
            removePlayer(player.getUUID(), player);
            return null;
        }

        state.shiftReleased = false;
        state.bodyYaw = null;
        state.inputs.clear();
        return TrainBodyPose.ofBogieEntityIds(train, 1.0f).localToWorld(state.body.feetPos());
    }

    public void queueInput(ServerPlayer player, float localX, float localZ, boolean shiftKeyDown) {
        PlayerState state = states.get(player.getUUID());
        if (state != null && !shouldClear(player) && !player.isPassenger()) {
            if (shiftKeyDown && state.shiftReleased) {
                Vec3 position = TrainBodyPose.ofBogieEntityIds(train, 1.0f).localToWorld(state.body.feetPos());
                removePlayer(player.getUUID(), player);
                player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot());
                return;
            }

            if (!shiftKeyDown) {
                state.shiftReleased = true;
            }

            if (train.level().tickRateManager().isEntityFrozen(train)) {
                state.inputs.clear();
                return;
            }

            state.queueInput(new Vec3(localX, 0.0, localZ), train.level().getServer().getTickCount());
        }
    }

    public int walkingPassengerCount() {
        int count = 0;
        for (UUID playerUuid : states.keySet()) {
            ServerPlayer player = getPlayerEntity(playerUuid);
            if (player != null && !player.isPassenger() && !shouldClear(player)) {
                count++;
            }
        }

        return count;
    }

    public void onRemoved() {
        if (train.level().isClientSide) {
            return;
        }

        clearPlayers();
    }

    private void tickPlayers() {
        if (states.isEmpty()) {
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        for (PlayerState state : List.copyOf(states.values())) {
            ServerPlayer player = getPlayerEntity(state.playerUuid);
            if (player != null && !shouldClear(player) && player.getVehicle() instanceof TrainSeatEntity seat && seat.getTrain() == train) {
                continue;
            }

            if (player == null || shouldClear(player) || player.isPassenger()) {
                removePlayer(state.playerUuid, player);
                continue;
            }

            Vec3 move = pollMove(state);
            TrainCollisionResolver.MoveResult moveResult = TrainCollisionResolver.tryMove(state.body, move, getCollisionContext());
            if (moveResult.doorway() != null) {
                Vec3 exitPos = findExitPosition(player, pose, moveResult.body(), moveResult.doorway());
                removePlayer(player.getUUID(), player);
                player.connection.teleport(exitPos.x, exitPos.y, exitPos.z, player.getYRot(), player.getXRot());
                stop(player);
                continue;
            }

            boolean moved = moveResult.body().feetPos().distanceToSqr(state.body.feetPos()) > 1.0e-8;
            state.body = moveResult.body();
            place(player, state, pose);
            stop(player);
            if (moved) {
                sendBody(player, moveResult.body());
            } else {
                sendBodyToObservers(player, moveResult.body());
            }
        }
    }

    private void restorePlayers() {
        if (pendingSavedBodies.isEmpty()) {
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainCollisionResolver.TrainCollisionContext collisionContext = getCollisionContext();
        for (Map.Entry<UUID, TrainCollisionResolver.LocalBody> entry : List.copyOf(pendingSavedBodies.entrySet())) {
            ServerPlayer player = getPlayerEntity(entry.getKey());
            if (player == null) {
                continue;
            }

            TrainCollisionResolver.LocalBody body = restoreSavedBody(collisionContext, entry.getValue());
            pendingSavedBodies.remove(entry.getKey());
            if (body == null || shouldClear(player) || player.isPassenger() || !TrainWalkingManager.claimServerPlayer(player.getUUID(), train.getUUID())) {
                continue;
            }

            PlayerState state = new PlayerState(player.getUUID(), body);
            states.put(player.getUUID(), state);
            place(player, state, pose);
            stop(player);
            sendBody(player, body);
        }
    }

    private void clearPlayers() {
        for (UUID playerUuid : List.copyOf(states.keySet())) {
            removePlayer(playerUuid, getPlayerEntity(playerUuid));
        }

        pendingSavedBodies.clear();
    }

    private boolean canEnter(ServerPlayer player) {
        return !shouldClear(player)
                && !states.containsKey(player.getUUID())
                && !player.isPassenger();
    }

    private boolean inScanArea(Entity player) {
        TrainDefinition definition = train.getDefinition();
        if (!definition.id().equals(train.getTrainType()) || definition.collisionArea().isEmpty()) {
            return false;
        }

        Vec3 railPosition = train.position().add(0.0, train.getRailHeight(), 0.0);
        double horizontalRadius = Math.hypot(definition.bodyLength() * 0.5, definition.bodyWidth() * 0.5) + 2.0;
        return new AABB(
                railPosition.x - horizontalRadius,
                railPosition.y - 2.0,
                railPosition.z - horizontalRadius,
                railPosition.x + horizontalRadius,
                railPosition.y + definition.bodyHeight() + 2.0,
                railPosition.z + horizontalRadius
        ).intersects(player.getBoundingBox());
    }

    private void removePlayer(UUID playerUuid, ServerPlayer player) {
        states.remove(playerUuid);
        pendingSavedBodies.remove(playerUuid);
        TrainWalkingManager.releaseServerPlayer(playerUuid, train.getUUID());

        if (player != null) {
            stop(player);
            sendClear(player);
        }
    }

    private ServerPlayer getPlayerEntity(UUID playerUuid) {
        ServerLevel level = (ServerLevel) train.level();
        return level.getServer().getPlayerList().getPlayer(playerUuid);
    }

    TrainCollisionResolver.TrainCollisionContext getCollisionContext() {
        return new TrainCollisionResolver.TrainCollisionContext(train, train.getDefinition().collisionArea());
    }

    private TrainCollisionResolver.LocalBody findInsideBody(TrainCollisionResolver.TrainCollisionContext collisionContext, TrainCollisionResolver.LocalBody body, TrainDoorway doorway) {
        TrainCollisionResolver.LocalBody floorBody = putOnFloor(collisionContext, body);
        if (floorBody != null) {
            return floorBody;
        }

        TrainCollisionResolver.LocalBody doorBody = putInDoor(body, doorway);
        TrainCollisionResolver.LocalBody doorFloorBody = putOnFloor(collisionContext, doorBody);
        if (doorFloorBody != null) {
            return doorFloorBody;
        }

        TrainCollisionResolver.LocalBody left = tryInside(collisionContext, doorBody, -1.0);
        TrainCollisionResolver.LocalBody right = tryInside(collisionContext, doorBody, 1.0);
        TrainCollisionResolver.LocalBody best = closer(doorBody, left, right);
        return best == null ? null : putOnFloor(collisionContext, best);
    }

    private TrainCollisionResolver.LocalBody putOnFloor(TrainCollisionResolver.TrainCollisionContext collisionContext, TrainCollisionResolver.LocalBody body) {
        TrainCollisionResolver.Collision collision = TrainCollisionResolver.findCollisionSurface(collisionContext, body, body.feetPos().y, null);
        return collision == null ? null : body.withFeetY(collision.y());
    }

    private TrainCollisionResolver.LocalBody tryInside(TrainCollisionResolver.TrainCollisionContext collisionContext, TrainCollisionResolver.LocalBody body, double directionX) {
        Vec3 direction = new Vec3(directionX, 0.0, 0.0);
        for (int i = 1; i <= 8; i++) {
            TrainCollisionResolver.LocalBody candidate = body.withFeetPos(body.feetPos().add(direction.scale(0.2 * i)));
            TrainCollisionResolver.Collision collision = TrainCollisionResolver.findCollisionSurface(collisionContext, candidate, candidate.feetPos().y, null);
            if (collision != null) {
                return candidate.withFeetY(collision.y());
            }
        }

        return null;
    }

    private TrainCollisionResolver.LocalBody closer(TrainCollisionResolver.LocalBody reference, TrainCollisionResolver.LocalBody first, TrainCollisionResolver.LocalBody second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }

        return first.feetPos().distanceToSqr(reference.feetPos()) <= second.feetPos().distanceToSqr(reference.feetPos()) ? first : second;
    }

    private TrainCollisionResolver.LocalBody putInDoor(TrainCollisionResolver.LocalBody body, TrainDoorway doorway) {
        TrainCollisionBox doorwayBox = doorway.asBox();
        double radius = TrainCollisionResolver.playerBodyWidth * 0.5;
        double minX = doorwayBox.min().x + radius;
        double maxX = doorwayBox.max().x - radius;
        double minZ = doorwayBox.min().z + radius;
        double maxZ = doorwayBox.max().z - radius;
        double x = clampOrCenter(body.feetPos().x, minX, maxX, doorwayBox.min().x, doorwayBox.max().x);
        double z = clampOrCenter(body.feetPos().z, minZ, maxZ, doorwayBox.min().z, doorwayBox.max().z);
        double inwardDirectionX = -doorOutX(doorway);
        double biasedX = clampOrCenter(x + inwardDirectionX * 0.12, minX, maxX, doorwayBox.min().x, doorwayBox.max().x);
        return body.withFeetPos(new Vec3(biasedX, body.feetPos().y, z));
    }

    private double clampOrCenter(double value, double min, double max, double fallbackMin, double fallbackMax) {
        if (min > max) {
            return (fallbackMin + fallbackMax) * 0.5;
        }

        return Math.max(min, Math.min(max, value));
    }

    private TrainCollisionResolver.LocalBody localBody(Entity player, TrainBodyPose pose) {
        return new TrainCollisionResolver.LocalBody(pose.worldToLocal(player.position()));
    }

    public void readSavedStates(CompoundTag tag) {
        pendingSavedBodies.clear();
        if (!tag.contains("WalkingPlayers", Tag.TAG_LIST)) {
            return;
        }

        ListTag savedPlayers = tag.getList("WalkingPlayers", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedPlayers.size(); i++) {
            CompoundTag playerTag = savedPlayers.getCompound(i);
            if (!playerTag.hasUUID("Player")) {
                continue;
            }

            UUID playerUuid = playerTag.getUUID("Player");
            pendingSavedBodies.put(playerUuid, new TrainCollisionResolver.LocalBody(
                    new Vec3(playerTag.getDouble("LocalX"), playerTag.getDouble("LocalY"), playerTag.getDouble("LocalZ"))
            ));
        }
    }

    public void writeSavedStates(CompoundTag tag) {
        if (states.isEmpty() && pendingSavedBodies.isEmpty()) {
            return;
        }

        Map<UUID, TrainCollisionResolver.LocalBody> savedBodies = new HashMap<>(pendingSavedBodies);
        for (PlayerState state : states.values()) {
            savedBodies.put(state.playerUuid, state.body);
        }

        ListTag savedPlayers = new ListTag();
        for (Map.Entry<UUID, TrainCollisionResolver.LocalBody> entry : savedBodies.entrySet()) {
            CompoundTag playerTag = new CompoundTag();
            playerTag.putUUID("Player", entry.getKey());
            Vec3 feetPos = entry.getValue().feetPos();
            playerTag.putDouble("LocalX", feetPos.x);
            playerTag.putDouble("LocalY", feetPos.y);
            playerTag.putDouble("LocalZ", feetPos.z);
            savedPlayers.add(playerTag);
        }

        tag.put("WalkingPlayers", savedPlayers);
    }

    private Vec3 pollMove(PlayerState state) {
        int tick = train.level().getServer().getTickCount();
        while (!state.inputs.isEmpty() && tick - state.inputs.peek().tick() > inputTimeoutTicks) {
            state.inputs.remove();
        }

        return state.inputs.isEmpty() ? Vec3.ZERO : state.inputs.remove().movement();
    }

    public static Vec3 inputMovement(float yawDegrees, float strafe, float forward, TrainBodyPose pose) {
        strafe = Float.isFinite(strafe) ? Mth.clamp(strafe, -1.0f, 1.0f) : 0.0f;
        forward = Float.isFinite(forward) ? Mth.clamp(forward, -1.0f, 1.0f) : 0.0f;
        float length = Mth.sqrt(strafe * strafe + forward * forward);
        if (length > 1.0f) {
            strafe /= length;
            forward /= length;
        }

        if (Math.abs(strafe) < 1.0e-4 && Math.abs(forward) < 1.0e-4) {
            return Vec3.ZERO;
        }

        double yaw = yawDegrees * Math.PI / 180.0;
        Vec3 forwardWorld = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 rightWorld = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
        Vec3 worldDelta = forwardWorld.scale(forward).add(rightWorld.scale(strafe)).scale(walkSpeed);
        Vec3 localDelta = pose.worldDirectionToLocal(worldDelta);
        Vec3 horizontalLocalDelta = new Vec3(localDelta.x, 0.0, localDelta.z);
        double targetLength = worldDelta.horizontalDistance();
        double localLength = horizontalLocalDelta.length();
        if (targetLength > 1.0e-8 && localLength > 1.0e-8) {
            horizontalLocalDelta = horizontalLocalDelta.scale(targetLength / localLength);
        }

        return horizontalLocalDelta;
    }

    private TrainCollisionResolver.LocalBody restoreSavedBody(TrainCollisionResolver.TrainCollisionContext collisionContext, TrainCollisionResolver.LocalBody body) {
        TrainDoorway doorway = TrainCollisionResolver.openDoorwayAtBody(collisionContext, body);
        if (doorway == null) {
            AABB bodyBounds = body.bounds();
            for (TrainDoorway candidate : collisionContext.doorways()) {
                if (bodyBounds.intersects(candidate.asBox().bounds())) {
                    doorway = candidate;
                    break;
                }
            }
        }

        return doorway == null ? putOnFloor(collisionContext, body) : findInsideBody(collisionContext, body, doorway);
    }

    private boolean shouldClear(ServerPlayer player) {
        return player.isRemoved() || !player.isAlive() || player.isSpectator() || player.level() != train.level();
    }

    private void place(ServerPlayer player, PlayerState state, TrainBodyPose pose) {
        Vec3 worldFeet = pose.localToWorld(state.body.feetPos());
        player.moveTo(worldFeet.x, worldFeet.y, worldFeet.z, player.getYRot(), player.getXRot());
        player.connection.resetPosition();

        float yawDelta = state.bodyYawDelta(pose.bodyYawDegrees());
        if (Math.abs(yawDelta) > 1.0e-5F) {
            player.setYRot(player.getYRot() + yawDelta);
            player.setYHeadRot(player.getYHeadRot() + yawDelta);
            player.setYBodyRot(player.yBodyRot + yawDelta);
        }
    }

    private Vec3 findExitPosition(ServerPlayer player, TrainBodyPose pose, TrainCollisionResolver.LocalBody localBody, TrainDoorway doorway) {
        TrainCollisionResolver.LocalBody exitBody = stepOut(localBody, doorway);
        double outwardDirectionX = doorOutX(doorway);
        Vec3 best = null;
        double bestY = -Double.MAX_VALUE;
        for (int step = 0; step <= 8; step++) {
            TrainCollisionResolver.LocalBody candidate = exitBody.withFeetPos(exitBody.feetPos().add(outwardDirectionX * 0.15 * step, 0.0, 0.0));
            Vec3 worldFeet = snapToWorldFloor(player, pose.localToWorld(candidate.feetPos()));
            if (canStand(player, worldFeet)) {
                return worldFeet;
            }

            if (best == null || worldFeet.y > bestY + 1.0e-6) {
                best = worldFeet;
                bestY = worldFeet.y;
            }
        }

        return best;
    }

    private TrainCollisionResolver.LocalBody stepOut(TrainCollisionResolver.LocalBody body, TrainDoorway doorway) {
        TrainCollisionBox doorwayBox = doorway.asBox();
        double radius = TrainCollisionResolver.playerBodyWidth * 0.5;
        double outwardDirectionX = doorOutX(doorway);
        double minimumExteriorX = outwardDirectionX < 0.0
                ? doorwayBox.min().x - radius - 0.05
                : doorwayBox.max().x + radius + 0.05;
        double exteriorX = outwardDirectionX < 0.0
                ? Math.min(body.feetPos().x, minimumExteriorX)
                : Math.max(body.feetPos().x, minimumExteriorX);
        return body.withFeetPos(new Vec3(exteriorX, body.feetPos().y, body.feetPos().z));
    }

    private double doorOutX(TrainDoorway doorway) {
        TrainCollisionBox doorwayBox = doorway.asBox();
        double centerX = (doorwayBox.min().x + doorwayBox.max().x) * 0.5;
        return centerX < 0.0 ? -1.0 : 1.0;
    }

    private Vec3 snapToWorldFloor(ServerPlayer player, Vec3 candidateFeet) {
        double radius = TrainCollisionResolver.playerBodyWidth * 0.5;
        double bestFreeY = Double.NaN;
        for (double y = candidateFeet.y + 1.5; y >= candidateFeet.y - 4.0; y -= 0.03125) {
            AABB box = new AABB(
                    candidateFeet.x - radius,
                    y,
                    candidateFeet.z - radius,
                    candidateFeet.x + radius,
                    y + TrainCollisionResolver.playerBodyHeight,
                    candidateFeet.z + radius
            );
            if (!player.level().noCollision(player, box)) {
                continue;
            }

            bestFreeY = y;
            if (!player.level().noCollision(player, box.move(0.0, -0.03125, 0.0))) {
                return new Vec3(candidateFeet.x, y, candidateFeet.z);
            }
        }

        return Double.isFinite(bestFreeY) ? new Vec3(candidateFeet.x, bestFreeY, candidateFeet.z) : candidateFeet;
    }

    private boolean canStand(ServerPlayer player, Vec3 worldFeet) {
        double radius = TrainCollisionResolver.playerBodyWidth * 0.5;
        AABB box = new AABB(
                worldFeet.x - radius,
                worldFeet.y,
                worldFeet.z - radius,
                worldFeet.x + radius,
                worldFeet.y + TrainCollisionResolver.playerBodyHeight,
                worldFeet.z + radius
        );
        return player.level().noCollision(player, box)
                && !player.level().noCollision(player, box.move(0.0, -0.03125, 0.0));
    }

    private void stop(ServerPlayer player) {
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0f;
    }

    private void sendBody(ServerPlayer player, TrainCollisionResolver.LocalBody body) {
        Vec3 feetPos = body.feetPos();
        Services.PLATFORM.sendToPlayer(player, new TrainWalkingSyncPayload(
                player.getId(),
                train.getId(),
                feetPos.x,
                feetPos.y,
                feetPos.z
        ));
        sendBodyToObservers(player, body);
    }

    private void sendBodyToObservers(ServerPlayer player, TrainCollisionResolver.LocalBody body) {
        Vec3 feetPos = body.feetPos();
        Services.PLATFORM.sendToPlayersTrackingEntity(player, new TrainWalkingSyncPayload(
                player.getId(),
                train.getId(),
                feetPos.x,
                feetPos.y,
                feetPos.z
        ));
    }

    private void sendClear(ServerPlayer player) {
        TrainWalkingSyncPayload payload = TrainWalkingSyncPayload.clear(player.getId());
        Services.PLATFORM.sendToPlayer(player, payload);
        Services.PLATFORM.sendToPlayersTrackingEntity(player, payload);
    }

    private record Input(Vec3 movement, int tick) {}

    private static final class PlayerState {
        private final UUID playerUuid;
        private TrainCollisionResolver.LocalBody body;
        private final Queue<Input> inputs = new ArrayDeque<>();
        private boolean shiftReleased;
        private Float bodyYaw;

        private PlayerState(UUID playerUuid, TrainCollisionResolver.LocalBody body) {
            this.playerUuid = playerUuid;
            this.body = body;
        }

        private void queueInput(Vec3 movement, int inputTick) {
            double length = movement.length();
            if (!Double.isFinite(length) || length <= 0.0) {
                return;
            }

            if (inputs.size() >= inputTimeoutTicks) {
                inputs.remove();
            }

            inputs.add(new Input(length > walkSpeed ? movement.scale(walkSpeed / length) : movement, inputTick));
        }

        private float bodyYawDelta(float nextBodyYaw) {
            Float previousBodyYaw = bodyYaw;
            bodyYaw = nextBodyYaw;
            return previousBodyYaw == null ? 0.0f : Mth.wrapDegrees(nextBodyYaw - previousBodyYaw);
        }
    }
}
