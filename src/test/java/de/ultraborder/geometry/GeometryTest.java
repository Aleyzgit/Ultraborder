package de.ultraborder.geometry;

import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.BorderShape;
import de.ultraborder.model.WallDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeometryTest {
    @Test void circleAndSquareHaveDifferentCorners() {
        BorderDefinition circle = new BorderDefinition("world", BorderShape.CIRCLE, 0, 0, 10, true);
        assertFalse(Geometry.isInside(circle, 9, 9, 0));
        assertTrue(Geometry.isInside(circle.withShape(BorderShape.SQUARE), 9, 9, 0));
    }

    @Test void wallBlocksBothDirections() {
        WallDefinition wall = wall(false, true);
        assertTrue(Geometry.crosses(wall, 5, 64, -2, 5, 64, 2));
        assertTrue(Geometry.crosses(wall, 5, 64, 2, 5, 64, -2));
    }

    @Test void finiteWallDoesNotBlockPastItsEnds() {
        WallDefinition wall = wall(false, true);
        assertFalse(Geometry.crosses(wall, 20, 64, -2, 20, 64, 2));
        assertTrue(Geometry.crosses(wall, 5, 64, -2, 5, 64, 2));
    }

    @Test void infiniteWallExtendsPastItsEnds() {
        assertTrue(Geometry.crosses(wall(true, true), 20, 64, -2, 20, 64, 2));
    }

    @Test void finiteHeightAllowsMovementAboveWall() {
        WallDefinition wall = new WallDefinition("test", "world", 0, 50, 0, 10, 70, 0, false, false, true);
        assertTrue(Geometry.crosses(wall, 5, 60, -2, 5, 60, 2));
        assertFalse(Geometry.crosses(wall, 5, 80, -2, 5, 80, 2));
    }

    private static WallDefinition wall(boolean infiniteWidth, boolean infiniteHeight) {
        return new WallDefinition("test", "world", 0, 0, 0, 10, 100, 0, infiniteWidth, infiniteHeight, true);
    }
}
