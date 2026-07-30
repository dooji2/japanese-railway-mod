package com.dooji.jrm.train.door;

import java.util.List;

public record TrainDoorPart(String id, TrainDoorSide side, TrainDoorAxis axis, double slideDistance, double direction, List<String> parts) {
    public TrainDoorPart {
        if (id == null) {
            id = "";
        }

        if (parts == null) {
            parts = List.of();
        }

        if (direction == 0.0) {
            direction = 1.0;
        }
    }

    public boolean isEmpty() {
        return id.isEmpty() || parts.isEmpty();
    }
}
