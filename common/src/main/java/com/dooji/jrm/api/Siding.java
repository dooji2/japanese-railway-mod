package com.dooji.jrm.api;

import java.util.List;

public record Siding(int id, String name, List<Path> path, RailPoint start, RailPoint end) {
}
