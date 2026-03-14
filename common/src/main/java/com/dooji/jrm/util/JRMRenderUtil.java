package com.dooji.jrm.util;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class JRMRenderUtil {
    public static void addLine(
            VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 firstPosition, Vec3 secondPosition,
            float red, float green, float blue, float alpha,
            int packedLight, int packedOverlay
    ) {
        Vec3 direction = secondPosition.subtract(firstPosition);
        double directionLength = direction.length();

        float normalX = 0.0f;
        float normalY = 1.0f;
        float normalZ = 0.0f;
        if (directionLength > 1e-6) {
            normalX = (float) (direction.x / directionLength);
            normalY = (float) (direction.y / directionLength);
            normalZ = (float) (direction.z / directionLength);
        }

        vertexConsumer.addVertex(pose, (float) firstPosition.x, (float) firstPosition.y, (float) firstPosition.z)
                .setColor(red, green, blue, alpha)
                .setNormal(pose, normalX, normalY, normalZ)
                .setLight(packedLight)
                .setOverlay(packedOverlay);

        vertexConsumer.addVertex(pose, (float) secondPosition.x, (float) secondPosition.y, (float) secondPosition.z)
                .setColor(red, green, blue, alpha)
                .setNormal(pose, normalX, normalY, normalZ)
                .setLight(packedLight)
                .setOverlay(packedOverlay);
    }

    public static void addQuad(
            VertexConsumer vertexConsumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
            float x1, float y1, float z1, float x2,
            float y2, float z2, float x3, float y3,
            float z3, float x4, float y4, float z4,
            float normalX, float normalY, float normalZ, float textureU0,
            float textureV0, float textureU1, float textureV1, int packedLight,
            int packedOverlay
    ) {
        Matrix4f matrix = pose.pose();

        float spriteU0 = Mth.lerp(textureU0, sprite.getU0(), sprite.getU1());
        float spriteV0 = Mth.lerp(textureV0, sprite.getV0(), sprite.getV1());
        float spriteU1 = Mth.lerp(textureU1, sprite.getU0(), sprite.getU1());
        float spriteV1 = Mth.lerp(textureV1, sprite.getV0(), sprite.getV1());

        addQuadFace(
                vertexConsumer, matrix, spriteU0, spriteV0,
                spriteU1, spriteV1, x1, y1,
                z1, x2, y2, z2,
                x3, y3, z3, x4,
                y4, z4, normalX, normalY,
                normalZ, packedLight, packedOverlay
        );

        addQuadFace(
                vertexConsumer, matrix, spriteU0, spriteV0,
                spriteU1, spriteV1, x4, y4,
                z4, x3, y3, z3,
                x2, y2, z2, x1,
                y1, z1, -normalX, -normalY,
                -normalZ, packedLight, packedOverlay
        );
    }

    private static void addQuadFace(
            VertexConsumer vertexConsumer, Matrix4f matrix, float spriteU0, float spriteV0,
            float spriteU1, float spriteV1, float x1, float y1,
            float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4,
            float y4, float z4, float normalX, float normalY,
            float normalZ, int packedLight, int packedOverlay
    ) {
        vertexConsumer.addVertex(matrix, x1, y1, z1)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(spriteU0, spriteV0)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);

        vertexConsumer.addVertex(matrix, x2, y2, z2)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(spriteU1, spriteV0)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);

        vertexConsumer.addVertex(matrix, x3, y3, z3)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(spriteU1, spriteV1)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);

        vertexConsumer.addVertex(matrix, x4, y4, z4)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(spriteU0, spriteV1)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);
    }

    public static void addTriangle(
            VertexConsumer vertexConsumer, PoseStack.Pose pose, float x1, float y1,
            float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float textureU1,
            float textureV1, float textureU2, float textureV2, float textureU3,
            float textureV3, float normalX, float normalY, float normalZ,
            int packedLight, int packedOverlay
    ) {
        Matrix4f matrix = pose.pose();

        vertexConsumer.addVertex(matrix, x1, y1, z1)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(textureU1, textureV1)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);

        vertexConsumer.addVertex(matrix, x2, y2, z2)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(textureU2, textureV2)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);

        vertexConsumer.addVertex(matrix, x3, y3, z3)
                .setColor(1.0f, 1.0f, 1.0f, 1.0f)
                .setUv(textureU3, textureV3)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(normalX, normalY, normalZ);
    }
}
