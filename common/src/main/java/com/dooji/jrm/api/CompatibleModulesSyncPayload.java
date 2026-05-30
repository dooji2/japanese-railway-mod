package com.dooji.jrm.api;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public final class CompatibleModulesSyncPayload implements CustomPacketPayload {
    public static final Type<CompatibleModulesSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "compatible_modules_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CompatibleModulesSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.modules.size());
                for (CompatibleModule module : payload.modules) {
                    buffer.writeUtf(module.modId(), 128);
                    buffer.writeUtf(module.name(), 128);
                    buffer.writeUtf(module.description(), 512);
                    buffer.writeUtf(module.iconPath(), 256);
                }
            },
            buffer -> {
                int moduleCount = buffer.readVarInt();
                List<CompatibleModule> modules = new ArrayList<>(moduleCount);
                for (int moduleIndex = 0; moduleIndex < moduleCount; moduleIndex++) {
                    modules.add(new CompatibleModule(
                            buffer.readUtf(128),
                            buffer.readUtf(128),
                            buffer.readUtf(512),
                            buffer.readUtf(256)
                    ));
                }

                return new CompatibleModulesSyncPayload(modules);
            }
    );

    private final List<CompatibleModule> modules;

    public CompatibleModulesSyncPayload(List<CompatibleModule> modules) {
        this.modules = modules == null ? List.of() : List.copyOf(modules);
    }

    public static CompatibleModulesSyncPayload buildServer() {
        return new CompatibleModulesSyncPayload(JRMApi.serverCompatibleModules());
    }

    public static void applyClient(CompatibleModulesSyncPayload payload) {
        JRMApi.setSyncedServerCompatibleModules(payload == null ? List.of() : payload.modules);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
