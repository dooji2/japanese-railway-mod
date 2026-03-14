package com.dooji.jrm.rail;

public record RailHit(RailSegment railSegment, double bestProgress, double bestDistanceAlong, double bestDistanceSquared, double length) {}
