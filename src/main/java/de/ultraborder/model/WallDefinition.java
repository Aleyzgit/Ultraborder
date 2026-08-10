package de.ultraborder.model;

public record WallDefinition(String name, String world, double x1, double y1, double z1,
                             double x2, double y2, double z2,
                             boolean infiniteWidth, boolean infiniteHeight, boolean enabled) {
    public WallDefinition {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name fehlt");
        if (world == null || world.isBlank()) throw new IllegalArgumentException("world fehlt");
        if (Math.hypot(x2 - x1, z2 - z1) < 0.01) throw new IllegalArgumentException("Pos1 und Pos2 müssen in X/Z verschieden sein");
    }

    public WallDefinition withCenter(double x, double z) {
        double dx = x - (x1 + x2) / 2.0;
        double dz = z - (z1 + z2) / 2.0;
        return new WallDefinition(name, world, x1 + dx, y1, z1 + dz, x2 + dx, y2, z2 + dz,
            infiniteWidth, infiniteHeight, enabled);
    }

    public WallDefinition withInfiniteWidth(boolean value) {
        return new WallDefinition(name, world, x1, y1, z1, x2, y2, z2, value, infiniteHeight, enabled);
    }

    public WallDefinition withInfiniteHeight(boolean value) {
        return new WallDefinition(name, world, x1, y1, z1, x2, y2, z2, infiniteWidth, value, enabled);
    }
}
