package com.dooji.jrm.client.scenario;

import com.dooji.jrm.scenario.MarkerType;

import java.util.ArrayList;
import java.util.List;

public final class ScenarioPlatformMarkerClient {
    private ScenarioPlatformMarkerClient() {
    }

    public static List<PlatformOption> platformOptions() {
        List<PlatformOption> options = new ArrayList<>();
        for (ScenarioMarkerClient.MarkerOption option : ScenarioMarkerClient.markerOptions(MarkerType.PLATFORM)) {
            options.add(new PlatformOption(option.markerId(), option.displayName(), option.platformNumber()));
        }

        return options;
    }

    public static PlatformOption platformOption(int markerId) {
        for (ScenarioMarkerClient.MarkerOption option : ScenarioMarkerClient.markerOptions(MarkerType.PLATFORM)) {
            if (option.markerId() == markerId) {
                return new PlatformOption(option.markerId(), option.displayName(), option.platformNumber());
            }
        }

        return null;
    }

    public static String platformLabel(PlatformOption option) {
        if (option == null) {
            return "";
        }

        String platformNumber = option.platformNumber() == null ? "" : option.platformNumber().trim();
        return platformNumber.isEmpty() ? option.displayName() : "[" + platformNumber + "] " + option.displayName();
    }

    public record PlatformOption(int markerId, String displayName, String platformNumber) {}
}
