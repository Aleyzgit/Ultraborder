package de.ultraborder.model;

import java.util.Locale;

public enum BorderShape {
    CIRCLE,
    SQUARE;

    public static BorderShape parse(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "circle", "kreis", "round", "rund" -> CIRCLE;
            case "square", "quadrat", "vanilla" -> SQUARE;
            default -> throw new IllegalArgumentException("Unbekannte Form: " + value);
        };
    }
}
