package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.script.TrainScriptDefinition;
import com.dooji.jrm.train.script.TrainScriptTarget;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TrainScriptRegistry {
    private static final Map<ResourceLocation, List<ScriptEntry>> scriptsByTrain = new LinkedHashMap<>();

    public static void clear() {
        scriptsByTrain.clear();
    }

    public static void load(ResourceManager manager, ResourceLocation trainId, List<TrainScriptDefinition> scripts) {
        if (scripts == null || scripts.isEmpty()) {
            scriptsByTrain.remove(trainId);
            return;
        }

        List<ScriptEntry> loaded = new ArrayList<>();
        for (TrainScriptDefinition scriptDefinition : scripts) {
            if (scriptDefinition == null || scriptDefinition.script() == null) {
                continue;
            }

            TrainScript script = loadScript(manager, scriptDefinition);
            if (script != null) {
                loaded.add(new ScriptEntry(scriptDefinition.target(), script));
            }
        }

        if (loaded.isEmpty()) {
            scriptsByTrain.remove(trainId);
        } else {
            scriptsByTrain.put(trainId, List.copyOf(loaded));
        }
    }

    public static List<TrainScript> getScripts(ResourceLocation trainId, TrainScriptTarget target) {
        List<ScriptEntry> entries = scriptsByTrain.get(trainId);
        if (entries == null || entries.isEmpty()) {
            return List.of();
        }

        List<TrainScript> resolved = new ArrayList<>();
        for (ScriptEntry entry : entries) {
            if (entry.target == target) {
                resolved.add(entry.script);
            }
        }

        return resolved.isEmpty() ? List.of() : List.copyOf(resolved);
    }

    private static TrainScript loadScript(ResourceManager manager, TrainScriptDefinition scriptDefinition) {
        Resource scriptResource = manager.getResource(scriptDefinition.script()).orElse(null);
        if (scriptResource == null) {
            Constants.LOGGER.warn("Missing script {}", scriptDefinition.script());
            return null;
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(scriptResource.open(), StandardCharsets.UTF_8))) {
            StringBuilder scriptText = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                scriptText.append(line).append('\n');
            }
            
            return TrainScriptParser.parse(scriptDefinition.scriptId(), scriptText.toString());
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to load script {}", scriptDefinition.script(), exception);
            return null;
        }
    }

    private record ScriptEntry(TrainScriptTarget target, TrainScript script) {}
}
