package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.util.JRMMath;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class TrainBodyPose {
    private final Vec3 referencePosition;
    private final float yawDegrees;
    private final float pitchDegrees;
    private final float railRoll;
    private final double railHeight;
    private final double trackHeightOffset;
    private final double pivotY;
    private final double pivotZ;
    private final float bodyRoll;
    private final float bodyPitch;
    private final float bodyHeave;
    private final float bodySway;
    private final float bodyHuntYaw;

    private TrainBodyPose(Vec3 referencePosition, float yawDegrees, float pitchDegrees, float railRoll, double railHeight, TrainDefinition definition, float bodyRoll, float bodyPitch, float bodyHeave, float bodySway, float bodyHuntYaw) {
        this.referencePosition = referencePosition;
        this.yawDegrees = yawDegrees;
        this.pitchDegrees = pitchDegrees;
        this.railRoll = railRoll;
        this.railHeight = railHeight;
        this.trackHeightOffset = definition.trackHeightOffset();
        this.pivotY = definition.suspensionPivotY();
        this.pivotZ = definition.suspensionPivotZ();
        this.bodyRoll = bodyRoll;
        this.bodyPitch = bodyPitch;
        this.bodyHeave = bodyHeave;
        this.bodySway = bodySway;
        this.bodyHuntYaw = bodyHuntYaw;
    }

    public static double centerPosition(double front, double rear, double progress) {
        return progress == 0.5 ? (front + rear) * 0.5 : Mth.lerp(progress, rear, front);
    }

    public static Vec3 centerPosition(Vec3 front, Vec3 rear, double progress) {
        return progress == 0.5 ? front.add(rear).scale(0.5) : rear.lerp(front, progress);
    }

    public static TrainBodyPose ofBogies(TrainEntity train, TrainBogieEntity front, TrainBogieEntity rear, float partialTicks) {
        return ofBogies(train, front, rear, train.getYRot(), partialTicks);
    }

    private static TrainBodyPose ofBogies(TrainEntity train, TrainBogieEntity front, TrainBogieEntity rear, float yawDegrees, float partialTicks) {
        if (front == null || rear == null) {
            return of(train, train.getPosition(partialTicks), yawDegrees, Mth.lerp(partialTicks, train.xRotO, train.getXRot()), 0.0f, partialTicks);
        }

        Vec3 frontPosition = front.getPosition(partialTicks);
        Vec3 rearPosition = rear.getPosition(partialTicks);
        Vec3 center = centerPosition(frontPosition, rearPosition, train.getBodyCenterProgress());
        Vec3 direction = frontPosition.subtract(rearPosition);
        if (direction.lengthSqr() < 1.0e-9) {
            direction = new Vec3(Mth.sin(-yawDegrees * Mth.DEG_TO_RAD), 0.0, Mth.cos(-yawDegrees * Mth.DEG_TO_RAD));
        }

        direction = direction.normalize();
        float railRoll = (front.getRailRoll(partialTicks) + rear.getRailRoll(partialTicks)) * 0.5f;
        return of(train, center, JRMMath.getYawFromVector(direction), JRMMath.getPitchFromVector(direction), railRoll, partialTicks);
    }

    public static TrainBodyPose ofBogieEntityIds(TrainEntity train, float partialTicks) {
        return ofBogieEntityIds(train, train.getYRot(), partialTicks);
    }

    private static TrainBodyPose ofBogieEntityIds(TrainEntity train, float yawDegrees, float partialTicks) {
        TrainBogieEntity front = findBogieById(train, train.getFrontBogieEntityId());
        TrainBogieEntity rear = findBogieById(train, train.getRearBogieEntityId());
        return ofBogies(train, front, rear, yawDegrees, partialTicks);
    }

    public static Matrix4f modelMatrix(TrainEntity train, float yawDegrees, float partialTicks, Vec3 origin, double railHeight) {
        TrainBodyPose pose = ofBogieEntityIds(train, yawDegrees, partialTicks);

        Vec3 offset = pose.referencePosition.subtract(origin);
        Matrix4f matrix = new Matrix4f();
        matrix.translate((float) offset.x, (float) offset.y, (float) offset.z);
        matrix.rotate(Axis.YP.rotationDegrees(180.0f - pose.yawDegrees));
        matrix.rotate(Axis.XP.rotationDegrees(pose.pitchDegrees));
        matrix.rotate(Axis.ZP.rotationDegrees(pose.railRoll * Mth.RAD_TO_DEG));
        matrix.translate(0.0f, (float) (railHeight + pose.trackHeightOffset), 0.0f);

        matrix.translate(pose.bodySway, pose.bodyHeave, (float) pose.pivotZ);
        matrix.translate(0.0f, (float) pose.pivotY, 0.0f);
        matrix.rotate(Axis.ZP.rotationDegrees(pose.bodyRoll * Mth.RAD_TO_DEG));
        matrix.rotate(Axis.XP.rotationDegrees(pose.bodyPitch * Mth.RAD_TO_DEG));
        matrix.rotate(Axis.YP.rotationDegrees(pose.bodyHuntYaw * Mth.RAD_TO_DEG));
        matrix.translate(0.0f, (float) -pose.pivotY, (float) -pose.pivotZ);
        return matrix;
    }

    public Vec3 localToWorld(Vec3 local) {
        return referencePosition.add(poseLocalDirectionToWorld(bodyLocalToPoseLocal(local)));
    }

    public Vec3 worldToLocal(Vec3 world) {
        return poseLocalToBodyLocal(worldDirectionToPoseLocal(world.subtract(referencePosition)));
    }

    public Vec3 worldDirectionToLocal(Vec3 worldDirection) {
        return poseLocalDirectionToBodyLocal(worldDirectionToPoseLocal(worldDirection));
    }

    public Vec3 localDirectionToWorld(Vec3 localDirection) {
        return poseLocalDirectionToWorld(bodyLocalDirectionToPoseLocal(localDirection));
    }

    public float bodyYawDegrees() {
        return yawDegrees + bodyHuntYaw * Mth.RAD_TO_DEG;
    }

    public float bodyPitchDegrees() {
        return pitchDegrees + bodyPitch * Mth.RAD_TO_DEG;
    }

    public float bodyRollRadians() {
        return railRoll + bodyRoll;
    }

    private Vec3 bodyLocalToPoseLocal(Vec3 local) {
        Vec3 pivot = new Vec3(0.0, pivotY, pivotZ);
        Vec3 relativeToPivot = local.subtract(pivot);
        Vec3 rotatedRelative = bodyLocalDirectionToPoseLocal(relativeToPivot);
        return pivot.add(rotatedRelative).add(bodySway, bodyHeave, 0.0).add(0.0, railHeight + trackHeightOffset, 0.0);
    }

    private Vec3 poseLocalToBodyLocal(Vec3 poseLocal) {
        Vec3 pivot = new Vec3(0.0, pivotY, pivotZ);
        Vec3 relative = poseLocal.subtract(0.0, railHeight + trackHeightOffset, 0.0).subtract(bodySway, bodyHeave, 0.0).subtract(pivot);
        Vec3 unrotated = poseLocalDirectionToBodyLocal(relative);
        return pivot.add(unrotated);
    }

    private Vec3 bodyLocalDirectionToPoseLocal(Vec3 localDirection) {
        return localDirection.zRot(bodyRoll).xRot(bodyPitch).yRot(bodyHuntYaw);
    }

    private Vec3 poseLocalDirectionToBodyLocal(Vec3 poseLocalDirection) {
        return poseLocalDirection.yRot(-bodyHuntYaw).xRot(-bodyPitch).zRot(-bodyRoll);
    }

    private Vec3 poseLocalDirectionToWorld(Vec3 poseLocalDirection) {
        return rotateRail(poseLocalDirection.zRot(railRoll), yawDegrees, pitchDegrees);
    }

    private Vec3 worldDirectionToPoseLocal(Vec3 worldDirection) {
        return inverseRotateRail(worldDirection, yawDegrees, pitchDegrees).zRot(-railRoll);
    }

    private static Vec3 rotateRail(Vec3 offset, float yawDegrees, float pitchDegrees) {
        double pitchRadians = -pitchDegrees * Mth.DEG_TO_RAD;
        double yawRadians = -yawDegrees * Mth.DEG_TO_RAD;

        double px = offset.x;
        double py = offset.y * Math.cos(pitchRadians) - offset.z * Math.sin(pitchRadians);
        double pz = offset.y * Math.sin(pitchRadians) + offset.z * Math.cos(pitchRadians);

        double x = px * Math.cos(yawRadians) + pz * Math.sin(yawRadians);
        double z = -px * Math.sin(yawRadians) + pz * Math.cos(yawRadians);
        return new Vec3(x, py, z);
    }

    private static Vec3 inverseRotateRail(Vec3 offset, float yawDegrees, float pitchDegrees) {
        double pitchRadians = -pitchDegrees * Mth.DEG_TO_RAD;
        double yawRadians = -yawDegrees * Mth.DEG_TO_RAD;

        double px = offset.x * Math.cos(yawRadians) - offset.z * Math.sin(yawRadians);
        double py = offset.y;
        double pz = offset.x * Math.sin(yawRadians) + offset.z * Math.cos(yawRadians);

        double y = py * Math.cos(pitchRadians) + pz * Math.sin(pitchRadians);
        double z = -py * Math.sin(pitchRadians) + pz * Math.cos(pitchRadians);
        return new Vec3(px, y, z);
    }

    private static TrainBogieEntity findBogieById(TrainEntity train, int bogieEntityId) {
        if (bogieEntityId == -1 || train.level() == null) {
            return null;
        }

        Entity entity = train.level().getEntity(bogieEntityId);
        return entity instanceof TrainBogieEntity bogie ? bogie : null;
    }

    private static TrainBodyPose of(TrainEntity train, Vec3 referencePosition, float yawDegrees, float pitchDegrees, float railRoll, float partialTicks) {
        TrainDefinition definition = train.getDefinition();
        return new TrainBodyPose(
                referencePosition,
                yawDegrees,
                pitchDegrees,
                railRoll,
                train.getRailHeight(),
                definition,
                train.getBodyRoll(partialTicks),
                train.getBodyPitch(partialTicks),
                train.getBodyHeave(partialTicks),
                train.getBodySway(partialTicks),
                train.getBodyHuntYaw(partialTicks)
        );
    }
}
