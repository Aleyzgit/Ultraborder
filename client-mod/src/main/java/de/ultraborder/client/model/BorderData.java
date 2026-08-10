package de.ultraborder.client.model;

public record BorderData(Shape shape, double centerX, double centerZ, double radius) {
    public enum Shape { CIRCLE, SQUARE }
}
