package com.dooji.jrm.registry;

import com.dooji.jrm.rail.menu.StationSignOverlayMenu;
import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.world.inventory.MenuType;

public class JRMMenus {
    public static MenuType<SpeedLimitSignMenu> speedLimitSign;
    public static MenuType<StationSignOverlayMenu> stationSignOverlay;

    public static void setSpeedLimitSign(MenuType<SpeedLimitSignMenu> type) {
        if (speedLimitSign == null) {
            speedLimitSign = type;
        }
    }

    public static void setStationSignOverlay(MenuType<StationSignOverlayMenu> type) {
        if (stationSignOverlay == null) {
            stationSignOverlay = type;
        }
    }
}
