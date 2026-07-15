package com.dooji.jrm.client.obj;

import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ObjRenderGroups {
    private final ObjRenderer.ObjRenderOptions cachedOptions;
    private final ObjRenderer.ObjRenderOptions directOptions;
    private final Set<String> cachedParts;
    private final Set<String> directParts;

    private ObjRenderGroups(
            ObjRenderer.ObjRenderOptions cachedOptions,
            ObjRenderer.ObjRenderOptions directOptions,
            Set<String> cachedParts,
            Set<String> directParts
    ) {
        this.cachedOptions = cachedOptions;
        this.directOptions = directOptions;
        this.cachedParts = cachedParts;
        this.directParts = directParts;
    }

    static ObjRenderGroups create(ObjModel model, ObjRenderer.ObjRenderOptions options) {
        ObjRenderer.ObjRenderOptions resolvedOptions = options != null ? options : ObjRenderer.ObjRenderOptions.DEFAULT;
        LinkedHashSet<String> visibleParts = new LinkedHashSet<>();
        if (resolvedOptions.includeParts() != null && !resolvedOptions.includeParts().isEmpty()) {
            visibleParts.addAll(resolvedOptions.includeParts());
            visibleParts.retainAll(model.partBounds().keySet());
        } else {
            visibleParts.addAll(model.partBounds().keySet());
        }

        if (resolvedOptions.includeMaterials() != null && !resolvedOptions.includeMaterials().isEmpty()) {
            visibleParts.removeIf(part -> !hasMaterial(model, part, resolvedOptions.includeMaterials()));
        }

        if (resolvedOptions.hiddenParts() != null && !resolvedOptions.hiddenParts().isEmpty()) {
            visibleParts.removeAll(resolvedOptions.hiddenParts());
        }

        LinkedHashSet<String> directParts = new LinkedHashSet<>();
        addOffsetParts(model, visibleParts, directParts, resolvedOptions.offsets());
        addTransformParts(visibleParts, directParts, resolvedOptions.transforms());

        LinkedHashSet<String> cachedParts = new LinkedHashSet<>(visibleParts);
        cachedParts.removeAll(directParts);

        Set<String> cachedMaterials = getMaterials(model, cachedParts);
        Set<String> directMaterials = getMaterials(model, directParts);
        ObjRenderer.ObjRenderOptions cachedOptions = ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(resolvedOptions.backfaceCulling())
                .tints(filterMap(resolvedOptions.tints(), cachedParts, cachedMaterials))
                .includeParts(cachedParts.isEmpty() ? Set.of() : Set.copyOf(cachedParts))
                .includeMaterials(filterSet(resolvedOptions.includeMaterials(), cachedMaterials))
                .additiveMaterials(filterSet(resolvedOptions.additiveMaterials(), cachedMaterials))
                .translucentMaterials(filterSet(resolvedOptions.translucentMaterials(), cachedMaterials))
                .hiddenParts(Set.of())
                .emissive(filterMap(resolvedOptions.emissive(), cachedParts, cachedMaterials))
                .materialTextures(filterMap(resolvedOptions.materialTextures(), cachedMaterials))
                .screenBrightness(filterMap(resolvedOptions.screenBrightness(), cachedMaterials))
                .screenMaterials(filterSet(resolvedOptions.screenMaterials(), cachedMaterials))
                .fullBrightParts(filterSet(resolvedOptions.fullBrightParts(), cachedParts))
                .fullBrightMaterials(filterSet(resolvedOptions.fullBrightMaterials(), cachedMaterials))
                .ambientLighting(resolvedOptions.ambientLighting())
                .build();
        ObjRenderer.ObjRenderOptions directOptions = ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(resolvedOptions.backfaceCulling())
                .offsets(filterOffsets(resolvedOptions.offsets(), directParts, directMaterials))
                .tints(filterMap(resolvedOptions.tints(), directParts, directMaterials))
                .includeParts(directParts.isEmpty() ? Set.of() : Set.copyOf(directParts))
                .includeMaterials(filterSet(resolvedOptions.includeMaterials(), directMaterials))
                .additiveMaterials(filterSet(resolvedOptions.additiveMaterials(), directMaterials))
                .translucentMaterials(filterSet(resolvedOptions.translucentMaterials(), directMaterials))
                .hiddenParts(Set.of())
                .transforms(filterMap(resolvedOptions.transforms(), directParts))
                .emissive(filterMap(resolvedOptions.emissive(), directParts, directMaterials))
                .materialTextures(filterMap(resolvedOptions.materialTextures(), directMaterials))
                .screenBrightness(filterMap(resolvedOptions.screenBrightness(), directMaterials))
                .screenMaterials(filterSet(resolvedOptions.screenMaterials(), directMaterials))
                .fullBrightParts(filterSet(resolvedOptions.fullBrightParts(), directParts))
                .fullBrightMaterials(filterSet(resolvedOptions.fullBrightMaterials(), directMaterials))
                .ambientLighting(resolvedOptions.ambientLighting())
                .build();
        return new ObjRenderGroups(cachedOptions, directOptions, Set.copyOf(cachedParts), Set.copyOf(directParts));
    }

    boolean hasCached() {
        return !cachedParts.isEmpty();
    }

    boolean hasDirect() {
        return !directParts.isEmpty();
    }

    ObjRenderer.ObjRenderOptions cachedOptions() {
        return cachedOptions;
    }

    ObjRenderer.ObjRenderOptions directOptions() {
        return directOptions;
    }

    private static void addOffsetParts(ObjModel model, Set<String> visibleParts, Set<String> directParts, Map<String, Vec3> offsets) {
        if (offsets == null || offsets.isEmpty()) {
            return;
        }

        for (Map.Entry<String, Vec3> entry : offsets.entrySet()) {
            Vec3 offset = entry.getValue();
            if (offset == null || (offset.x == 0.0 && offset.y == 0.0 && offset.z == 0.0)) {
                continue;
            }

            String key = entry.getKey();
            if (visibleParts.contains(key)) {
                directParts.add(key);
            }

            List<String> materialParts = model.materialMeshes().get(key);
            if (materialParts != null) {
                for (String part : materialParts) {
                    if (visibleParts.contains(part)) {
                        directParts.add(part);
                    }
                }
            }
        }
    }

    private static void addTransformParts(Set<String> visibleParts, Set<String> directParts, Map<String, ObjTransform> transforms) {
        if (transforms == null || transforms.isEmpty()) {
            return;
        }

        for (Map.Entry<String, ObjTransform> entry : transforms.entrySet()) {
            ObjTransform transform = entry.getValue();
            if (!visibleParts.contains(entry.getKey()) || transform == null) {
                continue;
            }

            if (transform.hasOffset() || transform.hasRotation()) {
                directParts.add(entry.getKey());
            }
        }
    }

    private static boolean hasMaterial(ObjModel model, String part, Set<String> includeMaterials) {
        Set<String> partMaterials = model.partMaterials().get(part);
        if (partMaterials == null || partMaterials.isEmpty()) {
            return false;
        }

        for (String material : partMaterials) {
            if (includeMaterials.contains(material)) {
                return true;
            }
        }

        return false;
    }

    private static Set<String> getMaterials(ObjModel model, Set<String> parts) {
        if (parts.isEmpty()) {
            return Set.of();
        }

        LinkedHashSet<String> materials = new LinkedHashSet<>();
        for (String part : parts) {
            Set<String> partMaterials = model.partMaterials().get(part);
            if (partMaterials != null) {
                materials.addAll(partMaterials);
            }
        }

        return materials.isEmpty() ? Set.of() : Set.copyOf(materials);
    }

    private static Set<String> filterSet(Set<String> values, Set<String> allowedKeys) {
        if (values == null || values.isEmpty() || allowedKeys.isEmpty()) {
            return Set.of();
        }

        LinkedHashSet<String> filtered = new LinkedHashSet<>();
        for (String value : values) {
            if (allowedKeys.contains(value)) {
                filtered.add(value);
            }
        }

        return filtered.isEmpty() ? Set.of() : Set.copyOf(filtered);
    }

    private static <T> Map<String, T> filterMap(Map<String, T> values, Set<String> allowedKeys) {
        if (values == null || values.isEmpty() || allowedKeys.isEmpty()) {
            return Map.of();
        }

        LinkedHashMap<String, T> filtered = new LinkedHashMap<>();
        for (Map.Entry<String, T> entry : values.entrySet()) {
            if (allowedKeys.contains(entry.getKey()) && entry.getValue() != null) {
                filtered.put(entry.getKey(), entry.getValue());
            }
        }

        return filtered.isEmpty() ? Map.of() : Map.copyOf(filtered);
    }

    private static <T> Map<String, T> filterMap(Map<String, T> values, Set<String> allowedFirstKeys, Set<String> allowedSecondKeys) {
        if (values == null || values.isEmpty()) {
            return Map.of();
        }

        LinkedHashMap<String, T> filtered = new LinkedHashMap<>();
        for (Map.Entry<String, T> entry : values.entrySet()) {
            if ((allowedFirstKeys.contains(entry.getKey()) || allowedSecondKeys.contains(entry.getKey())) && entry.getValue() != null) {
                filtered.put(entry.getKey(), entry.getValue());
            }
        }

        return filtered.isEmpty() ? Map.of() : Map.copyOf(filtered);
    }

    private static Map<String, Vec3> filterOffsets(Map<String, Vec3> offsets, Set<String> allowedParts, Set<String> allowedMaterials) {
        if (offsets == null || offsets.isEmpty()) {
            return Map.of();
        }

        LinkedHashMap<String, Vec3> filtered = new LinkedHashMap<>();
        for (Map.Entry<String, Vec3> entry : offsets.entrySet()) {
            Vec3 offset = entry.getValue();
            if (offset == null) {
                continue;
            }

            String key = entry.getKey();
            if (allowedParts.contains(key) || allowedMaterials.contains(key)) {
                filtered.put(key, offset);
            }
        }

        return filtered.isEmpty() ? Map.of() : Map.copyOf(filtered);
    }
}
