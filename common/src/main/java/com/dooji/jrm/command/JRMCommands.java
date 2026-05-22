package com.dooji.jrm.command;

import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.network.ScenarioNetworkSyncPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class JRMCommands {
    private JRMCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("jrm")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("station")
                        .then(Commands.literal("tp")
                                .then(Commands.argument("station", StringArgumentType.greedyString())
                                        .suggests((context, builder) -> suggestStationNames(context, builder, false))
                                        .executes(JRMCommands::teleportToStation)))
                        .then(Commands.literal("set")
                                .then(Commands.argument("station", StringArgumentType.string())
                                        .suggests((context, builder) -> suggestStationNames(context, builder, true))
                                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                                .executes(JRMCommands::setStationPosition))))));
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
