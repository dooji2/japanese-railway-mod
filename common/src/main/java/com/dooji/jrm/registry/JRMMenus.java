package com.dooji.jrm.registry;

import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.world.inventory.MenuType;

public class JRMMenus {
    public static MenuType<SpeedLimitSignMenu> speedLimitSign;

    public static void setSpeedLimitSign(MenuType<SpeedLimitSignMenu> type) {
        if (speedLimitSign == null) {
            speedLimitSign = type;
        }
    }
}
