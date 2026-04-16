package com.dooji.jrm.client.obj;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ObjRenderer {
    private static final Map<ResourceLocation, RenderType> cutoutRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> cutoutNoCullRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> additiveRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> additiveNoCullRenderTypes = new HashMap<>();

    public static void render(ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, false);
    }

    public static void render(ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay, boolean backfaceCulling) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, backfaceCulling, null, null, null, null, null, null, null, null, null, null);
    }

    public static void render(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Map<String, ObjTransform> transforms, Map<String, Float> emissive
    ) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, null, null, null, transforms, emissive, null, null);
    }

    public static void render(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive
    ) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, null, null, transforms, emissive, null, null);
    }

    public static void render(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Set<String> additiveMaterials, Set<String> hiddenParts, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive
    ) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, additiveMaterials, hiddenParts, transforms, emissive, null, null);
    }

    public static void render(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Set<String> additiveMaterials, Set<String> hiddenParts, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive, Map<String, ResourceLocation> materialTextures, Set<String> screenMaterials
    ) {
        PoseStack.Pose pose = poseStack.last();
        boolean filterParts = includeParts != null && !includeParts.isEmpty();
        boolean filterMaterials = includeMaterials != null && !includeMaterials.isEmpty();

        for (ObjModel.Mesh mesh : model.meshes()) {
            if (filterParts && !includeParts.contains(mesh.name())) {
                continue;
            }

            if (hiddenParts != null && hiddenParts.contains(mesh.name())) {
                continue;
            }

            if (filterMaterials && !includeMaterials.contains(mesh.material())) {
                continue;
            }

            Vec3 offset = offsets != null ? offsets.get(mesh.name()) : null;
            ObjTransform transform = transforms != null ? transforms.get(mesh.name()) : null;
            boolean hasOffset = offset != null && (offset.x != 0.0 || offset.y != 0.0 || offset.z != 0.0);
            boolean hasTransform = transform != null && (transform.hasOffset() || transform.hasRotation());

            if (hasOffset || hasTransform) {
                poseStack.pushPose();

                if (hasTransform) {
                    Vec3 pivot = transform.pivot();
                    if (transform.hasRotation()) {
                        Vec3 rotation = transform.rotationDeg();
                        poseStack.translate(pivot.x, pivot.y, pivot.z);
                        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
                        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
                        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
                        poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
                    }

                    Vec3 transformOffset = transform.offset();
                    if (transformOffset.x != 0.0 || transformOffset.y != 0.0 || transformOffset.z != 0.0) {
                        poseStack.translate(transformOffset.x, transformOffset.y, transformOffset.z);
                    }
                }

                if (hasOffset) {
                    poseStack.translate(offset.x, offset.y, offset.z);
                }

                pose = poseStack.last();
            }

            boolean additive = additiveMaterials != null && additiveMaterials.contains(mesh.material());
            ResourceLocation texture = materialTextures != null ? materialTextures.getOrDefault(mesh.material(), mesh.texture()) : mesh.texture();
            RenderType renderType = resolveRenderType(texture, backfaceCulling, additive);
            VertexConsumer vertexConsumer = bufferSource.getBuffer(renderType);

            int tint = tints != null && tints.containsKey(mesh.name()) ? tints.get(mesh.name()) : model.materialColor(mesh.material());
            float red = ((tint >> 16) & 0xFF) / 255.0f;
            float green = ((tint >> 8) & 0xFF) / 255.0f;
            float blue = (tint & 0xFF) / 255.0f;

            int meshLight = packedLight;
            if ((emissive != null && emissive.getOrDefault(mesh.name(), 0.0f) > 0.5f) || (screenMaterials != null && screenMaterials.contains(mesh.material()))) {
                meshLight = LightTexture.FULL_BRIGHT;
            }

            for (ObjModel.Triangle triangle : mesh.triangles()) {
                addVertex(vertexConsumer, pose, triangle.a(), meshLight, packedOverlay, red, green, blue);
                addVertex(vertexConsumer, pose, triangle.b(), meshLight, packedOverlay, red, green, blue);
                addVertex(vertexConsumer, pose, triangle.c(), meshLight, packedOverlay, red, green, blue);
                addVertex(vertexConsumer, pose, triangle.c(), meshLight, packedOverlay, red, green, blue);
            }

            if (hasOffset || hasTransform) {
                poseStack.popPose();
                pose = poseStack.last();
            }
        }
    }

    private static RenderType resolveRenderType(ResourceLocation texture, boolean backfaceCulling, boolean additive) {
        if (additive) {
            if (backfaceCulling) {
                return additiveRenderTypes.computeIfAbsent(texture, ObjRenderTypes::entityAdditive);
            }

            return additiveNoCullRenderTypes.computeIfAbsent(texture, ObjRenderTypes::entityAdditiveNoCull);
        }

        if (backfaceCulling) {
            return cutoutRenderTypes.computeIfAbsent(texture, RenderType::entityCutout);
        }

        return cutoutNoCullRenderTypes.computeIfAbsent(texture, RenderType::entityCutoutNoCull);
    }

    private static void addVertex(
            VertexConsumer vertexConsumer, PoseStack.Pose pose,
            ObjModel.Vertex vertex, int packedLight, int packedOverlay,
            float red, float green, float blue
    ) {
        vertexConsumer.addVertex(pose, vertex.x(), vertex.y(), vertex.z())
                .setColor(red, green, blue, 1.0f)
                .setUv(vertex.u(), vertex.v())
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(pose, vertex.nx(), vertex.ny(), vertex.nz());
    }
}
