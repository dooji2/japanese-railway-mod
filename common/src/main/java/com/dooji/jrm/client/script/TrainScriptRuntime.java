package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainCouplerEnd;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public class TrainScriptRuntime {
    private static final Map<TrainEntity, Map<String, Scriptable>> stateObjectsByTrain = new WeakHashMap<>();
    private static final Map<ObjModel, Map<String, Scriptable>> stateObjectsByModel = new WeakHashMap<>();

    public static ScriptResult evaluate(TrainEntity train, ObjModel model, List<TrainScript> scripts, float partialTicks) {
        return evaluate(train, null, model, scripts, partialTicks);
    }

    public static ScriptResult evaluate(TrainEntity train, TrainBogieEntity bogie, ObjModel model, List<TrainScript> scripts, float partialTicks) {
        return evaluate(train, bogie, model, scripts, partialTicks, Map.of());
    }

    public static ScriptResult evaluate(ObjModel model, List<TrainScript> scripts, Map<String, Double> scriptVars) {
        return evaluate(null, null, model, scripts, 0.0f, scriptVars);
    }

    private static ScriptResult evaluate(TrainEntity train, TrainBogieEntity bogie, ObjModel model, List<TrainScript> scripts, float partialTicks, Map<String, Double> scriptVars) {
        if (model == null || scripts == null || scripts.isEmpty()) {
            return ScriptResult.empty();
        }

        ScriptExecution execution = new ScriptExecution(train, bogie, model, partialTicks);
        execution.vars().putAll(scriptVars);
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            for (TrainScript script : scripts) {
                if (script == null || script.program() == null) {
                    continue;
                }

                execution.setActiveScriptId(script.scriptId());
                try {
                    Map<String, Scriptable> stateObjects = train != null
                            ? stateObjectsByTrain.computeIfAbsent(train, ignored -> new HashMap<>())
                            : stateObjectsByModel.computeIfAbsent(model, ignored -> new HashMap<>());
                    String stateKey = Integer.toHexString(System.identityHashCode(model))
                            + "|" + script.scriptId()
                            + "|" + (bogie != null ? "bogie:" + bogie.getId() : "train");
                    Scriptable stateObject = stateObjects.computeIfAbsent(stateKey, ignored -> new NativeObject());
                    Scriptable scope = ScriptObjects.createScope(context, execution, stateObject, train != null || bogie != null);
                    script.program().exec(context, scope, scope);
                } catch (RuntimeException exception) {
                    Constants.LOGGER.warn("Failed to execute script {}", script.scriptId(), exception);
                }
            }
        } finally {
            Context.exit();
        }

        return new ScriptResult(
                Map.copyOf(execution.transforms()),
                Map.copyOf(execution.emissive()),
                Map.copyOf(execution.emissiveColors()),
                List.copyOf(execution.objects()),
                Map.copyOf(execution.materialTextures()),
                Map.copyOf(execution.screenBrightness()),
                Set.copyOf(execution.screenMaterials()),
                Set.copyOf(execution.fullBrightParts()),
                Set.copyOf(execution.fullBrightMaterials()),
                Set.copyOf(execution.hiddenParts())
        );
    }

    public record ScriptResult(
            Map<String, ObjTransform> transforms,
            Map<String, Float> emissive,
            Map<String, Integer> emissiveColors,
            List<ScriptObj> objects,
            Map<String, ResourceLocation> materialTextures,
            Map<String, Float> screenBrightness,
            Set<String> screenMaterials,
            Set<String> fullBrightParts,
            Set<String> fullBrightMaterials,
            Set<String> hiddenParts
    ) {
        private static ScriptResult empty() {
            return new ScriptResult(Map.of(), Map.of(), Map.of(), List.of(), Map.of(), Map.of(), Set.of(), Set.of(), Set.of(), Set.of());
        }
    }

    public record ScriptObj(String name, ObjModel model, Vec3 pos, Vec3 rot, double scale, TrainCouplerEnd coupledEnd, Vec3 otherPos, boolean shared, boolean rigid) {}
}
