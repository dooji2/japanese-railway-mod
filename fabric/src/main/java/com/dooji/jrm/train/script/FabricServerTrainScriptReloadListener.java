package com.dooji.jrm.train.script;

import com.dooji.jrm.Constants;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class FabricServerTrainScriptReloadListener implements IdentifiableResourceReloadListener {
    private static final ResourceLocation listenerId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "server_train_scripts");

    @Override
    public ResourceLocation getFabricId() {
        return listenerId;
    }

    @Override
    public CompletableFuture<Void> reload(PreparableReloadListener.PreparationBarrier barrier, ResourceManager resourceManager, ProfilerFiller prepareProfiler, ProfilerFiller applyProfiler, Executor prepareExecutor, Executor applyExecutor) {
        return CompletableFuture.runAsync(() -> {}, prepareExecutor)
                .thenCompose(barrier::wait)
                .thenRunAsync(() -> ServerTrainScriptRegistry.instance.onResourceManagerReload(resourceManager), applyExecutor);
    }
}
