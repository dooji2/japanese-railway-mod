package com.dooji.jrm.client.scenario;

import com.dooji.jrm.scenario.MarkerType;

import java.util.ArrayList;
import java.util.List;

public final class ScenarioPlatformMarkerClient {
    private ScenarioPlatformMarkerClient() {
    }

    public static String markerName(int markerId) {
        return ScenarioMarkerClient.markerName(MarkerType.PLATFORM, markerId);
    }

    public static List<PlatformOption> platformOptions() {
        List<PlatformOption> options = new ArrayList<>();
        for (ScenarioMarkerClient.MarkerOption option : ScenarioMarkerClient.markerOptions(MarkerType.PLATFORM)) {
            options.add(new PlatformOption(option.markerId(), option.displayName()));
        }

        return options;
    }

    public record PlatformOption(int markerId, String displayName) {}
}
