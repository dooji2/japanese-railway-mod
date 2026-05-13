package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.TrainWalkingSyncPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.train.TrainBodyPose;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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
    private static final Map<UUID, Long> mountCooldowns = new HashMap<>();

    private final TrainEntity train;
    private final Map<UUID, PlayerState> states = new HashMap<>();
    private final Map<UUID, TrainCollisionResolver.LocalBody> pendingSavedBodies = new HashMap<>();

    public TrainWalkingController(TrainEntity train) {
        this.train = train;
    }

    public void tickServer() {
        if (train.level().isClientSide) {
            return;
        }

        if (train.getDefinition().collisionArea().isEmpty()) {
            unmountAllPassengers();
            return;
        }

        restoreMountedPassengers();
        tickPlayers();
        mountPlayers();
    }

    public boolean canAddPassenger(Entity passenger) {
        if (passenger == null) {
            return false;
        }

        if (train.level().isClientSide) {
            return isWalkingPassenger(passenger);
        }

        return states.containsKey(passenger.getUUID()) || pendingSavedBodies.containsKey(passenger.getUUID());
    }

    public boolean isWalkingPassenger(Entity passenger) {
        if (passenger == null || passenger.getVehicle() != train) {
            return false;
        }

        if (train.level().isClientSide) {
            return localBodyForPassenger(passenger) != null;
        }

        return states.containsKey(passenger.getUUID()) || pendingSavedBodies.containsKey(passenger.getUUID());
    }

    public TrainCollisionResolver.LocalBody localBodyForPassenger(Entity passenger) {
        return localBodyForPassenger(passenger, 1.0f);
    }

    public TrainCollisionResolver.LocalBody localBodyForPassenger(Entity passenger, float partialTicks) {
        if (passenger == null) {
            return null;
        }

        if (!train.level().isClientSide) {
            PlayerState state = states.get(passenger.getUUID());
            if (state != null) {
                return state.body();
            }

            return pendingSavedBodies.get(passenger.getUUID());
        }

        if (passenger.getVehicle() != train) {
            return null;
        }

        TrainCollisionResolver.LocalBody synced = TrainWalkingManager.syncedClientLocalBody(passenger, train, partialTicks);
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
            TrainWalkingManager.clearRotation(passenger);
            return;
        }

        if (!(passenger instanceof ServerPlayer serverPlayer)) {
            states.remove(passenger.getUUID());
            pendingSavedBodies.remove(passenger.getUUID());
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
                TrainWalkingManager.clearRotation(passenger);
            }
            return;
        }

        List<UUID> playerUuids = List.copyOf(states.keySet());
        for (UUID playerUuid : playerUuids) {
            ServerPlayer player = getPlayerEntity(playerUuid);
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

            ServerPlayer player = getPlayerEntity(state.playerUuid());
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
                place(player, pose.localToWorld(state.body().feetPos()));
                stop(player);
                sendBody(player, state.body());
                continue;
            }

            Vec3 move = getMove(player, pose);
            TrainCollisionResolver.MoveResult moveResult = TrainCollisionResolver.tryMove(state.body(), move, getCollisionContext());
            if (moveResult.mountState() == TrainCollisionResolver.MountState.UNMOUNT) {
                Vec3 exitPos = findExitPosition(player, pose, moveResult.body(), moveResult.doorway());
                player.stopRiding();
                place(player, exitPos);
                stop(player);
                continue;
            }

            boolean moved = moveResult.body().feetPos().distanceToSqr(state.body().feetPos()) > 1.0e-8;
            stop(player);
            state.setBody(moveResult.body());
            if (moved) {
                sendBody(player, moveResult.body());
            }
        }
    }

    private void restoreMountedPassengers() {
        if (train.getPassengers().isEmpty()) {
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainCollisionResolver.TrainCollisionContext trainCollisionContext = getCollisionContext();
        for (Entity passenger : List.copyOf(train.getPassengers())) {
            if (!(passenger instanceof ServerPlayer player) || player.getVehicle() != train || states.containsKey(player.getUUID())) {
                continue;
            }

            TrainCollisionResolver.LocalBody body = restoreSavedBody(trainCollisionContext, pendingSavedBodies.remove(player.getUUID()));
            if (body == null) {
                body = restoreSavedBody(trainCollisionContext, localBody(player, pose));
            }

            if (body == null) {
                player.stopRiding();
                stop(player);
                continue;
            }

            states.put(player.getUUID(), new PlayerState(player.getUUID(), body));
        }
    }

    private void mountPlayers() {
        if (!(train.level() instanceof ServerLevel level)) {
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainCollisionResolver.TrainCollisionContext trainCollisionContext = getCollisionContext();
        AABB scanArea = train.getBoundingBox().inflate(2.0);
        List<ServerPlayer> nearbyPlayers = level.getEntitiesOfClass(ServerPlayer.class, scanArea, this::canMount);
        for (ServerPlayer player : nearbyPlayers) {
            TrainCollisionResolver.LocalBody body = localBody(player, pose);
            TrainDoorway doorway = TrainCollisionResolver.openDoorwayAtBody(trainCollisionContext, body);
            if (doorway == null) {
                continue;
            }

            TrainCollisionResolver.LocalBody insideBody = findInsideBody(trainCollisionContext, body, doorway);
            if (insideBody == null) {
                continue;
            }

            PlayerState state = new PlayerState(player.getUUID(), insideBody);
            states.put(player.getUUID(), state);
            Vec3 worldFeet = pose.localToWorld(insideBody.feetPos());
            if (!player.startRiding(train)) {
                states.remove(player.getUUID());
                continue;
            }

            place(player, worldFeet);
            stop(player);
            sendBody(player, insideBody);
        }
    }

    private void unmountAllPassengers() {
        List<UUID> playerUuids = List.copyOf(states.keySet());
        for (UUID playerUuid : playerUuids) {
            ServerPlayer player = getPlayerEntity(playerUuid);
            if (player != null && player.getVehicle() == train) {
                player.stopRiding();
            } else {
                removePlayer(playerUuid, player, false, player != null);
            }
        }
    }

    private boolean canMount(ServerPlayer player) {
        return player != null
                && !shouldClear(player)
                && !hasMountCooldown(player)
                && !states.containsKey(player.getUUID())
                && !player.isPassenger()
                && !player.isSpectator();
    }

    private void removePlayer(UUID playerUuid, ServerPlayer player, boolean startCooldown, boolean clearSync) {
        if (playerUuid == null) {
            return;
        }

        PlayerState removed = states.remove(playerUuid);
        pendingSavedBodies.remove(playerUuid);
        if (removed == null) {
            return;
        }

        TrainWalkingManager.clearServerRotationState(playerUuid);
        if (startCooldown) {
            startMountCooldown(playerUuid);
        }

        if (player != null) {
            stop(player);
            if (clearSync) {
                sendClear(player);
            }
        }
    }

    private ServerPlayer getPlayerEntity(UUID playerUuid) {
        if (!(train.level() instanceof ServerLevel level) || playerUuid == null) {
            return null;
        }

        return level.getServer().getPlayerList().getPlayer(playerUuid);
    }

    private boolean hasMountCooldown(ServerPlayer player) {
        Long expiryTick = mountCooldowns.get(player.getUUID());
        if (expiryTick == null) {
            return false;
        }

        long currentTick = train.level().getGameTime();
        if (expiryTick <= currentTick) {
            mountCooldowns.remove(player.getUUID());
            return false;
        }

        return true;
    }

    private void startMountCooldown(UUID playerUuid) {
        mountCooldowns.put(playerUuid, train.level().getGameTime() + 10L);
    }

    private TrainCollisionResolver.LocalBody findClientBody(Entity passenger) {
        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        TrainCollisionResolver.TrainCollisionContext trainCollisionContext = getCollisionContext();
        Vec3 currentWorldFeet = passenger.position();
        Vec3 previousWorldFeet = new Vec3(passenger.xo, passenger.yo, passenger.zo);
        boolean movedLastTick = previousWorldFeet.distanceToSqr(currentWorldFeet) > 1.0e-8;

        TrainCollisionResolver.LocalBody previousBody = localBody(passenger, pose, previousWorldFeet);
        TrainCollisionResolver.LocalBody currentBody = movedLastTick ? localBody(passenger, pose, currentWorldFeet) : previousBody;

        TrainCollisionResolver.LocalBody body = findDoorBody(trainCollisionContext, previousBody);
        if (body != null) {
            return body;
        }

        if (movedLastTick) {
            body = findDoorBody(trainCollisionContext, currentBody);
            if (body != null) {
                return body;
            }
        }

        body = getBodyWithFloorHeight(trainCollisionContext, previousBody);
        if (body != null) {
            return body;
        }

        if (movedLastTick) {
            return getBodyWithFloorHeight(trainCollisionContext, currentBody);
        }

        return null;
    }

    private TrainCollisionResolver.LocalBody findDoorBody(TrainCollisionResolver.TrainCollisionContext trainCollisionContext, TrainCollisionResolver.LocalBody body) {
        TrainDoorway doorway = TrainCollisionResolver.openDoorwayAtBody(trainCollisionContext, body);
        if (doorway == null) {
            return null;
        }

        return findInsideBody(trainCollisionContext, body, doorway);
    }

    private TrainCollisionResolver.TrainCollisionContext getCollisionContext() {
        return new TrainCollisionResolver.TrainCollisionContext(train, train.getDefinition().collisionArea());
    }

    private TrainCollisionResolver.LocalBody findInsideBody(TrainCollisionResolver.TrainCollisionContext trainCollisionContext, TrainCollisionResolver.LocalBody body, TrainDoorway doorway) {
        TrainCollisionResolver.LocalBody floorBody = putOnFloor(trainCollisionContext, body);
        if (floorBody != null) {
            return floorBody;
        }

        TrainCollisionResolver.LocalBody doorBody = putInDoor(body, doorway);
        TrainCollisionResolver.LocalBody doorFloorBody = putOnFloor(trainCollisionContext, doorBody);
        if (doorFloorBody != null) {
            return doorFloorBody;
        }

        TrainCollisionResolver.LocalBody left = tryInside(trainCollisionContext, doorBody, -1.0);
        TrainCollisionResolver.LocalBody right = tryInside(trainCollisionContext, doorBody, 1.0);
        TrainCollisionResolver.LocalBody best = closer(doorBody, left, right);
        if (best == null) {
            return null;
        }

        return putOnFloor(trainCollisionContext, best);
    }

    private TrainCollisionResolver.LocalBody putOnFloor(TrainCollisionResolver.TrainCollisionContext trainCollisionContext, TrainCollisionResolver.LocalBody body) {
        TrainCollisionResolver.Collision collision = TrainCollisionResolver.findCollisionSurface(trainCollisionContext, body, body.feetPos().y, null);
        return collision != null ? body.withFeetY(collision.y()) : null;
    }

    private TrainCollisionResolver.LocalBody tryInside(TrainCollisionResolver.TrainCollisionContext trainCollisionContext, TrainCollisionResolver.LocalBody body, double directionX) {
        if (Math.abs(directionX) <= 1.0e-8) {
            return null;
        }

        Vec3 direction = new Vec3(directionX, 0.0, 0.0);
        for (int i = 1; i <= 8; i++) {
            TrainCollisionResolver.LocalBody candidate = body.withFeetPos(body.feetPos().add(direction.scale(0.2 * i)));
            TrainCollisionResolver.Collision collision = TrainCollisionResolver.findCollisionSurface(trainCollisionContext, candidate, candidate.feetPos().y, null);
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

        double firstDistance = first.feetPos().distanceToSqr(reference.feetPos());
        double secondDistance = second.feetPos().distanceToSqr(reference.feetPos());
        return firstDistance <= secondDistance ? first : second;
    }

    private TrainCollisionResolver.LocalBody putInDoor(TrainCollisionResolver.LocalBody body, TrainDoorway doorway) {
        TrainCollisionBox doorwayBox = doorway.asBox();
        double radius = body.width() * 0.5;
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

    private TrainCollisionResolver.LocalBody localBody(Entity entity, TrainBodyPose pose) {
        return localBody(entity, pose, entity.position());
    }

    private TrainCollisionResolver.LocalBody localBody(Entity entity, TrainBodyPose pose, Vec3 worldFeet) {
        Vec3 localFeet = pose.worldToLocal(feetPos(entity, worldFeet));
        return new TrainCollisionResolver.LocalBody(localFeet, riderBodyWidth, riderBodyHeight);
    }

    public void readSavedStates(CompoundTag tag) {
        pendingSavedBodies.clear();
        if (tag == null || !tag.contains("WalkingPassengers", Tag.TAG_LIST)) {
            return;
        }

        ListTag savedPassengers = tag.getList("WalkingPassengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < savedPassengers.size(); i++) {
            CompoundTag passengerTag = savedPassengers.getCompound(i);
            if (!passengerTag.hasUUID("Player")) {
                continue;
            }

            UUID playerUuid = passengerTag.getUUID("Player");
            double width = passengerTag.contains("Width") ? passengerTag.getDouble("Width") : riderBodyWidth;
            double height = passengerTag.contains("Height") ? passengerTag.getDouble("Height") : riderBodyHeight;
            TrainCollisionResolver.LocalBody body = new TrainCollisionResolver.LocalBody(
                    new Vec3(
                            passengerTag.getDouble("LocalX"),
                            passengerTag.getDouble("LocalY"),
                            passengerTag.getDouble("LocalZ")
                    ),
                    width,
                    height
            );
            pendingSavedBodies.put(playerUuid, body);
        }
    }

    public void writeSavedStates(CompoundTag tag) {
        if (tag == null || states.isEmpty()) {
            return;
        }

        ListTag savedPassengers = new ListTag();
        for (PlayerState state : states.values()) {
            CompoundTag passengerTag = new CompoundTag();
            passengerTag.putUUID("Player", state.playerUuid());
            Vec3 feetPos = state.body().feetPos();
            passengerTag.putDouble("LocalX", feetPos.x);
            passengerTag.putDouble("LocalY", feetPos.y);
            passengerTag.putDouble("LocalZ", feetPos.z);
            passengerTag.putDouble("Width", state.body().width());
            passengerTag.putDouble("Height", state.body().height());
            savedPassengers.add(passengerTag);
        }

        tag.put("WalkingPassengers", savedPassengers);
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

    private TrainCollisionResolver.LocalBody getBodyWithFloorHeight(TrainCollisionResolver.TrainCollisionContext trainCollisionContext, TrainCollisionResolver.LocalBody body) {
        TrainCollisionResolver.Collision collision = TrainCollisionResolver.findCollisionSurface(trainCollisionContext, body, body.feetPos().y, null);
        if (collision == null) {
            return null;
        }

        return body.withFeetY(collision.y());
    }

    private TrainCollisionResolver.LocalBody restoreSavedBody(TrainCollisionResolver.TrainCollisionContext trainCollisionContext, TrainCollisionResolver.LocalBody body) {
        if (body == null) {
            return null;
        }

        TrainCollisionResolver.LocalBody doorBody = findDoorBody(trainCollisionContext, body);
        if (doorBody != null) {
            return doorBody;
        }

        return getBodyWithFloorHeight(trainCollisionContext, body);
    }

    private boolean shouldClear(ServerPlayer player) {
        return player.isRemoved() || !player.isAlive();
    }

    private void place(ServerPlayer player, Vec3 pos) {
        Vec3 worldPosition = pos;
        if (player.getVehicle() == train) {
            worldPosition = pos.add(player.getVehicleAttachmentPoint(train));
        }

        player.moveTo(worldPosition.x, worldPosition.y, worldPosition.z, player.getYRot(), player.getXRot());
    }

    private Vec3 findExitPosition(ServerPlayer player, TrainBodyPose pose, TrainCollisionResolver.LocalBody localBody, TrainDoorway doorway) {
        TrainCollisionResolver.LocalBody exitBody = stepOut(localBody, doorway);
        if (doorway == null) {
            return snapToWorldFloor(player, pose.localToWorld(exitBody.feetPos()));
        }

        double outwardDirectionX = doorOutX(doorway);
        Vec3 best = null;
        double bestY = -Double.MAX_VALUE;
        int bestStep = Integer.MAX_VALUE;
        for (int step = 0; step <= 8; step++) {
            TrainCollisionResolver.LocalBody candidate = exitBody.withFeetPos(exitBody.feetPos().add(outwardDirectionX * 0.15 * step, 0.0, 0.0));
            Vec3 worldFeet = snapToWorldFloor(player, pose.localToWorld(candidate.feetPos()));
            if (canStand(player, worldFeet)) {
                return worldFeet;
            }

            if (best == null || worldFeet.y > bestY + 1.0e-6 || (Math.abs(worldFeet.y - bestY) <= 1.0e-6 && step < bestStep)) {
                best = worldFeet;
                bestY = worldFeet.y;
                bestStep = step;
            }
        }

        return best;
    }

    private TrainCollisionResolver.LocalBody stepOut(TrainCollisionResolver.LocalBody body, TrainDoorway doorway) {
        if (doorway == null) {
            return body;
        }

        TrainCollisionBox doorwayBox = doorway.asBox();
        double radius = body.width() * 0.5;
        double outwardDirectionX = doorOutX(doorway);
        double minimumExteriorX = outwardDirectionX < 0.0
                ? doorwayBox.min().x - radius - 0.05
                : doorwayBox.max().x + radius + 0.05;
        double exteriorX = outwardDirectionX < 0.0
                ? Math.min(body.feetPos().x, minimumExteriorX)
                : Math.max(body.feetPos().x, minimumExteriorX);
        double z = body.feetPos().z;
        return body.withFeetPos(new Vec3(exteriorX, body.feetPos().y, z));
    }

    private double doorOutX(TrainDoorway doorway) {
        TrainCollisionBox doorwayBox = doorway.asBox();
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

    private void sendBody(ServerPlayer player, TrainCollisionResolver.LocalBody body) {
        Vec3 feetPos = body.feetPos();
        Services.PLATFORM.sendToPlayer(player, new TrainWalkingSyncPayload(
                player.getId(),
                train.getId(),
                feetPos.x,
                feetPos.y,
                feetPos.z,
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
        private TrainCollisionResolver.LocalBody body;
        private int mountTicks = 1;

        private PlayerState(UUID playerUuid, TrainCollisionResolver.LocalBody body) {
            this.playerUuid = playerUuid;
            this.body = body == null ? TrainCollisionResolver.LocalBody.ZERO : body;
        }

        private UUID playerUuid() {
            return playerUuid;
        }

        private TrainCollisionResolver.LocalBody body() {
            return body;
        }

        private void setBody(TrainCollisionResolver.LocalBody body) {
            this.body = body == null ? TrainCollisionResolver.LocalBody.ZERO : body;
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
