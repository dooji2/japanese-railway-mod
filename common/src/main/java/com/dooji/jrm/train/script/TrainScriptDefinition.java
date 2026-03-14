package com.dooji.jrm.train.script;

import net.minecraft.resources.ResourceLocation;

public record TrainScriptDefinition(String scriptId, ResourceLocation script, TrainScriptTarget target) {
    public TrainScriptDefinition {
        if (scriptId == null || scriptId.isBlank()) {
            scriptId = script != null ? script.toString() : "script";
        }

        if (target == null) {
            target = TrainScriptTarget.BODY;
        }
    }
}
