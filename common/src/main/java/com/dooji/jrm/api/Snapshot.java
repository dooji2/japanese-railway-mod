package com.dooji.jrm.api;

import java.util.List;

public record Snapshot(
        List<Rail> rails,
        List<Train> trains,
        List<Station> stations,
        List<Route> routes,
        List<Platform> platforms,
        List<Siding> sidings,
        List<Service> services
) {
}
