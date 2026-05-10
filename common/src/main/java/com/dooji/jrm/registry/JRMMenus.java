package com.dooji.jrm.registry;

import com.dooji.jrm.rail.menu.RailwayPidsMenu;
import com.dooji.jrm.rail.menu.RailwaySignOverlayMenu;
import com.dooji.jrm.rail.menu.StationSignOverlayMenu;
import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.world.inventory.MenuType;

public class JRMMenus {
    public static MenuType<SpeedLimitSignMenu> speedLimitSign;
    public static MenuType<StationSignOverlayMenu> stationSignOverlay;
    public static MenuType<RailwaySignOverlayMenu> railwaySignOverlay;
    public static MenuType<RailwayPidsMenu> railwayPids;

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

    public static void setRailwaySignOverlay(MenuType<RailwaySignOverlayMenu> type) {
        if (railwaySignOverlay == null) {
            railwaySignOverlay = type;
        }
    }

    public static void setRailwayPids(MenuType<RailwayPidsMenu> type) {
        if (railwayPids == null) {
            railwayPids = type;
        }
    }
}
