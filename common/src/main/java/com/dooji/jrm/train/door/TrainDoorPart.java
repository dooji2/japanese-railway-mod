package com.dooji.jrm.train.door;

import java.util.List;

public record TrainDoorPart(TrainDoorSide side, TrainDoorAxis axis, double slideDistance, int pairSize, double direction, List<String> materials) {
    public TrainDoorPart {
        if (materials == null) {
            materials = List.of();
        }

        if (pairSize < 1) {
            pairSize = 1;
        }

        if (direction == 0.0) {
            direction = 1.0;
        }
    }

    public boolean isEmpty() {
        return materials.isEmpty();
    }
}
