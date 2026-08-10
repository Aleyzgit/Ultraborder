package de.ultraborder.client.model;

import java.util.List;

public record BorderState(String world, BorderData border, List<WallData> walls) {
    public static final BorderState EMPTY = new BorderState("", null, List.of());
}
