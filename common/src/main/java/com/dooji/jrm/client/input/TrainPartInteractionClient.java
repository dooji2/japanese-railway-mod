package com.dooji.jrm.client.input;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.TrainPartInteractPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.util.JRMMath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class TrainPartInteractionClient {
    private static final double maxDistance = 8.0;
    private static final double searchPadding = 16.0;

    private static ActiveInteraction active;
    private static double lastMouseX;
    private static double lastMouseY;

    private TrainPartInteractionClient() {
    }

    public static void onClientTick(Minecraft client) {
        if (active == null) {
            return;
        }

        if (!canUse(client) || !activeKeyDown(client)) {
            Services.PLATFORM.sendToServer(new TrainPartInteractPayload(active.trainId(), active.part(), "release", active.hitX(), active.hitY(), active.hitZ(), 0.0));
            active = null;
            return;
        }

        Pick pick = Picker.pickActive(client, active);
        if (pick != null) {
            active = new ActiveInteraction(pick.trainId(), pick.part(), pick.hitX(), pick.hitY(), pick.hitZ());
        }

        Services.PLATFORM.sendToServer(new TrainPartInteractPayload(active.trainId(), active.part(), "hold", active.hitX(), active.hitY(), active.hitZ(), 0.0));
    }

    public static boolean onUse() {
        if (TrainCameraHandler.cursorMode()) {
            return true;
        }

        press();
        return false;
    }

    public static boolean onAttack() {
        if (!TrainCameraHandler.cursorMode()) {
            return false;
        }

        press();
        return true;
    }

    private static void press() {
        Minecraft client = Minecraft.getInstance();
        if (!canUse(client) || active != null) {
            return;
        }

        Pick pick = Picker.pick(client);
        if (pick == null) {
            return;
        }

        active = new ActiveInteraction(pick.trainId(), pick.part(), pick.hitX(), pick.hitY(), pick.hitZ());
        lastMouseX = client.mouseHandler.xpos();
        lastMouseY = client.mouseHandler.ypos();
        Services.PLATFORM.sendToServer(new TrainPartInteractPayload(pick.trainId(), pick.part(), "press", pick.hitX(), pick.hitY(), pick.hitZ(), 0.0));
    }

    public static void onMouseScroll(long window, double horizontal, double vertical) {
        if (vertical == 0.0) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (!canUse(client, window)) {
            return;
        }

        Pick pick = active != null ? Picker.pickActive(client, active) : Picker.pick(client);
        if (pick == null) {
            return;
        }

        if (active != null) {
            active = new ActiveInteraction(pick.trainId(), pick.part(), pick.hitX(), pick.hitY(), pick.hitZ());
        }

        Services.PLATFORM.sendToServer(new TrainPartInteractPayload(pick.trainId(), pick.part(), "scroll", pick.hitX(), pick.hitY(), pick.hitZ(), vertical));
    }

    public static void onMouseMove(long window, double mouseX, double mouseY) {
        Minecraft client = Minecraft.getInstance();
        if (active == null || !canUse(client, window) || !activeKeyDown(client)) {
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return;
        }

        double dx = mouseX - lastMouseX;
        double dy = mouseY - lastMouseY;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (dx == 0.0 && dy == 0.0) {
            return;
        }

        Pick pick = Picker.pickActive(client, active);
        if (pick == null) {
            return;
        }

        active = new ActiveInteraction(pick.trainId(), pick.part(), pick.hitX(), pick.hitY(), pick.hitZ());
        double delta = Math.abs(dx) >= Math.abs(dy) ? dx : -dy;
        Services.PLATFORM.sendToServer(new TrainPartInteractPayload(pick.trainId(), pick.part(), "drag", pick.hitX(), pick.hitY(), pick.hitZ(), delta));
    }

    public static void updateHitResult(Minecraft client) {
        if (!canUse(client)) {
            return;
        }

        Pick pick = Picker.pick(client);
        if (pick == null) {
            return;
        }

        if (client.hitResult != null && client.hitResult.getType() != HitResult.Type.MISS && client.hitResult.getLocation().distanceToSqr(client.gameRenderer.getMainCamera().getPosition()) < pick.distanceSq()) {
            return;
        }

        Entity entity = client.level.getEntity(pick.trainId());
        if (!(entity instanceof TrainEntity train)) {
            return;
        }

        client.hitResult = new EntityHitResult(train, pick.position());
        client.crosshairPickEntity = train;
    }

    private static boolean canUse(Minecraft client, long window) {
        return canUse(client) && client.getWindow().getWindow() == window;
    }

    private static boolean canUse(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            return false;
        }

        if (client.screen != null || client.isPaused()) {
            return false;
        }

        return !client.player.getMainHandItem().is(JRMItems.wrench) && !client.player.getOffhandItem().is(JRMItems.wrench);
    }

    private static boolean activeKeyDown(Minecraft client) {
        return TrainCameraHandler.cursorMode() ? client.options.keyAttack.isDown() : client.options.keyUse.isDown();
    }

    private static final class Picker {
        private Picker() {
        }

        private static Pick pick(Minecraft client) {
            Ray ray = ray(client);
            if (ray == null) {
                return null;
            }

            Pick best = null;
            for (TrainEntity train : candidates(client, ray)) {
                Pick pick = pickTrain(train, ray, null);
                if (pick == null) {
                    continue;
                }

                if (best == null || pick.distanceSq() < best.distanceSq()) {
                    best = pick;
                }
            }

            return best;
        }

        private static Pick pickActive(Minecraft client, ActiveInteraction active) {
            if (active == null || client.level == null) {
                return null;
            }

            Entity entity = client.level.getEntity(active.trainId());
            if (!(entity instanceof TrainEntity train)) {
                return null;
            }

            Ray ray = ray(client);
            return ray == null ? null : pickTrain(train, ray, active.part());
        }

        private static Ray ray(Minecraft client) {
            Camera camera = client.gameRenderer.getMainCamera();
            if (camera == null) {
                return null;
            }

            Vec3 origin = camera.getPosition();
            Vec3 look = TrainCameraHandler.cursorRay(camera);
            if (look == null) {
                Vector3f lookVec = camera.getLookVector();
                look = new Vec3(lookVec.x(), lookVec.y(), lookVec.z());
            }

            if (look.lengthSqr() < 1.0e-9) {
                return null;
            }

            Vec3 dir = look.normalize().scale(maxDistance);
            return new Ray(origin, origin.add(dir), dir);
        }

        private static List<TrainEntity> candidates(Minecraft client, Ray ray) {
            if (client.player.getVehicle() instanceof TrainSeatEntity seat) {
                TrainEntity train = seat.getTrain();
                if (train != null) {
                    return List.of(train);
                }
            }

            AABB search = new AABB(ray.origin(), ray.end()).inflate(searchPadding);
            return new ArrayList<>(client.level.getEntitiesOfClass(TrainEntity.class, search));
        }

        private static Pick pickTrain(TrainEntity train, Ray ray, String requiredPart) {
            TrainModelRegistry.TrainModel model = TrainModelRegistry.get(train.getTrainType());
            if (model == null || model.body() == null) {
                return null;
            }

            Matrix4f toWorld = bodyMat(train, model);
            Matrix4f toLocal = new Matrix4f(toWorld).invert();
            Ray localRay = toRay(toLocal, ray);
            if (localRay == null) {
                return null;
            }

            ObjModel body = model.body();
            if (!hits(localRay, body.bounds())) {
                return null;
            }

            Pick best = null;
            for (ObjModel.Mesh mesh : body.meshes()) {
                String part = mesh.name();
                if (requiredPart != null && !requiredPart.equals(part)) {
                    continue;
                }

                if (!hits(localRay, mesh.bounds())) {
                    continue;
                }

                ObjModel.Bounds partBounds = body.partBounds().get(part);
                if (partBounds == null) {
                    continue;
                }

                for (ObjModel.Triangle triangle : mesh.triangles()) {
                    Double t = hit(localRay, triangle);
                    if (t == null) {
                        continue;
                    }

                    Vec3 localHit = localRay.origin().add(localRay.dir().scale(t));
                    Vec3 worldHit = toPos(toWorld, localHit);
                    if (worldHit == null) {
                        continue;
                    }

                    Pick pick = new Pick(
                            train.getId(),
                            part,
                            normalize(localHit.x, partBounds.minX(), partBounds.maxX()),
                            normalize(localHit.y, partBounds.minY(), partBounds.maxY()),
                            normalize(localHit.z, partBounds.minZ(), partBounds.maxZ()),
                            worldHit,
                            worldHit.distanceToSqr(ray.origin())
                    );
                    if (best == null || pick.distanceSq() < best.distanceSq()) {
                        best = pick;
                    }
                }
            }

            return best;
        }

        private static Matrix4f bodyMat(TrainEntity train, TrainModelRegistry.TrainModel model) {
            float partialTicks = 1.0f;
            PoseStack poseStack = new PoseStack();
            Vec3 trainPos = train.getPosition(partialTicks);
            poseStack.translate(trainPos.x, trainPos.y, trainPos.z);

            Vec3 bodyPos = null;
            float bodyYaw = train.getYRot();
            float bodyPitch = train.getXRot();

            TrainBogieEntity front = findBogieById(train, train.getFrontBogieEntityId());
            TrainBogieEntity rear = findBogieById(train, train.getRearBogieEntityId());
            if (front != null && rear != null) {
                Vec3 frontPos = front.getPosition(partialTicks);
                Vec3 rearPos = rear.getPosition(partialTicks);
                Vec3 center = frontPos.add(rearPos).scale(0.5);
                Vec3 direction = frontPos.subtract(rearPos);
                if (direction.lengthSqr() < 1.0e-9) {
                    direction = new Vec3(Mth.sin(-bodyYaw * Mth.DEG_TO_RAD), 0.0, Mth.cos(-bodyYaw * Mth.DEG_TO_RAD));
                }

                direction = direction.normalize();
                bodyYaw = JRMMath.getYawFromVector(direction);
                bodyPitch = JRMMath.getPitchFromVector(direction);
                Vec3 entityInterpolatedPos = train.getPosition(partialTicks);
                bodyPos = center.subtract(entityInterpolatedPos);
            }

            if (bodyPos != null) {
                poseStack.translate(bodyPos.x, bodyPos.y, bodyPos.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(bodyPitch));
            } else {
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
                float pitch = Mth.lerp(partialTicks, train.xRotO, train.getXRot());
                poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            }

            TrainDefinition def = train.getDefinition();
            RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();
            double railHeight = railModel != null ? railModel.railHeight() : 0.0;
            poseStack.translate(0.0, railHeight + def.trackHeightOffset(), 0.0);

            float heave = train.getBodyHeave(partialTicks);
            float roll = train.getBodyRoll(partialTicks);
            float extraPitch = train.getBodyPitch(partialTicks);
            float sway = train.getBodySway(partialTicks);
            float huntYaw = train.getBodyHuntYaw(partialTicks);

            double pivotY = def.suspensionPivotY();
            double pivotZ = def.suspensionPivotZ();
            poseStack.translate(sway, heave, pivotZ);
            poseStack.translate(0.0, pivotY, 0.0);
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll * Mth.RAD_TO_DEG));
            poseStack.mulPose(Axis.XP.rotationDegrees(extraPitch * Mth.RAD_TO_DEG));
            poseStack.mulPose(Axis.YP.rotationDegrees(huntYaw * Mth.RAD_TO_DEG));
            poseStack.translate(0.0, -pivotY, -pivotZ);

            ModelTransform transform = model.bodyTransform();
            ObjModel.Bounds bounds = model.body().bounds();
            Vec3 offset = transform.offset();
            Vec3 rotation = transform.rotation();
            Vec3 scale = transform.scale();

            poseStack.translate(offset.x, offset.y, offset.z);
            poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
            poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
            poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
            poseStack.translate(0.0, -bounds.minY(), 0.0);
            poseStack.scale((float) scale.x, (float) scale.y, (float) scale.z);
            return new Matrix4f(poseStack.last().pose());
        }

        private static TrainBogieEntity findBogieById(TrainEntity train, int bogieId) {
            if (bogieId == -1 || train.level() == null) {
                return null;
            }

            Entity entity = train.level().getEntity(bogieId);
            return entity instanceof TrainBogieEntity trainBogieEntity ? trainBogieEntity : null;
        }

        private static Ray toRay(Matrix4f matrix, Ray ray) {
            Vec3 origin = toPos(matrix, ray.origin());
            Vec3 end = toPos(matrix, ray.end());
            if (origin == null || end == null) {
                return null;
            }

            Vec3 dir = end.subtract(origin);
            return dir.lengthSqr() < 1.0e-9 ? null : new Ray(origin, end, dir);
        }

        private static Vec3 toPos(Matrix4f matrix, Vec3 vec) {
            Vector3f out = new Vector3f();
            matrix.transformPosition((float) vec.x, (float) vec.y, (float) vec.z, out);
            if (!Float.isFinite(out.x()) || !Float.isFinite(out.y()) || !Float.isFinite(out.z())) {
                return null;
            }

            return new Vec3(out.x(), out.y(), out.z());
        }

        private static boolean hits(Ray ray, ObjModel.Bounds bounds) {
            AABB box = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ());
            return box.contains(ray.origin()) || box.clip(ray.origin(), ray.end()).isPresent();
        }

        private static Double hit(Ray ray, ObjModel.Triangle triangle) {
            ObjModel.Vertex a = triangle.a();
            ObjModel.Vertex b = triangle.b();
            ObjModel.Vertex c = triangle.c();

            double e1x = b.x() - a.x();
            double e1y = b.y() - a.y();
            double e1z = b.z() - a.z();
            double e2x = c.x() - a.x();
            double e2y = c.y() - a.y();
            double e2z = c.z() - a.z();

            double px = ray.dir().y * e2z - ray.dir().z * e2y;
            double py = ray.dir().z * e2x - ray.dir().x * e2z;
            double pz = ray.dir().x * e2y - ray.dir().y * e2x;
            double det = e1x * px + e1y * py + e1z * pz;
            if (Math.abs(det) < 1.0e-9) {
                return null;
            }

            double invDet = 1.0 / det;
            double tx = ray.origin().x - a.x();
            double ty = ray.origin().y - a.y();
            double tz = ray.origin().z - a.z();
            double u = (tx * px + ty * py + tz * pz) * invDet;
            if (u < 0.0 || u > 1.0) {
                return null;
            }

            double qx = ty * e1z - tz * e1y;
            double qy = tz * e1x - tx * e1z;
            double qz = tx * e1y - ty * e1x;
            double v = (ray.dir().x * qx + ray.dir().y * qy + ray.dir().z * qz) * invDet;
            if (v < 0.0 || u + v > 1.0) {
                return null;
            }

            double t = (e2x * qx + e2y * qy + e2z * qz) * invDet;
            return t < 0.0 || t > 1.0 ? null : t;
        }

        private static double normalize(double value, double min, double max) {
            double size = max - min;
            if (Math.abs(size) < 1.0e-9) {
                return 0.5;
            }

            return Mth.clamp((value - min) / size, 0.0, 1.0);
        }
    }

    private record ActiveInteraction(int trainId, String part, double hitX, double hitY, double hitZ) {
    }

    private record Pick(int trainId, String part, double hitX, double hitY, double hitZ, Vec3 position, double distanceSq) {
    }

    private record Ray(Vec3 origin, Vec3 end, Vec3 dir) {
    }
}
