package com.dooji.jrm.api;

import java.util.List;
import java.util.UUID;

public record Route(UUID id, String name, List<Integer> platformIds, List<Path> path) {
}
