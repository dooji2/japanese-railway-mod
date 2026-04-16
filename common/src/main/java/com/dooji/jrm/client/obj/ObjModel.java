package com.dooji.jrm.client.obj;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ObjModel {
    private static final ResourceLocation defaultTexture = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private final List<Vec3> positions;
    private final List<Vec2> uvs;
    private final List<Vec3> normals;
    private final List<Face> faces;
    private final List<Mesh> meshes;
    private final Bounds bounds;
    private final Map<String, Bounds> partBounds;
    private final Map<String, Bounds> materialBounds;
    private final Map<String, List<String>> materialMeshes;
    private final Map<String, Integer> materialColors;

    private ObjModel(
            List<Vec3> positions, List<Vec2> uvs, List<Vec3> normals, List<Face> faces,
            List<Mesh> meshes, Bounds bounds, Map<String, Bounds> partBounds,
            Map<String, Bounds> materialBounds, Map<String, List<String>> materialMeshes,
            Map<String, Integer> materialColors
    ) {
        this.positions = positions;
        this.uvs = uvs;
        this.normals = normals;
        this.faces = faces;
        this.meshes = meshes;
        this.bounds = bounds;
        this.partBounds = partBounds;
        this.materialBounds = materialBounds;
        this.materialMeshes = materialMeshes;
        this.materialColors = materialColors;
    }

    public static ObjModel load(ResourceManager resourceManager, ResourceLocation objId, ResourceLocation mtlId) {
        try (InputStream stream = resourceManager.getResource(objId).orElseThrow().open()) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream));

            List<Vec3> loadedPositions = new ArrayList<>();
            List<Vec2> loadedUvs = new ArrayList<>();
            List<Vec3> loadedNormals = new ArrayList<>();
            List<Face> loadedFaces = new ArrayList<>();

            Map<String, ObjMtl.MaterialInfo> materials = ObjMtl.load(resourceManager, mtlId);

            List<float[]> rawPositions = new ArrayList<>();
            List<Vec2> rawUvs = new ArrayList<>();
            List<Vec3> rawNormals = new ArrayList<>();
            List<RawFace> rawFaces = new ArrayList<>();
            Map<String, List<Triangle>> trianglesByMeshAndMaterial = new LinkedHashMap<>();

            String currentMaterial = "default";
            String currentObjectName = "";

            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                if (line.startsWith("v ")) {
                    String[] tokens = line.split("\\s+");
                    if (tokens.length >= 4) {
                        float x = Float.parseFloat(tokens[1]);
                        float y = Float.parseFloat(tokens[2]);
                        float z = Float.parseFloat(tokens[3]);

                        rawPositions.add(new float[]{x, y, z});
                        loadedPositions.add(new Vec3(x, y, z));
                    }
                    continue;
                }

                if (line.startsWith("vt ")) {
                    String[] tokens = line.split("\\s+");
                    if (tokens.length >= 3) {
                        float u = Float.parseFloat(tokens[1]);
                        float v = 1.0f - Float.parseFloat(tokens[2]);

                        rawUvs.add(new Vec2(u, v));
                        loadedUvs.add(new Vec2(u, v));
                    }
                    continue;
                }

                if (line.startsWith("vn ")) {
                    String[] tokens = line.split("\\s+");
                    if (tokens.length >= 4) {
                        float x = Float.parseFloat(tokens[1]);
                        float y = Float.parseFloat(tokens[2]);
                        float z = Float.parseFloat(tokens[3]);

                        rawNormals.add(new Vec3(x, y, z));
                        loadedNormals.add(new Vec3(x, y, z));
                    }
                    continue;
                }

                if (line.startsWith("o ") || line.startsWith("g ")) {
                    String[] tokens = line.split("\\s+");
                    if (tokens.length >= 2) {
                        currentObjectName = tokens[1];
                    }
                    continue;
                }

                if (line.startsWith("usemtl ")) {
                    String[] tokens = line.split("\\s+");
                    if (tokens.length >= 2) {
                        currentMaterial = tokens[1];
                    }
                    continue;
                }

                if (line.startsWith("f ")) {
                    String[] tokens = line.split("\\s+");
                    if (tokens.length >= 4) {
                        int[][] rawIndices = new int[tokens.length - 1][3];
                        List<Integer> vertexIndices = new ArrayList<>();
                        List<Integer> uvIndices = new ArrayList<>();
                        List<Integer> normalIndices = new ArrayList<>();

                        for (int tokenIndex = 1; tokenIndex < tokens.length; tokenIndex++) {
                            String[] vertexTokens = tokens[tokenIndex].split("/", -1);
                            rawIndices[tokenIndex - 1][0] = parseRawIndex(vertexTokens, 0);
                            rawIndices[tokenIndex - 1][1] = parseRawIndex(vertexTokens, 1);
                            rawIndices[tokenIndex - 1][2] = parseRawIndex(vertexTokens, 2);

                            int resolvedVertexIndex = resolveIndex(rawIndices[tokenIndex - 1][0], rawPositions.size());
                            int resolvedUvIndex = resolveIndex(rawIndices[tokenIndex - 1][1], rawUvs.size());
                            int resolvedNormalIndex = resolveIndex(rawIndices[tokenIndex - 1][2], rawNormals.size());

                            if (resolvedVertexIndex >= 0) {
                                vertexIndices.add(resolvedVertexIndex);
                                uvIndices.add(resolvedUvIndex);
                                normalIndices.add(resolvedNormalIndex);
                            }
                        }

                        if (vertexIndices.size() >= 3) {
                            loadedFaces.add(new Face(vertexIndices, uvIndices, normalIndices, currentMaterial));
                            rawFaces.add(new RawFace(currentMaterial, currentObjectName, rawIndices));
                        }
                    }
                }
            }

            for (RawFace rawFace : rawFaces) {
                int[][] resolvedIndices = resolveIndices(rawFace.indices, rawPositions.size(), rawUvs.size(), rawNormals.size());
                for (int triangleIndex = 0; triangleIndex < resolvedIndices.length - 2; triangleIndex++) {
                    int[] indexA = resolvedIndices[0];
                    int[] indexB = resolvedIndices[triangleIndex + 1];
                    int[] indexC = resolvedIndices[triangleIndex + 2];

                    Vertex vertexA = buildVertex(rawPositions, rawUvs, rawNormals, indexA);
                    Vertex vertexB = buildVertex(rawPositions, rawUvs, rawNormals, indexB);
                    Vertex vertexC = buildVertex(rawPositions, rawUvs, rawNormals, indexC);

                    boolean hasNormalA = indexA[2] >= 0 && indexA[2] < rawNormals.size();
                    boolean hasNormalB = indexB[2] >= 0 && indexB[2] < rawNormals.size();
                    boolean hasNormalC = indexC[2] >= 0 && indexC[2] < rawNormals.size();
                    if (!(hasNormalA && hasNormalB && hasNormalC)) {
                        Vector3f computedNormal = faceNormal(vertexA, vertexB, vertexC);
                        vertexA = new Vertex(vertexA.x(), vertexA.y(), vertexA.z(), vertexA.u(), vertexA.v(), computedNormal.x(), computedNormal.y(), computedNormal.z());
                        vertexB = new Vertex(vertexB.x(), vertexB.y(), vertexB.z(), vertexB.u(), vertexB.v(), computedNormal.x(), computedNormal.y(), computedNormal.z());
                        vertexC = new Vertex(vertexC.x(), vertexC.y(), vertexC.z(), vertexC.u(), vertexC.v(), computedNormal.x(), computedNormal.y(), computedNormal.z());
                    }

                    String meshName = rawFace.objectName == null || rawFace.objectName.isEmpty() ? rawFace.material : rawFace.objectName;
                    String meshMaterialKey = meshName + "\u0000" + rawFace.material;
                    trianglesByMeshAndMaterial.computeIfAbsent(meshMaterialKey, ignored -> new ArrayList<>()).add(new Triangle(vertexA, vertexB, vertexC));
                }
            }

            List<Mesh> loadedMeshes = new ArrayList<>();
            Map<String, Bounds> loadedMaterialBounds = new LinkedHashMap<>();
            Map<String, Bounds> loadedPartBounds = new LinkedHashMap<>();
            Map<String, Integer> loadedMaterialColors = new LinkedHashMap<>();

            for (Map.Entry<String, List<Triangle>> entry : trianglesByMeshAndMaterial.entrySet()) {
                String meshAndMaterial = entry.getKey();
                int separatorIndex = meshAndMaterial.indexOf('\u0000');

                String meshName = separatorIndex >= 0 ? meshAndMaterial.substring(0, separatorIndex) : meshAndMaterial;
                String materialName = separatorIndex >= 0 ? meshAndMaterial.substring(separatorIndex + 1) : meshAndMaterial;

                Bounds meshBounds = computeTriangleBounds(entry.getValue());
                ObjMtl.MaterialInfo materialInfo = materials.get(materialName);
                ResourceLocation texture = materialInfo != null && materialInfo.texture() != null ? materialInfo.texture() : defaultTexture;
                int materialColor = materialInfo != null ? materialInfo.color() : 0xFFFFFF;

                loadedMeshes.add(new Mesh(meshName, materialName, texture, List.copyOf(entry.getValue()), meshBounds));
                loadedMaterialBounds.put(materialName, mergeBounds(loadedMaterialBounds.get(materialName), meshBounds));
                loadedPartBounds.put(meshName, mergeBounds(loadedPartBounds.get(meshName), meshBounds));
                loadedMaterialColors.put(materialName, materialColor);
            }

            Bounds loadedBounds = computeBounds(rawPositions);
            Map<String, List<String>> loadedMaterialMeshes = new LinkedHashMap<>();
            for (Mesh mesh : loadedMeshes) {
                loadedMaterialMeshes.computeIfAbsent(mesh.material(), ignored -> new ArrayList<>()).add(mesh.name());
            }

            Map<String, List<String>> frozenMaterialMeshes = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> entry : loadedMaterialMeshes.entrySet()) {
                frozenMaterialMeshes.put(entry.getKey(), List.copyOf(entry.getValue()));
            }

            return new ObjModel(
                    List.copyOf(loadedPositions),
                    List.copyOf(loadedUvs),
                    List.copyOf(loadedNormals),
                    List.copyOf(loadedFaces),
                    List.copyOf(loadedMeshes),
                    loadedBounds,
                    Map.copyOf(loadedPartBounds),
                    Map.copyOf(loadedMaterialBounds),
                    Map.copyOf(frozenMaterialMeshes),
                    Map.copyOf(loadedMaterialColors)
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay);
    }

    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, boolean backfaceCulling) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, null, null, null, null);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, null, null, null);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, null, null);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Map<String, ObjTransform> transforms, Map<String, Float> emissive
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, transforms, emissive);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, transforms, emissive);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Set<String> additiveMaterials, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, additiveMaterials, null, transforms, emissive);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Set<String> additiveMaterials, Set<String> hiddenParts, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, additiveMaterials, hiddenParts, transforms, emissive);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Set<String> additiveMaterials, Set<String> hiddenParts, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive, Map<String, ResourceLocation> materialTextures
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, additiveMaterials, hiddenParts, transforms, emissive, materialTextures, null);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, boolean backfaceCulling, Map<String, Vec3> offsets,
            Map<String, Integer> tints, Set<String> includeParts,
            Set<String> includeMaterials, Set<String> additiveMaterials, Set<String> hiddenParts, Map<String, ObjTransform> transforms,
            Map<String, Float> emissive, Map<String, ResourceLocation> materialTextures, Set<String> screenMaterials
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, backfaceCulling, offsets, tints, includeParts, includeMaterials, additiveMaterials, hiddenParts, transforms, emissive, materialTextures, screenMaterials);
    }

    public int materialColor(String material) {
        return materialColors.getOrDefault(material, 0xFFFFFF);
    }

    public Bounds bounds() {
        return bounds;
    }

    public Map<String, Bounds> partBounds() {
        return partBounds;
    }

    public Map<String, Bounds> materialBounds() {
        return materialBounds;
    }

    public Map<String, List<String>> materialMeshes() {
        return materialMeshes;
    }

    public Bounds resolveAnchorBounds(String prefix) {
        if (prefix == null || prefix.isEmpty()) {
            return bounds;
        }

        Bounds mergedBounds = null;
        for (Map.Entry<String, Bounds> entry : partBounds.entrySet()) {
            String partName = entry.getKey();
            if (partName.startsWith(prefix)) {
                mergedBounds = mergeBounds(mergedBounds, entry.getValue());
            }
        }

        return mergedBounds != null ? mergedBounds : bounds;
    }

    public List<Vec3> positions() {
        return positions;
    }

    public List<Vec2> uvs() {
        return uvs;
    }

    public List<Vec3> normals() {
        return normals;
    }

    public List<Face> faces() {
        return faces;
    }

    public List<Mesh> meshes() {
        return meshes;
    }

    private static int parseRawIndex(String[] tokens, int slot) {
        if (tokens.length <= slot || tokens[slot].isEmpty()) {
            return 0;
        }

        return Integer.parseInt(tokens[slot]);
    }

    private static int resolveIndex(int rawIndex, int size) {
        if (rawIndex == 0) {
            return -1;
        }

        if (rawIndex < 0) {
            return size + rawIndex;
        }

        return rawIndex - 1;
    }

    private static int[][] resolveIndices(int[][] rawIndices, int positionSize, int uvSize, int normalSize) {
        int[][] resolved = new int[rawIndices.length][3];
        for (int index = 0; index < rawIndices.length; index++) {
            resolved[index][0] = resolveIndex(rawIndices[index][0], positionSize);
            resolved[index][1] = resolveIndex(rawIndices[index][1], uvSize);
            resolved[index][2] = resolveIndex(rawIndices[index][2], normalSize);
        }
        return resolved;
    }

    private static Vertex buildVertex(List<float[]> positions, List<Vec2> uvs, List<Vec3> normals, int[] indices) {
        float[] position = indices[0] >= 0 && indices[0] < positions.size() ? positions.get(indices[0]) : new float[]{0.0f, 0.0f, 0.0f};
        Vec2 uv = indices[1] >= 0 && indices[1] < uvs.size() ? uvs.get(indices[1]) : new Vec2(0.0f, 0.0f);
        Vec3 normal = indices[2] >= 0 && indices[2] < normals.size() ? normals.get(indices[2]) : new Vec3(0.0, 0.0, 0.0);
        return new Vertex(position[0], position[1], position[2], uv.x, uv.y, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    private static Vector3f faceNormal(Vertex a, Vertex b, Vertex c) {
        float ax = b.x() - a.x();
        float ay = b.y() - a.y();
        float az = b.z() - a.z();

        float bx = c.x() - a.x();
        float by = c.y() - a.y();
        float bz = c.z() - a.z();

        float nx = ay * bz - az * by;
        float ny = az * bx - ax * bz;
        float nz = ax * by - ay * bx;

        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1.0e-6f) {
            return new Vector3f(0.0f, 1.0f, 0.0f);
        }

        return new Vector3f(nx / length, ny / length, nz / length);
    }

    private static Bounds computeBounds(List<float[]> positions) {
        if (positions.isEmpty()) {
            return new Bounds(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }

        double minX = positions.get(0)[0];
        double minY = positions.get(0)[1];
        double minZ = positions.get(0)[2];
        double maxX = minX;
        double maxY = minY;
        double maxZ = minZ;

        for (int index = 1; index < positions.size(); index++) {
            float[] position = positions.get(index);
            minX = Math.min(minX, position[0]);
            minY = Math.min(minY, position[1]);
            minZ = Math.min(minZ, position[2]);
            maxX = Math.max(maxX, position[0]);
            maxY = Math.max(maxY, position[1]);
            maxZ = Math.max(maxZ, position[2]);
        }

        return new Bounds(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static Bounds computeTriangleBounds(List<Triangle> triangles) {
        if (triangles.isEmpty()) {
            return new Bounds(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }

        Vertex firstVertex = triangles.get(0).a();
        double minX = firstVertex.x();
        double minY = firstVertex.y();
        double minZ = firstVertex.z();
        double maxX = minX;
        double maxY = minY;
        double maxZ = minZ;

        for (Triangle triangle : triangles) {
            minX = Math.min(minX, Math.min(triangle.a().x(), Math.min(triangle.b().x(), triangle.c().x())));
            minY = Math.min(minY, Math.min(triangle.a().y(), Math.min(triangle.b().y(), triangle.c().y())));
            minZ = Math.min(minZ, Math.min(triangle.a().z(), Math.min(triangle.b().z(), triangle.c().z())));

            maxX = Math.max(maxX, Math.max(triangle.a().x(), Math.max(triangle.b().x(), triangle.c().x())));
            maxY = Math.max(maxY, Math.max(triangle.a().y(), Math.max(triangle.b().y(), triangle.c().y())));
            maxZ = Math.max(maxZ, Math.max(triangle.a().z(), Math.max(triangle.b().z(), triangle.c().z())));
        }

        return new Bounds(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static Bounds mergeBounds(Bounds baseBounds, Bounds addBounds) {
        if (baseBounds == null) {
            return addBounds;
        }

        return new Bounds(
                Math.min(baseBounds.minX(), addBounds.minX()),
                Math.min(baseBounds.minY(), addBounds.minY()),
                Math.min(baseBounds.minZ(), addBounds.minZ()),
                Math.max(baseBounds.maxX(), addBounds.maxX()),
                Math.max(baseBounds.maxY(), addBounds.maxY()),
                Math.max(baseBounds.maxZ(), addBounds.maxZ())
        );
    }

    public record Face(List<Integer> vIndices, List<Integer> vtIndices, List<Integer> vnIndices, String material) {}

    public record Bounds(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        public double sizeX() {
            return maxX - minX;
        }

        public double sizeY() {
            return maxY - minY;
        }

        public double sizeZ() {
            return maxZ - minZ;
        }
    }

    public record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {}
    public record Triangle(Vertex a, Vertex b, Vertex c) {}
    public record Mesh(String name, String material, ResourceLocation texture, List<Triangle> triangles, Bounds bounds) {}

    private static final class RawFace {
        private final String material;
        private final String objectName;
        private final int[][] indices;

        private RawFace(String material, String objectName, int[][] indices) {
            this.material = material;
            this.objectName = objectName;
            this.indices = indices;
        }
    }
}
