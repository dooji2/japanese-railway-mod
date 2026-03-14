package com.dooji.jrm.train.format.json;

import com.dooji.jrm.util.JRMResourceUtil;
import net.minecraft.resources.ResourceLocation;

public class JsonTrainFormat {
    public static ResourceLocation parsePath(String raw) {
        return JRMResourceUtil.parsePath(raw);
    }

    public static ResourceLocation parseId(String raw) {
        return JRMResourceUtil.parseId(raw);
    }

    public static ResourceLocation parseScriptPath(String raw, String namespace, String baseFolder) {
        return JRMResourceUtil.parseScriptPath(raw, namespace, baseFolder);
    }
}
