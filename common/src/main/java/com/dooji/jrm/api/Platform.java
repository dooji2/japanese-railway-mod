package com.dooji.jrm.api;

import java.util.List;

public record Platform(
        int id,
        String name,
        String number,
        int dwellSeconds,
        int minDwellSeconds,
        double stopOffsetMeters,
        List<Path> path,
        List<Path> leftStopArea,
        List<Path> rightStopArea,
        RailPoint start,
        RailPoint end
) {
}
