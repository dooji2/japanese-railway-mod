package com.dooji.jrm.util;

import com.dooji.jrm.Constants;
import net.minecraft.resources.ResourceLocation;

public class JRMResourceUtil {
    public static ResourceLocation parsePath(String raw) {
        return parseInDefaultNamespace(raw);
    }

    public static ResourceLocation parseId(String raw) {
        return parseInDefaultNamespace(raw);
    }

    private static ResourceLocation parseInDefaultNamespace(String raw) {
        if (raw.contains(":")) {
            ResourceLocation parsed = ResourceLocation.tryParse(raw);
            if (parsed != null) {
                return parsed;
            }
        }

        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, raw);
    }

    public static ResourceLocation parseScriptPath(String raw, String namespace, String baseFolder) {
        if (raw.contains(":")) {
            ResourceLocation parsed = ResourceLocation.tryParse(raw);
            if (parsed != null) {
                return parsed;
            }
        }

        String path = raw;
        if (!raw.contains("/")) {
            path = baseFolder + "/scripts/" + raw;
        } else if (!raw.startsWith(baseFolder)) {
            path = baseFolder + "/" + raw;
        }

        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }
}
