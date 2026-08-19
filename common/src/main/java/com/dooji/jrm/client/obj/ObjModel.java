package com.dooji.jrm.client.obj;

import com.dooji.jrm.Constants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
    private final List<PreparedMesh> preparedMeshes;
    private final Bounds bounds;
    private final Map<String, Bounds> partBounds;
    private final Map<String, Bounds> materialBounds;
    private final Map<String, List<String>> materialMeshes;
    private final Map<String, Set<String>> partMaterials;
    private final Map<String, Integer> materialColors;
    private final Map<String, Float> materialOpacities;

    private ObjModel(
            List<Vec3> positions, List<Vec2> uvs, List<Vec3> normals, List<Face> faces,
            List<Mesh> meshes, List<PreparedMesh> preparedMeshes, Bounds bounds, Map<String, Bounds> partBounds,
            Map<String, Bounds> materialBounds, Map<String, List<String>> materialMeshes, Map<String, Set<String>> partMaterials,
            Map<String, Integer> materialColors, Map<String, Float> materialOpacities
    ) {
        this.positions = positions;
        this.uvs = uvs;
        this.normals = normals;
        this.faces = faces;
        this.meshes = meshes;
        this.preparedMeshes = preparedMeshes;
        this.bounds = bounds;
        this.partBounds = partBounds;
        this.materialBounds = materialBounds;
        this.materialMeshes = materialMeshes;
        this.partMaterials = partMaterials;
        this.materialColors = materialColors;
        this.materialOpacities = materialOpacities;
    }

    public static ObjModel load(ResourceManager resourceManager, ResourceLocation objId, ResourceLocation mtlId) {
        try (InputStream stream = resourceManager.getResource(objId).orElseThrow().open()) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));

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
                    String materialName = line.substring("usemtl ".length()).trim();
                    if (!materialName.isEmpty()) {
                        currentMaterial = materialName;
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
            Map<String, Float> loadedMaterialOpacities = new LinkedHashMap<>();

            for (Map.Entry<String, List<Triangle>> entry : trianglesByMeshAndMaterial.entrySet()) {
                String meshAndMaterial = entry.getKey();
                int separatorIndex = meshAndMaterial.indexOf('\u0000');

                String meshName = separatorIndex >= 0 ? meshAndMaterial.substring(0, separatorIndex) : meshAndMaterial;
                String materialName = separatorIndex >= 0 ? meshAndMaterial.substring(separatorIndex + 1) : meshAndMaterial;

                Bounds meshBounds = computeTriangleBounds(entry.getValue());
                ObjMtl.MaterialInfo materialInfo = materials.get(materialName);
                ResourceLocation texture = materialInfo != null && materialInfo.texture() != null ? materialInfo.texture() : defaultTexture;
                int materialColor = materialInfo != null ? materialInfo.color() : 0xFFFFFF;
                float materialOpacity = materialInfo != null ? materialInfo.opacity() : 1.0f;

                loadedMeshes.add(new Mesh(meshName, materialName, texture, List.copyOf(entry.getValue()), meshBounds));
                loadedMaterialBounds.put(materialName, mergeBounds(loadedMaterialBounds.get(materialName), meshBounds));
                loadedPartBounds.put(meshName, mergeBounds(loadedPartBounds.get(meshName), meshBounds));
                loadedMaterialColors.put(materialName, materialColor);
                loadedMaterialOpacities.put(materialName, materialOpacity);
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

            Map<String, Set<String>> loadedPartMaterials = new LinkedHashMap<>();
            List<PreparedMesh> loadedPreparedMeshes = new ArrayList<>(loadedMeshes.size());
            for (Mesh mesh : loadedMeshes) {
                loadedPartMaterials.computeIfAbsent(mesh.name(), ignored -> new LinkedHashSet<>()).add(mesh.material());
                loadedPreparedMeshes.add(PreparedMesh.of(
                        mesh,
                        loadedMaterialColors.getOrDefault(mesh.material(), 0xFFFFFF),
                        loadedMaterialOpacities.getOrDefault(mesh.material(), 1.0f)
                ));
            }

            Map<String, Set<String>> frozenPartMaterials = new LinkedHashMap<>();
            for (Map.Entry<String, Set<String>> entry : loadedPartMaterials.entrySet()) {
                frozenPartMaterials.put(entry.getKey(), Set.copyOf(entry.getValue()));
            }

            return new ObjModel(
                    List.copyOf(loadedPositions),
                    List.copyOf(loadedUvs),
                    List.copyOf(loadedNormals),
                    List.copyOf(loadedFaces),
                    List.copyOf(loadedMeshes),
                    List.copyOf(loadedPreparedMeshes),
                    loadedBounds,
                    Map.copyOf(loadedPartBounds),
                    Map.copyOf(loadedMaterialBounds),
                    Map.copyOf(frozenMaterialMeshes),
                    Map.copyOf(frozenPartMaterials),
                    Map.copyOf(loadedMaterialColors),
                    Map.copyOf(loadedMaterialOpacities)
            );
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to load OBJ model {}", objId, exception);
            return null;
        }
    }

    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay);
    }

    public void render(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, ObjRenderer.ObjRenderOptions options
    ) {
        ObjRenderer.render(this, poseStack, buffer, packedLight, packedOverlay, options);
    }

    public RaycastHit raycast(Matrix4f toWorld, Vec3 rayOrigin, Vec3 rayEnd, String requiredPart) {
        Ray ray = new Ray(rayOrigin, rayEnd, rayEnd.subtract(rayOrigin));
        Matrix4f toLocal = new Matrix4f(toWorld).invert();
        Ray localRay = toRay(toLocal, ray);
        if (localRay == null) {
            return null;
        }

        if (!hits(localRay, bounds)) {
            return null;
        }

        RaycastHit best = null;
        for (Mesh mesh : meshes) {
            String part = mesh.name();
            if (requiredPart != null && !requiredPart.equals(part)) {
                continue;
            }

            if (!hits(localRay, mesh.bounds())) {
                continue;
            }

            Bounds bounds = partBounds.get(part);
            for (Triangle triangle : mesh.triangles()) {
                TriangleHit hit = hit(localRay, triangle);
                if (hit == null) {
                    continue;
                }

                Vec3 localHit = localRay.origin().add(localRay.dir().scale(hit.t()));
                Vec3 worldHit = toPos(toWorld, localHit);
                Vertex a = triangle.a();
                Vertex b = triangle.b();
                Vertex c = triangle.c();
                double w = 1.0 - hit.u() - hit.v();
                RaycastHit raycastHit = new RaycastHit(
                        part,
                        mesh.material(),
                        normalize(localHit.x, bounds.minX(), bounds.maxX()),
                        normalize(localHit.y, bounds.minY(), bounds.maxY()),
                        normalize(localHit.z, bounds.minZ(), bounds.maxZ()),
                        a.u() * w + b.u() * hit.u() + c.u() * hit.v(),
                        a.v() * w + b.v() * hit.u() + c.v() * hit.v(),
                        worldHit,
                        worldHit.distanceToSqr(ray.origin())
                );
                if (best == null || raycastHit.distanceSq() < best.distanceSq()) {
                    best = raycastHit;
                }
            }
        }

        return best;
    }

    public int materialColor(String material) {
        return materialColors.getOrDefault(material, 0xFFFFFF);
    }

    public float materialOpacity(String material) {
        return materialOpacities.getOrDefault(material, 1.0f);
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

    public List<PreparedMesh> preparedMeshes() {
        return preparedMeshes;
    }

    public Map<String, Set<String>> partMaterials() {
        return partMaterials;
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

    private static boolean hits(Ray ray, Bounds bounds) {
        AABB box = new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ());
        return box.contains(ray.origin()) || box.clip(ray.origin(), ray.end()).isPresent();
    }

    private static TriangleHit hit(Ray ray, Triangle triangle) {
        Vertex a = triangle.a();
        Vertex b = triangle.b();
        Vertex c = triangle.c();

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
        return t < 0.0 || t > 1.0 ? null : new TriangleHit(t, u, v);
    }

    private static double normalize(double value, double min, double max) {
        double size = max - min;
        if (Math.abs(size) < 1.0e-9) {
            return 0.5;
        }

        return Mth.clamp((value - min) / size, 0.0, 1.0);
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
    public record RaycastHit(String part, String material, double hitX, double hitY, double hitZ, double u, double v, Vec3 position, double distanceSq) {}
    private record TriangleHit(double t, double u, double v) {}
    private record Ray(Vec3 origin, Vec3 end, Vec3 dir) {}
    public record PreparedMesh(String name, String material, ResourceLocation texture, int materialColor, float materialOpacity, float[] vertexData) {
        private static PreparedMesh of(Mesh mesh, int materialColor, float materialOpacity) {
            float[] vertexData = new float[mesh.triangles().size() * 4 * 8];
            int index = 0;
            for (Triangle triangle : mesh.triangles()) {
                index = writeVertex(vertexData, index, triangle.a());
                index = writeVertex(vertexData, index, triangle.b());
                index = writeVertex(vertexData, index, triangle.c());
                index = writeVertex(vertexData, index, triangle.c());
            }

            return new PreparedMesh(mesh.name(), mesh.material(), mesh.texture(), materialColor, materialOpacity, vertexData);
        }

        private static int writeVertex(float[] vertexData, int index, Vertex vertex) {
            vertexData[index++] = vertex.x();
            vertexData[index++] = vertex.y();
            vertexData[index++] = vertex.z();
            vertexData[index++] = vertex.u();
            vertexData[index++] = vertex.v();
            vertexData[index++] = vertex.nx();
            vertexData[index++] = vertex.ny();
            vertexData[index++] = vertex.nz();
            return index;
        }
    }
}
