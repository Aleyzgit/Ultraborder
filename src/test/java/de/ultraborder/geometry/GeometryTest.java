package de.ultraborder.geometry;

import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.BorderShape;
import de.ultraborder.model.WallDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test void playerWidthClosesFiniteWallEndpointGap() {
        WallDefinition wall = wall(false, true);
        assertFalse(Geometry.crosses(wall, 10.2, 64, -2, 10.2, 64, 2));
        assertTrue(Geometry.crosses(wall, 10.2, 64, -2, 10.2, 64, 2, 0.31));
        assertTrue(Geometry.crosses(wall, -0.2, 64, 2, -0.2, 64, -2, 0.31));
        assertFalse(Geometry.crosses(wall, 10.5, 64, -2, 10.5, 64, 2, 0.31));
    }

    @Test void infiniteWallExtendsPastItsEnds() {
        assertTrue(Geometry.crosses(wall(true, true), 20, 64, -2, 20, 64, 2));
    }

    @Test void fastMovementCannotTunnelThroughWall() {
        assertTrue(Geometry.crosses(wall(false, true), 5, 64, -100, 5, 64, 100, 0.31));
    }

    @Test void clearanceZoneBlocksApproachButAllowsSlidingAndRetreat() {
        WallDefinition wall = wall(false, true);
        assertTrue(Geometry.collides(wall, 5, 64, 1, 5, 64, 0.2, 0.41));
        assertTrue(Geometry.collides(wall, 5, 64, 0.2, 5, 64, -0.2, 0.41));
        assertFalse(Geometry.collides(wall, 5, 64, 0.2, 6, 64, 0.2, 0.41));
        assertFalse(Geometry.collides(wall, 5, 64, 0.2, 5, 64, 0.3, 0.41));
    }

    @Test void clearanceZoneSealsAWorldBorderIntersectionAtWallEnd() {
        WallDefinition wall = wall(false, true);
        assertTrue(Geometry.collides(wall, 10.35, 64, 1, 10.35, 64, 0.2, 0.41));
        assertFalse(Geometry.collides(wall, 10.5, 64, 1, 10.5, 64, 0.2, 0.41));
    }

    @Test void detectsPlayersAlreadyInsideTheWallZone() {
        WallDefinition wall = wall(false, true);
        assertTrue(Geometry.isWithinWallZone(wall, 5, 64, 0.2, 0.41));
        assertTrue(Geometry.isWithinWallZone(wall, 10.35, 64, 0.2, 0.41));
        assertFalse(Geometry.isWithinWallZone(wall, 5, 64, 0.5, 0.41));
        assertFalse(Geometry.isWithinWallZone(wall, 10.5, 64, 0.2, 0.41));
    }

    @Test void safeSideAnchorRejectsDesyncedMountOnOppositeSide() {
        WallDefinition wall = wall(false, true);
        assertTrue(Geometry.isOppositeSide(wall, 5, 1, 5, -0.05));
        assertTrue(Geometry.isOppositeSide(wall, 5, -1, 5, 0.05));
        assertFalse(Geometry.isOppositeSide(wall, 5, 1, 5, 0.05));
    }

    @Test void clampsToAssignedSideLikeATwoSidedWorldBorder() {
        WallDefinition wall = wall(false, true);
        Geometry.Point2 positive = Geometry.clampToWallSide(wall, 5, -2, 1, 0.41);
        assertEquals(5, positive.x(), 1.0e-9);
        assertEquals(0.41, positive.z(), 1.0e-9);
        Geometry.Point2 negative = Geometry.clampToWallSide(wall, 5, 2, -1, 0.41);
        assertEquals(5, negative.x(), 1.0e-9);
        assertEquals(-0.41, negative.z(), 1.0e-9);
    }

    @Test void finiteHeightAllowsMovementAboveWall() {
        WallDefinition wall = new WallDefinition("test", "world", 0, 50, 0, 10, 70, 0, false, false, true);
        assertTrue(Geometry.crosses(wall, 5, 60, -2, 5, 60, 2));
        assertFalse(Geometry.crosses(wall, 5, 80, -2, 5, 80, 2));
    }

    @Test void clampsEntityInsideCircularBorder() {
        BorderDefinition circle = new BorderDefinition("world", BorderShape.CIRCLE, 10, -5, 10, true);
        Geometry.Point2 result = Geometry.clampInside(circle, 30, -5, 1);
        assertEquals(19, result.x(), 1.0e-9);
        assertEquals(-5, result.z(), 1.0e-9);
        assertTrue(Geometry.isInside(circle, result.x(), result.z(), 1));
    }

    @Test void clampsEntityInsideSquareBorder() {
        BorderDefinition square = new BorderDefinition("world", BorderShape.SQUARE, 10, -5, 10, true);
        Geometry.Point2 result = Geometry.clampInside(square, 30, -30, 2);
        assertEquals(18, result.x(), 1.0e-9);
        assertEquals(-13, result.z(), 1.0e-9);
        assertTrue(Geometry.isInside(square, result.x(), result.z(), 2));
    }

    @Test void measuresDistanceToFiniteAndInfiniteWalls() {
        assertEquals(2, Geometry.distanceToWall(wall(false, true), 5, 64, 2), 1.0e-9);
        assertEquals(2, Geometry.distanceToWall(wall(false, true), 12, 64, 0), 1.0e-9);
        assertEquals(0, Geometry.distanceToWall(wall(true, true), 12, 64, 0), 1.0e-9);
    }

    @Test void measuresDistanceToCircleAndSquareBorderBoundaries() {
        BorderDefinition circle = new BorderDefinition("world", BorderShape.CIRCLE, 0, 0, 10, true);
        BorderDefinition square = circle.withShape(BorderShape.SQUARE);
        assertEquals(2, Geometry.distanceToBorderBoundary(circle, 8, 0), 1.0e-9);
        assertEquals(2, Geometry.distanceToBorderBoundary(circle, 12, 0), 1.0e-9);
        assertEquals(1, Geometry.distanceToBorderBoundary(square, 9, 3), 1.0e-9);
        assertEquals(Math.sqrt(8), Geometry.distanceToBorderBoundary(square, 12, 12), 1.0e-9);
    }

    private static WallDefinition wall(boolean infiniteWidth, boolean infiniteHeight) {
        return new WallDefinition("test", "world", 0, 0, 0, 10, 100, 0, infiniteWidth, infiniteHeight, true);
    }
}
