package com.dooji.jrm;

import com.dooji.jrm.command.JRMCommands;
import net.minecraft.commands.Commands;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;

@Mod(Constants.MOD_ID)
public class JRMMod {
    public JRMMod() {
        JRMCommon.init();
        MinecraftForge.EVENT_BUS.addListener(JRMMod::registerCommands);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        JRMCommands.register(event.getDispatcher(), event.getCommandSelection() == Commands.CommandSelection.INTEGRATED);
    }
}