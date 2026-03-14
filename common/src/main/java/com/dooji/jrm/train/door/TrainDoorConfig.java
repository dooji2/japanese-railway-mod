package com.dooji.jrm.train.door;

import java.util.List;

public record TrainDoorConfig(double slideDistance, double speedSeconds, double soundDelaySeconds, double openDelaySeconds, double closeDelaySeconds, List<TrainDoorPart> parts) {
    public TrainDoorConfig {
        if (parts == null) {
            parts = List.of();
        }
    }

    public boolean isEmpty() {
        return parts.isEmpty();
    }
}
