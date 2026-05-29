package com.dooji.jrm.api;

import java.util.List;
import java.util.UUID;

public record Station(UUID id, String name, List<Integer> platformIds, Point position) {
}
