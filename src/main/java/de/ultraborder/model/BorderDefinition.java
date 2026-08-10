package de.ultraborder.model;

public record BorderDefinition(String world, BorderShape shape, double centerX, double centerZ,
                               double radius, boolean enabled) {
    public BorderDefinition {
        if (world == null || world.isBlank()) throw new IllegalArgumentException("world fehlt");
        if (!Double.isFinite(centerX) || !Double.isFinite(centerZ)) throw new IllegalArgumentException("Ungültige Mitte");
        if (!Double.isFinite(radius) || radius <= 0) throw new IllegalArgumentException("Radius muss > 0 sein");
    }

    public BorderDefinition withCenter(double x, double z) {
        return new BorderDefinition(world, shape, x, z, radius, enabled);
    }

    public BorderDefinition withRadius(double value) {
        return new BorderDefinition(world, shape, centerX, centerZ, value, enabled);
    }

    public BorderDefinition withShape(BorderShape value) {
        return new BorderDefinition(world, value, centerX, centerZ, radius, enabled);
    }
}
