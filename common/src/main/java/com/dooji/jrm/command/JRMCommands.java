package com.dooji.jrm.command;

import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.TrainControlHandlers;
import com.dooji.jrm.network.ScenarioNetworkSyncPayload;
import com.dooji.jrm.network.ScenarioRejoinPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.dooji.jrm.scenario.ScenarioWorldController;
import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import com.dooji.jrm.scenario.ScenarioWorldSnapshot;
import com.dooji.jrm.scenario.ScenarioWorldState;
import com.dooji.jrm.train.TrainConsistManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class JRMCommands {
    private JRMCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, boolean scenarioCommands) {
        LiteralArgumentBuilder<CommandSourceStack> jrm = Commands.literal("jrm");

        if (scenarioCommands) {
            jrm.then(Commands.literal("scenario")
                    .requires(source -> ScenarioWorldMetadata.hasSelectedScenario(source.getServer().getWorldPath(LevelResource.ROOT)))
                    .then(Commands.literal("enable")
                            .executes(JRMCommands::enableScenario))
                    .then(Commands.literal("disable")
                            .executes(JRMCommands::disableScenario))
                    .then(Commands.literal("start_time")
                            .then(Commands.argument("time", StringArgumentType.greedyString())
                                    .executes(JRMCommands::setScenarioStartTime)))
                    .then(Commands.literal("player_train")
                            .executes(JRMCommands::setScenarioPlayerTrain)));
        }

        jrm.then(Commands.literal("station")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("tp")
                        .then(Commands.argument("station", StringArgumentType.greedyString())
                                .suggests((context, builder) -> suggestStationNames(context, builder, false))
                                .executes(JRMCommands::teleportToStation)))
                .then(Commands.literal("set")
                        .then(Commands.argument("station", StringArgumentType.string())
                                .suggests((context, builder) -> suggestStationNames(context, builder, true))
                                .then(Commands.argument("pos", Vec3Argument.vec3())
                                        .executes(JRMCommands::setStationPosition)))));

        dispatcher.register(jrm);
    }

    private static int enableScenario(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        ScenarioWorldState state = ScenarioWorldState.get(level);
        int startSeconds = state.scenarioWorld() ? state.startSeconds() : ScenarioWorldMetadata.defaultStartSeconds;
        Path worldRoot = context.getSource().getServer().getWorldPath(LevelResource.ROOT);

        if (state.enabled()) {
            return 1;
        }

        state.disable();
        state.setStartSeconds(startSeconds);
        ScenarioWorldController.saveStartSeatPosition(level);
        state.resetSession(level);
        ScenarioWorldMetadata.writeSelectedScenario(worldRoot, new ScenarioWorldMetadata.Metadata(
                true,
                false,
                false,
                startSeconds,
                state.title(),
                state.description()
        ));
        ScenarioWorldController.editMode(level);
        context.getSource().getServer().saveEverything(true, true, true);
        ScenarioWorldSnapshot.saveRoute(worldRoot);
        ScenarioWorldMetadata.writeSelectedScenario(worldRoot, new ScenarioWorldMetadata.Metadata(
                true,
                true,
                false,
                startSeconds,
                state.title(),
                state.description()
        ));
        state.enable(startSeconds);
        rejoin(level, worldRoot);
        return 1;
    }

    private static int disableScenario(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        ScenarioWorldState state = ScenarioWorldState.get(level);
        Path worldRoot = context.getSource().getServer().getWorldPath(LevelResource.ROOT);

        if (!state.scenarioWorld()) {
            context.getSource().sendFailure(Component.translatable("command.jrm.scenario.not_enabled"));
            return 0;
        }

        boolean wasPlaying = state.enabled();
        if (wasPlaying) {
            ScenarioWorldMetadata.writeSelectedScenario(worldRoot, new ScenarioWorldMetadata.Metadata(
                    true,
                    false,
                    true,
                    state.startSeconds(),
                    state.title(),
                    state.description()
            ));
            state.disable();
            rejoin(level, worldRoot);
            return 1;
        }

        ScenarioWorldController.editMode(level);
        ScenarioWorldMetadata.writeSelectedScenario(worldRoot, new ScenarioWorldMetadata.Metadata(
                true,
                false,
                false,
                state.startSeconds(),
                state.title(),
                state.description()
        ));
        return 1;
    }

    private static void rejoin(ServerLevel level, Path worldRoot) {
        ScenarioWorldMetadata.markRejoin(worldRoot);
        ScenarioRejoinPayload payload = new ScenarioRejoinPayload(worldRoot.toAbsolutePath().normalize().getFileName().toString());
        for (ServerPlayer player : level.players()) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    private static int setScenarioStartTime(CommandContext<CommandSourceStack> context) {
        String rawTime = StringArgumentType.getString(context, "time").trim();
        int startSeconds = ScenarioWorldMetadata.parseClockSeconds(rawTime);
        if (startSeconds < 0) {
            context.getSource().sendFailure(Component.translatable("command.jrm.scenario.invalid_time", rawTime));
            return 0;
        }

        ServerLevel level = context.getSource().getLevel();
        Path worldRoot = context.getSource().getServer().getWorldPath(LevelResource.ROOT);

        ScenarioWorldState state = ScenarioWorldState.get(level);
        if (!state.scenarioWorld()) {
            state.disable();
        }

        state.setStartSeconds(startSeconds);
        state.resetSession(level);
        ScenarioWorldMetadata.Metadata metadata = ScenarioWorldMetadata.readSelectedScenario(worldRoot);
        boolean playEnabled = state.enabled() || metadata.playEnabled();
        ScenarioWorldMetadata.writeSelectedScenario(worldRoot, new ScenarioWorldMetadata.Metadata(
                true,
                playEnabled,
                false,
                startSeconds,
                state.title(),
                state.description()
        ));
        if (playEnabled && !state.enabled()) {
            ScenarioWorldController.deferPlayMode(level);
        }

        context.getSource().sendSuccess(() -> Component.translatable("command.jrm.scenario.start_time", ScenarioWorldMetadata.clockText(startSeconds)), true);
        return 1;
    }

    private static int setScenarioPlayerTrain(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        TrainEntity train = TrainControlHandlers.resolveDriverTrain(player);
        if (train == null) {
            context.getSource().sendFailure(Component.translatable("command.jrm.scenario.player_train.no_train"));
            return 0;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        if (consistId == null) {
            context.getSource().sendFailure(Component.translatable("command.jrm.scenario.player_train.no_consist"));
            return 0;
        }

        ScenarioWorldState.get(player.serverLevel()).setPlayerConsistId(consistId);
        context.getSource().sendSuccess(() -> Component.translatable("command.jrm.scenario.player_train.set", consistId.toString()), true);
        return 1;
    }

    private static int teleportToStation(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        String name = StringArgumentType.getString(context, "station").trim();
        StationDefinition station = findStation(level, name);
        if (station == null) {
            context.getSource().sendFailure(Component.translatable("command.jrm.station.not_found", name));
            return 0;
        }

        Vec3 pos = stationPosition(level, station);
        if (pos == null) {
            context.getSource().sendFailure(Component.translatable("command.jrm.station.no_platform", station.displayName()));
            return 0;
        }

        player.teleportTo(level, pos.x, pos.y, pos.z, player.getYRot(), player.getXRot());
        context.getSource().sendSuccess(() -> Component.translatable("command.jrm.station.teleported", station.displayName()), true);
        return 1;
    }

    private static int setStationPosition(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        String name = StringArgumentType.getString(context, "station").trim();
        StationDefinition station = findStation(level, name);
        if (station == null) {
            context.getSource().sendFailure(Component.translatable("command.jrm.station.not_found", name));
            return 0;
        }

        Vec3 pos = Vec3Argument.getVec3(context, "pos");
        ScenarioNetworkRegistry registry = ScenarioNetworkRegistry.get(level);
        registry.upsertStation(new StationDefinition(station.stationId(), station.displayName(), station.platformMarkerIds(), pos));
        ScenarioNetworkSyncPayload payload = new ScenarioNetworkSyncPayload(registry.stations(), registry.routes());
        for (ServerPlayer target : level.players()) {
            Services.PLATFORM.sendToPlayer(target, payload);
        }

        context.getSource().sendSuccess(() -> Component.translatable("command.jrm.station.position_set", station.displayName()), true);
        return 1;
    }

    private static CompletableFuture<Suggestions> suggestStationNames(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder, boolean quote) {
        String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (StationDefinition station : ScenarioNetworkRegistry.get(context.getSource().getLevel()).stations()) {
            String name = station.displayName();
            if (name.toLowerCase(Locale.ROOT).contains(remaining)) {
                builder.suggest(quote ? StringArgumentType.escapeIfRequired(name) : name);
            }
        }

        return builder.buildFuture();
    }

    private static StationDefinition findStation(ServerLevel level, String name) {
        for (StationDefinition station : ScenarioNetworkRegistry.get(level).stations()) {
            if (station.displayName().equals(name)) {
                return station;
            }
        }

        return null;
    }

    private static Vec3 stationPosition(ServerLevel level, StationDefinition station) {
        if (station.teleportPosition() != null) {
            return station.teleportPosition();
        }

        Vec3 min = null;
        Vec3 max = null;
        for (PlatformMarker marker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            if (!station.platformMarkerIds().contains(marker.markerId())) {
                continue;
            }

            Vec3 center = platformCenter(marker);
            if (center == null) {
                continue;
            }

            min = min == null ? center : new Vec3(Math.min(min.x, center.x), Math.min(min.y, center.y), Math.min(min.z, center.z));
            max = max == null ? center : new Vec3(Math.max(max.x, center.x), Math.max(max.y, center.y), Math.max(max.z, center.z));
        }

        return min == null ? null : min.add(max).scale(0.5).add(0.0, 1.0, 0.0);
    }

    private static Vec3 platformCenter(PlatformMarker marker) {
        SegmentPoint point = ScenarioRailPathing.midpoint(marker.pathSections());
        if (point == null) {
            point = marker.startPoint();
        }

        if (point == null || point.railSegment() == null) {
            return null;
        }

        return RailTrace.build(point.railSegment(), RailTrace.sampleCount(point.railSegment())).pointAtDistance(point.distanceAlong());
    }
}
