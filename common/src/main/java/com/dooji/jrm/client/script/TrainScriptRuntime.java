package com.dooji.jrm.client.script;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class TrainScriptRuntime {
    public static ScriptResult evaluate(TrainEntity train, ObjModel model, List<TrainScript> scripts, float partialTicks) {
        if (model == null || scripts == null || scripts.isEmpty()) {
            return ScriptResult.empty();
        }

        ScriptExecution execution = new ScriptExecution(train, model, partialTicks);
        for (TrainScript script : scripts) {
            execution.setActiveScriptId(script.scriptId());
            for (ScriptStatement statement : script.statements()) {
                statement.execute(execution);
            }
        }

        return new ScriptResult(
                Map.copyOf(execution.transforms()),
                Map.copyOf(execution.emissive()),
                Map.copyOf(execution.emissiveColors()),
                Map.copyOf(execution.materialTextures()),
                Set.copyOf(execution.screenMaterials()),
                Set.copyOf(execution.hiddenParts())
        );
    }

    public record ScriptResult(
            Map<String, ObjTransform> transforms,
            Map<String, Float> emissive,
            Map<String, Integer> emissiveColors,
            Map<String, ResourceLocation> materialTextures,
            Set<String> screenMaterials,
            Set<String> hiddenParts
    ) {
        private static ScriptResult empty() {
            return new ScriptResult(Map.of(), Map.of(), Map.of(), Map.of(), Set.of(), Set.of());
        }
    }
}
