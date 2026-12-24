package com.dooji.jrm.rail;

import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.network.SelectionHintPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class RailLinkManager {
    private static final HashMap<UUID, Selection> selections = new HashMap<>();

    public static void handleUse(ServerLevel level, BlockPos blockPos, ServerPlayer player, boolean unlinkMode) {
        if (unlinkMode) {
            unlink(level, blockPos);
            selections.remove(player.getUUID());
            clearHint(player);
            return;
        }

        handleSelection(level, player, blockPos);
    }

    public static void handleSelection(ServerLevel level, ServerPlayer player, BlockPos blockPos) {
        Selection selection = selections.get(player.getUUID());
        if (selection == null || !selection.dimension.equals(level.dimension())) {
            selections.put(player.getUUID(), new Selection(level.dimension(), blockPos));
            showHint(player, "message.jrm.rail_link.first_selected");
            return;
        }

        if (selection.blockPos().equals(blockPos)) {
            selections.remove(player.getUUID());
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.selection_canceled"), true);
            return;
        }

        BlockState startState = level.getBlockState(selection.blockPos());
        BlockState endState = level.getBlockState(blockPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            selections.remove(player.getUUID());
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.selection_canceled"), true);
            return;
        }

        clearHint(player);
        if (!connect(level, selection.blockPos(), blockPos)) {
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.link_failed"), true);
        }
        selections.remove(player.getUUID());
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Selection>> iterator = selections.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Selection> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                iterator.remove();
                continue;
            }

            Selection selection = entry.getValue();
            if (!player.level().dimension().equals(selection.dimension())) {
                iterator.remove();
                clearHint(player);
                continue;
            }

            if (!(player.serverLevel().getBlockState(selection.blockPos()).getBlock() instanceof RailNodeBlock)) {
                iterator.remove();
                clearHint(player);
            }
        }
    }

    public static boolean connect(Level level, BlockPos aPos, BlockPos bPos) {
        RailNodeBlockEntity a = (RailNodeBlockEntity) level.getBlockEntity(aPos);
        RailNodeBlockEntity b = (RailNodeBlockEntity) level.getBlockEntity(bPos);
        boolean addedA = a.addLink(bPos);
        boolean addedB = b.addLink(aPos);
        if (!addedA || !addedB) {
            if (addedA) {
                a.removeLink(bPos);
            }

            if (addedB) {
                b.removeLink(aPos);
            }

            return false;
        }

        if (level instanceof ServerLevel serverLevel) {
            RailNetworkRegistry railNetwork = RailNetworkRegistry.get(level);
            boolean wasJunctionA = railNetwork.hasIndexedJunction(aPos);
            boolean wasJunctionB = railNetwork.hasIndexedJunction(bPos);
            railNetwork.refreshNode(level, aPos);
            railNetwork.refreshNode(level, bPos);
            RailSegmentIndex.get(level).refreshNode(level, aPos);
            RailSegmentIndex.get(level).refreshNode(level, bPos);

            if ((!wasJunctionA && railNetwork.hasIndexedJunction(aPos)) || (!wasJunctionB && railNetwork.hasIndexedJunction(bPos))) {
                ScriptSync.broadcastTrack(serverLevel);
            }
        }

        return true;
    }

    public static boolean unlink(ServerLevel level, BlockPos blockPos) {
        BlockEntity blockEntity = level.getBlockEntity(blockPos);
        if (!(blockEntity instanceof RailNodeBlockEntity node)) {
            return false;
        }

        List<BlockPos> links = node.getLinkPositions();
        if (links.isEmpty()) {
            return false;
        }

        node.clearLinks();
        RailNetworkRegistry railNetwork = RailNetworkRegistry.get(level);
        boolean junctionRemoved = railNetwork.hasIndexedJunction(blockPos);
        railNetwork.removeNode(blockPos);
        RailSegmentIndex.get(level).refreshNode(level, blockPos);

        for (BlockPos link : links) {
            boolean wasJunction = railNetwork.hasIndexedJunction(link);
            removeLink(level, link, blockPos);
            junctionRemoved |= wasJunction && !railNetwork.hasIndexedJunction(link);
        }

        if (junctionRemoved) {
            ScriptSync.broadcastTrack(level);
        }

        ScenarioPlatformMarkerRegistry.removeInvalidMarkers(level);
        return true;
    }

    public static void removeLink(Level level, BlockPos blockPos, BlockPos link) {
        BlockEntity blockEntity = level.getBlockEntity(blockPos);
        if (blockEntity instanceof RailNodeBlockEntity node && node.removeLink(link) && !level.isClientSide) {
            RailNetworkRegistry.get(level).refreshNode(level, blockPos);
            RailSegmentIndex.get(level).refreshNode(level, blockPos);
        }
    }

    private static void showHint(ServerPlayer player, String messageKey) {
        Services.PLATFORM.sendToPlayer(player, new SelectionHintPayload(SelectionHintPayload.Source.RAIL_LINK, messageKey));
    }

    private static void clearHint(ServerPlayer player) {
        Services.PLATFORM.sendToPlayer(player, SelectionHintPayload.clear(SelectionHintPayload.Source.RAIL_LINK));
    }

    private record Selection(ResourceKey<Level> dimension, BlockPos blockPos) {}
}
