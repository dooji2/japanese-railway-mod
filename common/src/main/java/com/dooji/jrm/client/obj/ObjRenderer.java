package com.dooji.jrm.client.obj;

import com.dooji.jrm.client.render.cache.ObjStaticRenderCache;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public class ObjRenderer {
    private static final Map<ResourceLocation, RenderType> cutoutRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> cutoutNoCullRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> translucentRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> translucentCullRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> additiveRenderTypes = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> additiveNoCullRenderTypes = new HashMap<>();
    private static final Map<FullBrightRenderTypeKey, RenderType> fullBrightRenderTypes = new HashMap<>();

    public static void render(ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, ObjRenderOptions.DEFAULT);
    }

    public static void render(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, ObjRenderOptions options
    ) {
        render(model, poseStack, bufferSource, packedLight, packedOverlay, options, 1.0f);
    }

    public static void render(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, ObjRenderOptions options, float opacity
    ) {
        ObjRenderOptions resolvedOptions = options != null ? options : ObjRenderOptions.DEFAULT;
        opacity = Mth.clamp(opacity, 0.0f, 1.0f);
        PoseStack.Pose pose = poseStack.last();
        Matrix4f poseMat = pose.pose();
        Vector3f pos = new Vector3f();
        Vector3f normal = new Vector3f();
        boolean filterParts = resolvedOptions.includeParts() != null && !resolvedOptions.includeParts().isEmpty();
        boolean filterMaterials = resolvedOptions.includeMaterials() != null && !resolvedOptions.includeMaterials().isEmpty();

        for (ObjModel.PreparedMesh mesh : model.preparedMeshes()) {
            if (filterParts && !resolvedOptions.includeParts().contains(mesh.name())) {
                continue;
            }

            if (resolvedOptions.hiddenParts() != null && resolvedOptions.hiddenParts().contains(mesh.name())) {
                continue;
            }

            if (filterMaterials && !resolvedOptions.includeMaterials().contains(mesh.material())) {
                continue;
            }

            Vec3 offset = resolveOffset(resolvedOptions, mesh);
            ObjTransform transform = resolvedOptions.transforms() != null ? resolvedOptions.transforms().get(mesh.name()) : null;
            boolean hasOffset = offset != null && (offset.x != 0.0 || offset.y != 0.0 || offset.z != 0.0);
            boolean hasTransform = transform != null && (transform.hasOffset() || transform.hasRotation());

            if (hasOffset || hasTransform) {
                poseStack.pushPose();

                if (hasTransform) {
                    Vec3 pivot = transform.pivot();
                    if (transform.hasRotation()) {
                        poseStack.translate(pivot.x, pivot.y, pivot.z);
                        if (transform.hasAxisRotation()) {
                            Vec3 axis = transform.axis();
                            poseStack.mulPose(new Quaternionf().rotationAxis((float) (transform.axisRotationDeg() * Mth.DEG_TO_RAD), (float) axis.x, (float) axis.y, (float) axis.z));
                        } else {
                            Vec3 rotation = transform.rotationDeg();
                            poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
                            poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
                            poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
                        }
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
                poseMat = pose.pose();
            }

            boolean additive = resolvedOptions.additiveMaterials() != null && resolvedOptions.additiveMaterials().contains(mesh.material());
            float alpha = Mth.clamp(mesh.materialOpacity() * opacity, 0.0f, 1.0f);
            boolean forcedTranslucent = resolvedOptions.translucentMaterials() != null && resolvedOptions.translucentMaterials().contains(mesh.material());
            boolean translucent = forcedTranslucent || alpha < 1.0f;
            if (alpha <= 0.0f) {
                if (hasOffset || hasTransform) {
                    poseStack.popPose();
                    pose = poseStack.last();
                }

                continue;
            }

            boolean fullBright = (resolvedOptions.fullBrightParts() != null && resolvedOptions.fullBrightParts().contains(mesh.name()))
                    || (resolvedOptions.fullBrightMaterials() != null && resolvedOptions.fullBrightMaterials().contains(mesh.material()));
            ResourceLocation texture = resolvedOptions.materialTextures() != null ? resolvedOptions.materialTextures().getOrDefault(mesh.material(), mesh.texture()) : mesh.texture();
            RenderType renderType = resolveRenderType(texture, resolvedOptions.backfaceCulling(), additive, translucent, fullBright);
            VertexConsumer vertexConsumer = bufferSource.getBuffer(renderType);

            int tint = mesh.materialColor();
            if (resolvedOptions.tints() != null) {
                tint = resolvedOptions.tints().getOrDefault(mesh.name(), resolvedOptions.tints().getOrDefault(mesh.material(), tint));
            }
            int red = FastColor.ARGB32.red(tint);
            int green = FastColor.ARGB32.green(tint);
            int blue = FastColor.ARGB32.blue(tint);
            int alphaByte = (int) (alpha * 255.0f);

            int meshLight = packedLight;
            float screenBrightness = 0.0f;
            if (resolvedOptions.screenBrightness() != null) {
                screenBrightness = Mth.clamp(resolvedOptions.screenBrightness().getOrDefault(mesh.material(), 0.0f), 0.0f, 1.0f);
            }

            boolean emissiveRender = fullBright
                    || (resolvedOptions.emissive() != null && resolvedOptions.emissive().getOrDefault(mesh.name(), 0.0f) > 0.5f)
                    || (resolvedOptions.emissive() != null && resolvedOptions.emissive().getOrDefault(mesh.material(), 0.0f) > 0.5f)
                    || screenBrightness >= 1.0f;
            if (emissiveRender) {
                meshLight = LightTexture.FULL_BRIGHT;
            } else if (screenBrightness > 0.0f) {
                int block = Math.round(Mth.lerp(screenBrightness, LightTexture.block(packedLight), LightTexture.block(LightTexture.FULL_BRIGHT)));
                int sky = Math.round(Mth.lerp(screenBrightness, LightTexture.sky(packedLight), LightTexture.sky(LightTexture.FULL_BRIGHT)));
                meshLight = LightTexture.pack(block, sky);
            }

            float[] vertexData = mesh.vertexData();
            for (int vertexIndex = 0; vertexIndex < vertexData.length;) {
                addVertex(
                        vertexConsumer,
                        poseMat,
                        pose,
                        pos,
                        normal,
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        vertexData[vertexIndex++],
                        meshLight,
                        packedOverlay,
                        red,
                        green,
                        blue,
                        alphaByte,
                        emissiveRender,
                        resolvedOptions.ambientLighting()
                );
            }

            if (hasOffset || hasTransform) {
                poseStack.popPose();
                pose = poseStack.last();
                poseMat = pose.pose();
            }
        }
    }

    public static void renderOptimized(
            ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            int packedOverlay, ObjRenderOptions options
    ) {
        ObjRenderGroups renderGroups = ObjRenderGroups.create(model, options);
        if (renderGroups.hasCached()) {
            if (!ObjStaticRenderCache.renderStatic(model, poseStack, packedLight, packedOverlay, renderGroups.cachedOptions())) {
                render(model, poseStack, bufferSource, packedLight, packedOverlay, renderGroups.cachedOptions());
            }
        }

        if (renderGroups.hasDirect()) {
            render(model, poseStack, bufferSource, packedLight, packedOverlay, renderGroups.directOptions());
        }
    }

    public static void renderDeformed(ObjModel model, ObjModel.Mesh mesh, Iterable<ObjModel.Triangle> triangles, PoseStack.Pose pose, MultiBufferSource bufferSource, int packedLight, int packedOverlay, boolean backfaceCulling, Function<ObjModel.Vertex, DeformedVertex> deformer) {
        int tint = model.materialColor(mesh.material());
        int red = FastColor.ARGB32.red(tint);
        int green = FastColor.ARGB32.green(tint);
        int blue = FastColor.ARGB32.blue(tint);
        float opacity = Mth.clamp(model.materialOpacity(mesh.material()), 0.0f, 1.0f);
        if (opacity <= 0.0f) {
            return;
        }

        VertexConsumer vertices = bufferSource.getBuffer(resolveRenderType(mesh.texture(), backfaceCulling, false, opacity < 1.0f, false));
        for (ObjModel.Triangle triangle : triangles) {
            DeformedVertex a = deformer.apply(triangle.a());
            DeformedVertex b = deformer.apply(triangle.b());
            DeformedVertex c = deformer.apply(triangle.c());
            Vec3 cross = b.position().subtract(a.position()).cross(c.position().subtract(a.position()));
            double lengthSqr = cross.lengthSqr();
            if (lengthSqr < 1.0e-12) {
                continue;
            }

            double length = Math.sqrt(lengthSqr);
            Vec3 normal = new Vec3(cross.x / length, cross.y / length, cross.z / length);
            deformedVertex(vertices, pose, a, normal, packedLight, packedOverlay, red, green, blue, opacity);
            deformedVertex(vertices, pose, b, normal, packedLight, packedOverlay, red, green, blue, opacity);
            deformedVertex(vertices, pose, c, normal, packedLight, packedOverlay, red, green, blue, opacity);
            deformedVertex(vertices, pose, c, normal, packedLight, packedOverlay, red, green, blue, opacity);
        }
    }

    private static void deformedVertex(VertexConsumer vertices, PoseStack.Pose pose, DeformedVertex vertex, Vec3 normal, int light, int overlay, int red, int green, int blue, float opacity) {
        vertices.addVertex(pose, (float) vertex.position().x, (float) vertex.position().y, (float) vertex.position().z)
                .setColor(red, green, blue, (int) (opacity * 255.0f))
                .setUv(vertex.u(), vertex.v()).setOverlay(overlay).setLight(light)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    public static void renderBoundsHighlight(ObjModel model, PoseStack poseStack, MultiBufferSource bufferSource, float red, float green, float blue, float alpha) {
        ObjModel.Bounds bounds = model.bounds();
        DebugRenderer.renderFilledBox(poseStack, bufferSource, new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()), red, green, blue, alpha);
    }

    private static RenderType resolveRenderType(ResourceLocation texture, boolean backfaceCulling, boolean additive, boolean translucent, boolean fullBright) {
        if (fullBright) {
            FullBrightRenderTypeKey key = new FullBrightRenderTypeKey(texture, backfaceCulling);
            return fullBrightRenderTypes.computeIfAbsent(key, ignored -> ObjRenderTypes.fullBright(texture, backfaceCulling));
        }

        if (additive) {
            if (backfaceCulling) {
                return additiveRenderTypes.computeIfAbsent(texture, ObjRenderTypes::entityAdditive);
            }

            return additiveNoCullRenderTypes.computeIfAbsent(texture, ObjRenderTypes::entityAdditiveNoCull);
        }

        if (translucent) {
            if (backfaceCulling) {
                return translucentRenderTypes.computeIfAbsent(texture, RenderType::entityNoOutline);
            }

            return translucentRenderTypes.computeIfAbsent(texture, ignored -> RenderType.entityTranslucent(texture, false));
        }

        if (backfaceCulling) {
            return cutoutRenderTypes.computeIfAbsent(texture, RenderType::entityCutout);
        }

        return cutoutNoCullRenderTypes.computeIfAbsent(texture, RenderType::entityCutoutNoCull);
    }

    private static Vec3 resolveOffset(ObjRenderOptions options, ObjModel.PreparedMesh mesh) {
        if (options.offsets() == null || options.offsets().isEmpty()) {
            return null;
        }

        Vec3 offset = options.offsets().get(mesh.name());
        if (offset != null) {
            return offset;
        }

        return options.offsets().get(mesh.material());
    }

    private static void addVertex(
            VertexConsumer vertexConsumer, Matrix4f poseMat, PoseStack.Pose pose,
            Vector3f pos, Vector3f normal, float x, float y, float z,
            float u, float v, float nx, float ny, float nz,
            int packedLight, int packedOverlay, int red, int green, int blue, int alpha, boolean emissiveRender, boolean ambientLighting
    ) {
        poseMat.transformPosition(x, y, z, pos);
        if (emissiveRender) {
            normal.set(0.0f, 1.0f, 0.0f);
        } else {
            pose.transformNormal(nx, ny, nz, normal);
            if (ambientLighting) {
                normal.add(0.0f, -0.5f, 0.0f).normalize();
            }
        }

        vertexConsumer.addVertex(pos.x(), pos.y(), pos.z())
                .setColor(red, green, blue, alpha)
                .setUv(u, v)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normal.x(), normal.y(), normal.z());
    }

    public record DeformedVertex(Vec3 position, float u, float v) {}

    public record ObjRenderOptions(
            boolean backfaceCulling,
            Map<String, Vec3> offsets,
            Map<String, Integer> tints,
            Set<String> includeParts,
            Set<String> includeMaterials,
            Set<String> additiveMaterials,
            Set<String> translucentMaterials,
            Set<String> hiddenParts,
            Map<String, ObjTransform> transforms,
            Map<String, Float> emissive,
            Map<String, ResourceLocation> materialTextures,
            Map<String, Float> screenBrightness,
            Set<String> screenMaterials,
            Set<String> fullBrightParts,
            Set<String> fullBrightMaterials,
            boolean ambientLighting
    ) {
        public static final ObjRenderOptions DEFAULT = builder().build();

        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private boolean backfaceCulling;
            private Map<String, Vec3> offsets;
            private Map<String, Integer> tints;
            private Set<String> includeParts;
            private Set<String> includeMaterials;
            private Set<String> additiveMaterials;
            private Set<String> translucentMaterials;
            private Set<String> hiddenParts;
            private Map<String, ObjTransform> transforms;
            private Map<String, Float> emissive;
            private Map<String, ResourceLocation> materialTextures;
            private Map<String, Float> screenBrightness;
            private Set<String> screenMaterials;
            private Set<String> fullBrightParts;
            private Set<String> fullBrightMaterials;
            private boolean ambientLighting;

            private Builder() {
            }

            public Builder backfaceCulling(boolean backfaceCulling) {
                this.backfaceCulling = backfaceCulling;
                return this;
            }

            public Builder offsets(Map<String, Vec3> offsets) {
                this.offsets = offsets;
                return this;
            }

            public Builder tints(Map<String, Integer> tints) {
                this.tints = tints;
                return this;
            }

            public Builder includeParts(Set<String> includeParts) {
                this.includeParts = includeParts;
                return this;
            }

            public Builder includeMaterials(Set<String> includeMaterials) {
                this.includeMaterials = includeMaterials;
                return this;
            }

            public Builder additiveMaterials(Set<String> additiveMaterials) {
                this.additiveMaterials = additiveMaterials;
                return this;
            }

            public Builder translucentMaterials(Set<String> translucentMaterials) {
                this.translucentMaterials = translucentMaterials;
                return this;
            }

            public Builder hiddenParts(Set<String> hiddenParts) {
                this.hiddenParts = hiddenParts;
                return this;
            }

            public Builder transforms(Map<String, ObjTransform> transforms) {
                this.transforms = transforms;
                return this;
            }

            public Builder emissive(Map<String, Float> emissive) {
                this.emissive = emissive;
                return this;
            }

            public Builder materialTextures(Map<String, ResourceLocation> materialTextures) {
                this.materialTextures = materialTextures;
                return this;
            }

            public Builder screenBrightness(Map<String, Float> screenBrightness) {
                this.screenBrightness = screenBrightness;
                return this;
            }

            public Builder screenMaterials(Set<String> screenMaterials) {
                this.screenMaterials = screenMaterials;
                return this;
            }

            public Builder fullBrightParts(Set<String> fullBrightParts) {
                this.fullBrightParts = fullBrightParts;
                return this;
            }

            public Builder fullBrightMaterials(Set<String> fullBrightMaterials) {
                this.fullBrightMaterials = fullBrightMaterials;
                return this;
            }

            public Builder ambientLighting(boolean ambientLighting) {
                this.ambientLighting = ambientLighting;
                return this;
            }

            public ObjRenderOptions build() {
                return new ObjRenderOptions(
                        backfaceCulling,
                        offsets,
                        tints,
                        includeParts,
                        includeMaterials,
                        additiveMaterials,
                        translucentMaterials,
                        hiddenParts,
                        transforms,
                        emissive,
                        materialTextures,
                        screenBrightness,
                        screenMaterials,
                        fullBrightParts,
                        fullBrightMaterials,
                        ambientLighting
                );
            }
        }
    }

    private record FullBrightRenderTypeKey(ResourceLocation texture, boolean backfaceCulling) {}
}
