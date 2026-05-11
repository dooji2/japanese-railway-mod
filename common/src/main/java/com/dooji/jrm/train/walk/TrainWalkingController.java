package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.TrainWalkingSyncPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.train.TrainBodyPose;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TrainWalkingController {
    private static final double riderBodyWidth = 0.6;
    private static final double riderBodyHeight = 1.8;
    private static final Map<UUID, Long> attachCooldowns = new HashMap<>();

    private final TrainEntity train;
    private final Map<UUID, PlayerState> states = new HashMap<>();

    public TrainWalkingController(TrainEntity train) {
        this.train = train;
    }

    public void tickServer() {
        if (train.level().isClientSide) {
            return;
        }

        if (train.getDefinition().walkable().isEmpty()) {
            detachAllPassengers();
            return;
        }

        tickPlayers();
        attachPlayers();
    }

    public boolean canAddPassenger(Entity passenger) {
        if (passenger == null) {
            return false;
        }

        if (train.level().isClientSide) {
            return isWalkingPassenger(passenger);
        }

        return states.containsKey(passenger.getUUID());
    }

    public boolean isWalkingPassenger(Entity passenger) {
        if (passenger == null || passenger.getVehicle() != train) {
            return false;
        }

        if (train.level().isClientSide) {
            return localBodyForPassenger(passenger) != null;
        }

        return states.containsKey(passenger.getUUID());
    }

    public TrainWalkingResolver.LocalBody localBodyForPassenger(Entity passenger) {
        return localBodyForPassenger(passenger, 1.0f);
    }

    public TrainWalkingResolver.LocalBody localBodyForPassenger(Entity passenger, float partialTicks) {
        if (passenger == null) {
            return null;
        }

        if (!train.level().isClientSide) {
            PlayerState state = states.get(passenger.getUUID());
            return state == null ? null : state.body();
        }

        if (passenger.getVehicle() != train) {
            return null;
        }

        TrainWalkingResolver.LocalBody synced = TrainWalkingManager.syncedClientLocalBody(passenger, train, partialTicks);
        if (synced != null) {
            return synced;
        }

        return findClientBody(passenger);
    }

    public void onPassengerRemoved(Entity passenger) {
        if (passenger == null) {
            return;
        }

        if (train.level().isClientSide) {
            TrainWalkingManager.clearRotationState(passenger);
            return;
        }

        if (!(passenger instanceof ServerPlayer serverPlayer)) {
            states.remove(passenger.getUUID());
            return;
        }

        removePlayer(serverPlayer.getUUID(), serverPlayer, true, true);
    }

    public void onRemoved() {
        if (train.level() == null) {
            return;
        }

        if (train.level().isClientSide) {
            for (Entity passenger : train.getPassengers()) {
                TrainWalkingManager.clearRotationState(passenger);
            }
            return;
        }

        List<UUID> playerUuids = List.copyOf(states.keySet());
        for (UUID playerUuid : playerUuids) {
            ServerPlayer player = player(playerUuid);
            if (player != null && player.getVehicle() == train) {
                player.stopRiding();
            } else {
                removePlayer(playerUuid, player, false, player != null);
            }
        }
    }

    private void tickPlayers() {
        if (states.isEmpty()) {
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        List<PlayerState> snapshot = List.copyOf(states.values());
        for (PlayerState state : snapshot) {
            if (states.get(state.playerUuid()) != state) {
                continue;
            }

            ServerPlayer player = player(state.playerUuid());
            if (player == null || shouldClear(player)) {
                removePlayer(state.playerUuid(), player, false, false);
                continue;
            }

            if (player.getVehicle() instanceof TrainSeatEntity) {
                removePlayer(player.getUUID(), player, true, true);
                continue;
            }

            if (player.getVehicle() != train) {
                removePlayer(player.getUUID(), player, true, true);
                continue;
            }

            if (state.consumeMountTick()) {
                place(player, pose.localToWorld(state.body().feet()));
                stop(player);
                sendBody(player, state.body());
                continue;
            }

            Vec3 move = getMove(player, pose);
            TrainWalkingResolver.Result result = TrainWalkingResolver.resolve(state.body(), move, space());
            if (result.decision() == TrainWalkingResolver.Decision.DETACH) {
                Vec3 exitFeet = findExitFeet(player, pose, result.body(), result.doorway());
                player.stopRiding();
                place(player, exitFeet);
                stop(player);
                continue;
            }

            boolean moved = result.body().feet().distanceToSqr(state.body().feet()) > 1.0e-8;
            stop(player);
            state.setBody(result.body());
            if (moved) {
                sendBody(player, result.body());
            }
        }
    }

    private void attachPlayers() {
        if (!(train.level() instanceof ServerLevel level)) {
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainWalkingResolver.Space space = space();
        AABB search = train.getBoundingBox().inflate(2.0);
        List<ServerPlayer> candidates = level.getEntitiesOfClass(ServerPlayer.class, search, this::canAttach);
        for (ServerPlayer player : candidates) {
            TrainWalkingResolver.LocalBody body = localBody(player, pose);
            TrainWalkableDoorway doorway = findDoor(space, body);
            if (doorway == null) {
                continue;
            }

            TrainWalkingResolver.LocalBody insideBody = findInsideBody(space, body, doorway);
            if (insideBody == null) {
                continue;
            }

            PlayerState state = new PlayerState(player.getUUID(), insideBody);
            states.put(player.getUUID(), state);
            Vec3 worldFeet = pose.localToWorld(insideBody.feet());
            if (!player.startRiding(train)) {
                states.remove(player.getUUID());
                continue;
            }

            place(player, worldFeet);
            stop(player);
            sendBody(player, insideBody);
        }
    }

    private void detachAllPassengers() {
        List<UUID> playerUuids = List.copyOf(states.keySet());
        for (UUID playerUuid : playerUuids) {
            ServerPlayer player = player(playerUuid);
            if (player != null && player.getVehicle() == train) {
                player.stopRiding();
            } else {
                removePlayer(playerUuid, player, false, player != null);
            }
        }
    }

    private boolean canAttach(ServerPlayer player) {
        return player != null
                && !shouldClear(player)
                && !hasAttachCooldown(player)
                && !states.containsKey(player.getUUID())
                && !player.isPassenger()
                && !player.isSpectator();
    }

    private void removePlayer(UUID playerUuid, ServerPlayer player, boolean startCooldown, boolean clearSync) {
        if (playerUuid == null) {
            return;
        }

        PlayerState removed = states.remove(playerUuid);
        if (removed == null) {
            return;
        }

        TrainWalkingManager.clearServerRotationState(playerUuid);
        if (startCooldown) {
            startAttachCooldown(playerUuid);
        }

        if (player != null) {
            stop(player);
            if (clearSync) {
                sendClear(player);
            }
        }
    }

    private ServerPlayer player(UUID playerUuid) {
        if (!(train.level() instanceof ServerLevel level) || playerUuid == null) {
            return null;
        }

        return level.getServer().getPlayerList().getPlayer(playerUuid);
    }

    private boolean hasAttachCooldown(ServerPlayer player) {
        Long expiryTick = attachCooldowns.get(player.getUUID());
        if (expiryTick == null) {
            return false;
        }

        long currentTick = train.level().getGameTime();
        if (expiryTick <= currentTick) {
            attachCooldowns.remove(player.getUUID());
            return false;
        }

        return true;
    }

    private void startAttachCooldown(UUID playerUuid) {
        attachCooldowns.put(playerUuid, train.level().getGameTime() + 10L);
    }

    private TrainWalkingResolver.LocalBody findClientBody(Entity passenger) {
        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainWalkingResolver.Space space = space();
        Vec3 currentWorldFeet = passenger.position();
        Vec3 previousWorldFeet = new Vec3(passenger.xo, passenger.yo, passenger.zo);
        boolean movedLastTick = previousWorldFeet.distanceToSqr(currentWorldFeet) > 1.0e-8;

        TrainWalkingResolver.LocalBody previousBody = localBody(passenger, pose, previousWorldFeet);
        TrainWalkingResolver.LocalBody currentBody = movedLastTick ? localBody(passenger, pose, currentWorldFeet) : previousBody;

        TrainWalkingResolver.LocalBody body = findDoorBody(space, previousBody);
        if (body != null) {
            return body;
        }

        if (movedLastTick) {
            body = findDoorBody(space, currentBody);
            if (body != null) {
                return body;
            }
        }

        body = findFloorBody(space, previousBody);
        if (body != null) {
            return body;
        }

        if (movedLastTick) {
            return findFloorBody(space, currentBody);
        }

        return null;
    }

    private TrainWalkingResolver.LocalBody findDoorBody(TrainWalkingResolver.Space space, TrainWalkingResolver.LocalBody body) {
        TrainWalkableDoorway doorway = findDoor(space, body);
        if (doorway == null) {
            return null;
        }

        return findInsideBody(space, body, doorway);
    }

    private TrainWalkingResolver.Space space() {
        return new TrainWalkingResolver.Space(train, train.getDefinition().walkable());
    }

    private TrainWalkingResolver.LocalBody findInsideBody(TrainWalkingResolver.Space space, TrainWalkingResolver.LocalBody body, TrainWalkableDoorway doorway) {
        TrainWalkingResolver.LocalBody floorBody = putOnFloor(space, body);
        if (floorBody != null) {
            return floorBody;
        }

        TrainWalkingResolver.LocalBody doorBody = putInDoor(body, doorway);
        TrainWalkingResolver.LocalBody doorFloorBody = putOnFloor(space, doorBody);
        if (doorFloorBody != null) {
            return doorFloorBody;
        }

        TrainWalkingResolver.LocalBody left = tryInside(space, doorBody, -1.0);
        TrainWalkingResolver.LocalBody right = tryInside(space, doorBody, 1.0);
        TrainWalkingResolver.LocalBody best = closer(doorBody, left, right);
        if (best == null) {
            return null;
        }

        return putOnFloor(space, best);
    }

    private TrainWalkingResolver.LocalBody putOnFloor(TrainWalkingResolver.Space space, TrainWalkingResolver.LocalBody body) {
        TrainWalkingResolver.Support support = TrainWalkingResolver.findSupport(space, body, body.feet().y);
        return support.isSupported() ? body.withFeetY(support.y()) : null;
    }

    private TrainWalkingResolver.LocalBody tryInside(TrainWalkingResolver.Space space, TrainWalkingResolver.LocalBody body, double directionX) {
        if (Math.abs(directionX) <= 1.0e-8) {
            return null;
        }

        Vec3 direction = new Vec3(directionX, 0.0, 0.0);
        for (int i = 1; i <= 8; i++) {
            TrainWalkingResolver.LocalBody candidate = body.withFeet(body.feet().add(direction.scale(0.2 * i)));
            TrainWalkingResolver.Support support = TrainWalkingResolver.findSupport(space, candidate, candidate.feet().y);
            if (support.isSupported()) {
                return candidate.withFeetY(support.y());
            }
        }

        return null;
    }

    private TrainWalkingResolver.LocalBody closer(TrainWalkingResolver.LocalBody reference, TrainWalkingResolver.LocalBody first, TrainWalkingResolver.LocalBody second) {
        if (first == null) {
            return second;
        }

        if (second == null) {
            return first;
        }

        double firstDistance = first.feet().distanceToSqr(reference.feet());
        double secondDistance = second.feet().distanceToSqr(reference.feet());
        return firstDistance <= secondDistance ? first : second;
    }

    private TrainWalkingResolver.LocalBody putInDoor(TrainWalkingResolver.LocalBody body, TrainWalkableDoorway doorway) {
        TrainWalkableBox doorwayBox = doorway.asBox();
        double radius = body.width() * 0.5;
        double minX = doorwayBox.min().x + radius;
        double maxX = doorwayBox.max().x - radius;
        double minZ = doorwayBox.min().z + radius;
        double maxZ = doorwayBox.max().z - radius;
        double x = clampOrCenter(body.feet().x, minX, maxX, doorwayBox.min().x, doorwayBox.max().x);
        double z = clampOrCenter(body.feet().z, minZ, maxZ, doorwayBox.min().z, doorwayBox.max().z);
        double inwardDirectionX = -doorOutX(doorway);
        double biasedX = clampOrCenter(x + inwardDirectionX * 0.12, minX, maxX, doorwayBox.min().x, doorwayBox.max().x);
        return body.withFeet(new Vec3(biasedX, body.feet().y, z));
    }

    private TrainWalkableDoorway findDoor(TrainWalkingResolver.Space space, TrainWalkingResolver.LocalBody body) {
        return TrainWalkingResolver.openDoorwayAtBody(space, body);
    }

    private double clampOrCenter(double value, double min, double max, double fallbackMin, double fallbackMax) {
        if (min > max) {
            return (fallbackMin + fallbackMax) * 0.5;
        }

        return Math.max(min, Math.min(max, value));
    }

    private TrainWalkingResolver.LocalBody localBody(Entity entity, TrainBodyPose pose) {
        return localBody(entity, pose, entity.position());
    }

    private TrainWalkingResolver.LocalBody localBody(Entity entity, TrainBodyPose pose, Vec3 worldFeet) {
        Vec3 localFeet = pose.worldToLocal(feetPos(entity, worldFeet));
        return new TrainWalkingResolver.LocalBody(localFeet, riderBodyWidth, riderBodyHeight);
    }

    private Vec3 feetPos(Entity entity, Vec3 worldPosition) {
        if (entity == null || worldPosition == null) {
            return Vec3.ZERO;
        }

        if (entity.getVehicle() != train) {
            return worldPosition;
        }

        return worldPosition.subtract(entity.getVehicleAttachmentPoint(train));
    }

    private Vec3 getMove(ServerPlayer player, TrainBodyPose pose) {
        double strafe = player.xxa;
        double forward = player.zza;
        if (Math.abs(strafe) < 1.0e-4 && Math.abs(forward) < 1.0e-4) {
            return Vec3.ZERO;
        }

        double yaw = player.getYRot() * Math.PI / 180.0;
        Vec3 forwardWorld = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 rightWorld = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
        Vec3 worldDelta = forwardWorld.scale(forward).add(rightWorld.scale(strafe)).scale(0.18);
        if (worldDelta.length() > 1.2) {
            worldDelta = worldDelta.normalize().scale(1.2);
        }

        Vec3 localDelta = pose.worldDirectionToLocal(worldDelta);
        Vec3 horizontalLocalDelta = new Vec3(localDelta.x, 0.0, localDelta.z);
        double targetLength = worldDelta.horizontalDistance();
        double localLength = horizontalLocalDelta.length();
        if (targetLength > 1.0e-8 && localLength > 1.0e-8) {
            horizontalLocalDelta = horizontalLocalDelta.scale(targetLength / localLength);
        }

        return horizontalLocalDelta;
    }

    private TrainWalkingResolver.LocalBody findFloorBody(TrainWalkingResolver.Space space, TrainWalkingResolver.LocalBody body) {
        TrainWalkingResolver.Support support = TrainWalkingResolver.findSupport(space, body, body.feet().y);
        if (!support.isSupported()) {
            return null;
        }

        return body.withFeetY(support.y());
    }

    private boolean shouldClear(ServerPlayer player) {
        return player.isRemoved() || !player.isAlive();
    }

    private void place(ServerPlayer player, Vec3 worldFeet) {
        Vec3 worldPosition = worldFeet;
        if (player.getVehicle() == train) {
            worldPosition = worldFeet.add(player.getVehicleAttachmentPoint(train));
        }

        player.moveTo(worldPosition.x, worldPosition.y, worldPosition.z, player.getYRot(), player.getXRot());
    }

    private Vec3 findExitFeet(ServerPlayer player, TrainBodyPose pose, TrainWalkingResolver.LocalBody localBody, TrainWalkableDoorway doorway) {
        TrainWalkingResolver.LocalBody exitBody = stepOut(localBody, doorway);
        if (doorway == null) {
            return snapToWorldFloor(player, pose.localToWorld(exitBody.feet()));
        }

        double outwardDirectionX = doorOutX(doorway);
        Vec3 best = null;
        double bestY = -Double.MAX_VALUE;
        int bestStep = Integer.MAX_VALUE;
        for (int step = 0; step <= 8; step++) {
            TrainWalkingResolver.LocalBody candidate = exitBody.withFeet(exitBody.feet().add(outwardDirectionX * 0.15 * step, 0.0, 0.0));
            Vec3 worldFeet = snapToWorldFloor(player, pose.localToWorld(candidate.feet()));
            if (canStand(player, worldFeet)) {
                return worldFeet;
            }

            if (best == null || worldFeet.y > bestY + 1.0e-6 || (Math.abs(worldFeet.y - bestY) <= 1.0e-6 && step < bestStep)) {
                best = worldFeet;
                bestY = worldFeet.y;
                bestStep = step;
            }
        }

        return best == null ? snapToWorldFloor(player, pose.localToWorld(exitBody.feet())) : best;
    }

    private TrainWalkingResolver.LocalBody stepOut(TrainWalkingResolver.LocalBody body, TrainWalkableDoorway doorway) {
        if (doorway == null) {
            return body;
        }

        TrainWalkableBox doorwayBox = doorway.asBox();
        double radius = body.width() * 0.5;
        double outwardDirectionX = doorOutX(doorway);
        double minimumExteriorX = outwardDirectionX < 0.0
                ? doorwayBox.min().x - radius - 0.05
                : doorwayBox.max().x + radius + 0.05;
        double exteriorX = outwardDirectionX < 0.0
                ? Math.min(body.feet().x, minimumExteriorX)
                : Math.max(body.feet().x, minimumExteriorX);
        double z = body.feet().z;
        return body.withFeet(new Vec3(exteriorX, body.feet().y, z));
    }

    private double doorOutX(TrainWalkableDoorway doorway) {
        TrainWalkableBox doorwayBox = doorway.asBox();
        double centerX = (doorwayBox.min().x + doorwayBox.max().x) * 0.5;
        return centerX < 0.0 ? -1.0 : 1.0;
    }

    private Vec3 snapToWorldFloor(ServerPlayer player, Vec3 candidateFeet) {
        double radius = riderBodyWidth * 0.5;
        double height = riderBodyHeight;
        double bestFreeY = Double.NaN;
        for (double y = candidateFeet.y + 1.5; y >= candidateFeet.y - 4.0; y -= 0.03125) {
            AABB box = new AABB(
                    candidateFeet.x - radius,
                    y,
                    candidateFeet.z - radius,
                    candidateFeet.x + radius,
                    y + height,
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

        if (Double.isFinite(bestFreeY)) {
            return new Vec3(candidateFeet.x, bestFreeY, candidateFeet.z);
        }

        return candidateFeet;
    }

    private boolean canStand(ServerPlayer player, Vec3 worldFeet) {
        double radius = riderBodyWidth * 0.5;
        double height = riderBodyHeight;
        AABB box = new AABB(
                worldFeet.x - radius,
                worldFeet.y,
                worldFeet.z - radius,
                worldFeet.x + radius,
                worldFeet.y + height,
                worldFeet.z + radius
        );
        return player.level().noCollision(player, box)
                && !player.level().noCollision(player, box.move(0.0, -0.03125, 0.0));
    }

    private void stop(ServerPlayer player) {
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0f;
    }

    private void sendBody(ServerPlayer player, TrainWalkingResolver.LocalBody body) {
        Vec3 feet = body.feet();
        Services.PLATFORM.sendToPlayer(player, new TrainWalkingSyncPayload(
                player.getId(),
                train.getId(),
                feet.x,
                feet.y,
                feet.z,
                (float) body.width(),
                (float) body.height(),
                true
        ));
    }

    private void sendClear(ServerPlayer player) {
        Services.PLATFORM.sendToPlayer(player, new TrainWalkingSyncPayload(
                player.getId(),
                -1,
                0.0,
                0.0,
                0.0,
                0.0f,
                0.0f,
                false
        ));
    }

    private static final class PlayerState {
        private final UUID playerUuid;
        private TrainWalkingResolver.LocalBody body;
        private int mountTicks = 1;

        private PlayerState(UUID playerUuid, TrainWalkingResolver.LocalBody body) {
            this.playerUuid = playerUuid;
            this.body = body == null ? TrainWalkingResolver.LocalBody.ZERO : body;
        }

        private UUID playerUuid() {
            return playerUuid;
        }

        private TrainWalkingResolver.LocalBody body() {
            return body;
        }

        private void setBody(TrainWalkingResolver.LocalBody body) {
            this.body = body == null ? TrainWalkingResolver.LocalBody.ZERO : body;
        }

        private boolean consumeMountTick() {
            if (mountTicks <= 0) {
                return false;
            }

            mountTicks--;
            return true;
        }
    }
}
