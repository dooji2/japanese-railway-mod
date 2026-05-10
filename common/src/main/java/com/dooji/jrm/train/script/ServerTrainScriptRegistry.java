package com.dooji.jrm.train.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.util.JRMResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Script;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ServerTrainScriptRegistry implements ResourceManagerReloadListener {
    public static final ServerTrainScriptRegistry instance = new ServerTrainScriptRegistry();
    private static final ResourceLocation registryId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "server_train_scripts");
    private static final Map<ResourceLocation, TrainScripts> scriptsByTrain = new LinkedHashMap<>();

    private ServerTrainScriptRegistry() {
    }

    public String getName() {
        return registryId.toString();
    }

    public static void clear() {
        scriptsByTrain.clear();
        ServerTrainScript.clearState();
        ServerTrainScriptVars.clear();
    }

    public static void tickScripts(TrainEntity train, double deltaTimeSeconds) {
        if (train == null) {
            return;
        }

        TrainScripts scripts = scriptsByTrain.get(train.getTrainType());
        if (scripts == null || scripts.interactions.isEmpty()) {
            return;
        }

        List<ResourceLocation> ticked = new ArrayList<>();
        for (LoadedInteraction interaction : scripts.interactions) {
            ServerTrainScript script = interaction.script();
            if (script == null || ticked.contains(script.scriptId())) {
                continue;
            }

            ticked.add(script.scriptId());
            script.tick(train, deltaTimeSeconds, "tick");
        }

        syncPendingScriptVars(train);
    }

    public static boolean tickSimulation(TrainEntity train, double deltaTimeSeconds) {
        if (train == null) {
            return false;
        }

        TrainScripts scripts = scriptsByTrain.get(train.getTrainType());
        if (scripts == null || scripts.simulation == null) {
            return false;
        }

        boolean handled = scripts.simulation.tick(train, deltaTimeSeconds, scripts.simulation.callback());
        syncPendingScriptVars(train);

        return handled;
    }

    private static void syncPendingScriptVars(TrainEntity train) {
        if (train.tickCount % 5 == 0 && ServerTrainScriptVars.pollDirty(train) && train.level() instanceof ServerLevel level) {
            ScriptSync.broadcastTrain(level);
        }
    }

    public static boolean interact(ServerPlayer player, TrainEntity train, String part, TrainScriptEvent event) {
        if (player == null || train == null || part == null || part.isBlank()) {
            return false;
        }

        TrainScripts scripts = scriptsByTrain.get(train.getTrainType());
        if (scripts == null || scripts.interactions.isEmpty()) {
            return false;
        }

        String hitPart = part.trim();
        for (LoadedInteraction interaction : scripts.interactions) {
            if (!interaction.part().equals(hitPart)) {
                continue;
            }

            if (!allowed(player, train, interaction.access())) {
                return false;
            }

            ServerTrainScript script = interaction.script() != null ? interaction.script() : scripts.simulation;
            boolean handled = script != null && script.interact(player, train, interaction.part(), event == null ? TrainScriptEvent.press() : event, interaction.callback());
            if (handled && train.level() instanceof ServerLevel level) {
                ServerTrainScriptVars.pollDirty(train);
                ScriptSync.broadcastTrain(level);
            }

            return handled;
        }

        return false;
    }

    public static Map<ResourceLocation, List<InteractionInfo>> interactions() {
        Map<ResourceLocation, List<InteractionInfo>> interactions = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, TrainScripts> entry : scriptsByTrain.entrySet()) {
            List<InteractionInfo> trainInteractions = new ArrayList<>();
            for (LoadedInteraction interaction : entry.getValue().interactions()) {
                trainInteractions.add(new InteractionInfo(interaction.part(), interaction.name(), interaction.translatable(), interaction.access().name().toLowerCase()));
            }

            if (!trainInteractions.isEmpty()) {
                interactions.put(entry.getKey(), List.copyOf(trainInteractions));
            }
        }

        return interactions;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        clear();
        Map<ResourceLocation, Resource> resources = manager.listResources("jrm_scripts/trains", path -> path.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> file : resources.entrySet()) {
            loadTrain(manager, file.getKey(), file.getValue());
        }
    }

    private static void loadTrain(ResourceManager manager, ResourceLocation fileId, Resource resource) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8))) {
            JsonObject root = GsonHelper.parse(reader);
            ResourceLocation trainId = root.has("id") ? JRMResources.parseId(GsonHelper.getAsString(root, "id")) : trainIdFromFile(fileId);
            if (trainId == null) {
                return;
            }

            String baseFolder = baseFolder(fileId);
            ServerTrainScript simulation = loadSimulation(manager, root, fileId.getNamespace(), baseFolder);
            List<LoadedInteraction> interactions = loadInteractions(manager, root, fileId.getNamespace(), baseFolder);
            scriptsByTrain.put(trainId, new TrainScripts(simulation, interactions));
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to load server train script {}", fileId, exception);
        }
    }

    private static ServerTrainScript loadSimulation(ResourceManager manager, JsonObject root, String namespace, String baseFolder) {
        if (!root.has("simulation")) {
            return null;
        }

        JsonElement element = root.get("simulation");
        ResourceLocation scriptId;
        String callback = "tick";
        if (element.isJsonPrimitive()) {
            scriptId = JRMResources.parseScriptPath(element.getAsString(), namespace, baseFolder);
        } else if (element.isJsonObject()) {
            JsonObject simulation = element.getAsJsonObject();
            scriptId = JRMResources.parseScriptPath(GsonHelper.getAsString(simulation, "script"), namespace, baseFolder);
            callback = GsonHelper.getAsString(simulation, "callback", callback);
        } else {
            return null;
        }

        return loadScript(manager, scriptId, callback);
    }

    private static List<LoadedInteraction> loadInteractions(ResourceManager manager, JsonObject root, String namespace, String baseFolder) {
        if (!root.has("interactions") || !root.get("interactions").isJsonArray()) {
            return List.of();
        }

        JsonArray entries = root.getAsJsonArray("interactions");
        List<LoadedInteraction> interactions = new ArrayList<>();
        for (JsonElement element : entries) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject entry = element.getAsJsonObject();
            String part = GsonHelper.getAsString(entry, "part", "").trim();
            if (part.isEmpty()) {
                continue;
            }

            String callback = GsonHelper.getAsString(entry, "callback", "interact").trim();
            String translation = GsonHelper.getAsString(entry, "translation", "").trim();
            String name = translation.isEmpty() ? GsonHelper.getAsString(entry, "name", part).trim() : translation;
            ResourceLocation scriptId = entry.has("script") ? JRMResources.parseScriptPath(GsonHelper.getAsString(entry, "script"), namespace, baseFolder) : null;
            ServerTrainScript script = scriptId == null ? null : loadScript(manager, scriptId, callback);
            interactions.add(new LoadedInteraction(part, name.isEmpty() ? part : name, !translation.isEmpty(), TrainScriptAccess.fromString(GsonHelper.getAsString(entry, "access", "outside")), script, callback.isEmpty() ? "interact" : callback));
        }

        return interactions.isEmpty() ? List.of() : List.copyOf(interactions);
    }

    private static ServerTrainScript loadScript(ResourceManager manager, ResourceLocation scriptId, String callback) {
        Resource resource = manager.getResource(scriptId).orElse(null);
        if (resource == null) {
            Constants.LOGGER.warn("Missing server train script {}", scriptId);
            return null;
        }

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8))) {
            StringBuilder source = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                source.append(line).append('\n');
            }

            Context context = Context.enter();
            try {
                context.setLanguageVersion(Context.VERSION_ES6);
                Script program = context.compileString(source.toString(), scriptId.toString(), 1, null);
                return new ServerTrainScript(scriptId, callback, program);
            } finally {
                Context.exit();
            }
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to load server train script {}", scriptId, exception);
            return null;
        }
    }

    private static ResourceLocation trainIdFromFile(ResourceLocation fileId) {
        String path = fileId.getPath();
        if (!path.startsWith("jrm_scripts/trains/") || !path.endsWith(".json")) {
            return null;
        }

        String trainPath = path.substring("jrm_scripts/trains/".length(), path.length() - ".json".length());
        if (trainPath.endsWith("/train")) {
            trainPath = trainPath.substring(0, trainPath.length() - "/train".length());
        }

        if (trainPath.isBlank()) {
            return null;
        }

        return ResourceLocation.fromNamespaceAndPath(fileId.getNamespace(), trainPath);
    }

    private static String baseFolder(ResourceLocation fileId) {
        String path = fileId.getPath();
        int slash = path.lastIndexOf('/');
        return slash > 0 ? path.substring(0, slash) : path;
    }

    private static boolean allowed(ServerPlayer player, TrainEntity train, TrainScriptAccess access) {
        if (access == TrainScriptAccess.OUTSIDE) {
            return player.distanceToSqr(train) <= 64.0;
        }

        if (!(player.getVehicle() instanceof TrainSeatEntity seat) || seat.getTrain() != train) {
            return false;
        }

        return access == TrainScriptAccess.INSIDE || seat.getSeatType().isDriver();
    }

    private record TrainScripts(ServerTrainScript simulation, List<LoadedInteraction> interactions) {
        private TrainScripts {
            if (interactions == null) {
                interactions = List.of();
            }
        }
    }

    public record InteractionInfo(String part, String name, boolean translatable, String access) {}

    private record LoadedInteraction(String part, String name, boolean translatable, TrainScriptAccess access, ServerTrainScript script, String callback) {}
}
