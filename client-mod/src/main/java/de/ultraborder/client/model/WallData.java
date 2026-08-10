package de.ultraborder.client.model;

public record WallData(String name, double x1, double y1, double z1,
                       double x2, double y2, double z2,
                       boolean infiniteWidth, boolean infiniteHeight) {}
