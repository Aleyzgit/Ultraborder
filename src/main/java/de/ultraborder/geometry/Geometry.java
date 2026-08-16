package de.ultraborder.geometry;

import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.BorderShape;
import de.ultraborder.model.WallDefinition;

public final class Geometry {
    private static final double EPSILON = 1.0e-9;

    private Geometry() {}

    public static boolean isInside(BorderDefinition border, double x, double z, double margin) {
        double allowed = Math.max(0, border.radius() - margin);
        double dx = x - border.centerX();
        double dz = z - border.centerZ();
        if (border.shape() == BorderShape.CIRCLE) {
            return dx * dx + dz * dz <= allowed * allowed;
        }
        return Math.abs(dx) <= allowed && Math.abs(dz) <= allowed;
    }

    public static Point2 clampInside(BorderDefinition border, double x, double z, double margin) {
        double allowed = Math.max(0, border.radius() - margin);
        double dx = x - border.centerX();
        double dz = z - border.centerZ();
        if (border.shape() == BorderShape.SQUARE) {
            return new Point2(border.centerX() + clamp(dx, -allowed, allowed),
                border.centerZ() + clamp(dz, -allowed, allowed));
        }

        double distance = Math.hypot(dx, dz);
        if (distance <= allowed || distance < EPSILON) return new Point2(x, z);
        double scale = allowed / distance;
        return new Point2(border.centerX() + dx * scale, border.centerZ() + dz * scale);
    }

    public static double distanceToBorderBoundary(BorderDefinition border, double x, double z) {
        double dx = Math.abs(x - border.centerX());
        double dz = Math.abs(z - border.centerZ());
        if (border.shape() == BorderShape.CIRCLE) {
            return Math.abs(Math.hypot(dx, dz) - border.radius());
        }
        if (dx <= border.radius() && dz <= border.radius()) {
            return border.radius() - Math.max(dx, dz);
        }
        return Math.hypot(Math.max(0.0, dx - border.radius()),
            Math.max(0.0, dz - border.radius()));
    }

    public record Point2(double x, double z) {}

    public static boolean collides(WallDefinition wall,
                                   double fromX, double fromY, double fromZ,
                                   double toX, double toY, double toZ,
                                   double clearance) {
        double safeClearance = Math.max(0.0, clearance);
        if (safeClearance < EPSILON) {
            return crosses(wall, fromX, fromY, fromZ, toX, toY, toZ);
        }
        if (!wall.infiniteHeight()) {
            double minY = Math.min(wall.y1(), wall.y2());
            double maxY = Math.max(wall.y1(), wall.y2()) + 1.0;
            if (Math.max(fromY, toY) < minY || Math.min(fromY, toY) > maxY) return false;
        }

        double length = Math.hypot(wall.x2() - wall.x1(), wall.z2() - wall.z1());
        if (length < EPSILON) return false;
        double fromDistance = signedDistance(wall, fromX, fromZ);
        double toDistance = signedDistance(wall, toX, toZ);

        if (fromDistance * toDistance <= 0.0
            && crosses(wall, fromX, fromY, fromZ, toX, toY, toZ, safeClearance)) {
            return true;
        }

        double toProjection = projectionBlocks(wall, toX, toZ);
        boolean toWithinWidth = wall.infiniteWidth()
            || (toProjection >= -safeClearance && toProjection <= length + safeClearance);
        if (!toWithinWidth || Math.abs(toDistance) >= safeClearance) return false;

        double fromProjection = projectionBlocks(wall, fromX, fromZ);
        boolean fromWithinWidth = wall.infiniteWidth()
            || (fromProjection >= -safeClearance && fromProjection <= length + safeClearance);
        boolean fromInsideZone = fromWithinWidth && Math.abs(fromDistance) < safeClearance;
        if (!fromInsideZone) return true;

        boolean sameSide = fromDistance * toDistance >= 0.0;
        boolean movingAwayOrParallel = Math.abs(toDistance) + EPSILON >= Math.abs(fromDistance);
        return !sameSide || !movingAwayOrParallel;
    }

    public static double signedDistance(WallDefinition wall, double x, double z) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        if (length < EPSILON) return 0.0;
        return cross(dx, dz, x - wall.x1(), z - wall.z1()) / length;
    }

    public static double distanceToWall(WallDefinition wall, double x, double y, double z) {
        if (!wall.infiniteHeight()) {
            double minY = Math.min(wall.y1(), wall.y2());
            double maxY = Math.max(wall.y1(), wall.y2()) + 1.0;
            if (y < minY) return Math.hypot(minY - y, horizontalDistanceToWall(wall, x, z));
            if (y > maxY) return Math.hypot(y - maxY, horizontalDistanceToWall(wall, x, z));
        }
        return horizontalDistanceToWall(wall, x, z);
    }

    public static boolean isOppositeSide(WallDefinition wall,
                                         double anchorX, double anchorZ,
                                         double destinationX, double destinationZ) {
        double anchorSide = signedDistance(wall, anchorX, anchorZ);
        double destinationSide = signedDistance(wall, destinationX, destinationZ);
        return Math.abs(anchorSide) > EPSILON && anchorSide * destinationSide < 0.0;
    }

    public static Point2 clampToWallSide(WallDefinition wall, double x, double z,
                                         double side, double clearance) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        if (length < EPSILON) return new Point2(x, z);
        double direction = side < 0.0 ? -1.0 : 1.0;
        double distance = signedDistance(wall, x, z) * direction;
        double correction = Math.max(0.0, Math.max(0.0, clearance) - distance);
        return new Point2(x + (-dz / length) * direction * correction,
            z + (dx / length) * direction * correction);
    }

    public static boolean isWithinWallZone(WallDefinition wall, double x, double y, double z,
                                           double clearance) {
        double safeClearance = Math.max(0.0, clearance);
        if (!wall.infiniteHeight()) {
            double minY = Math.min(wall.y1(), wall.y2());
            double maxY = Math.max(wall.y1(), wall.y2()) + 1.0;
            if (y < minY || y > maxY) return false;
        }
        if (Math.abs(signedDistance(wall, x, z)) >= safeClearance) return false;
        if (wall.infiniteWidth()) return true;
        double length = Math.hypot(wall.x2() - wall.x1(), wall.z2() - wall.z1());
        double projection = projectionBlocks(wall, x, z);
        return projection >= -safeClearance && projection <= length + safeClearance;
    }

    public static Point2 outwardNormal(WallDefinition wall, double fromX, double fromZ,
                                       double attemptedX, double attemptedZ) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        if (length < EPSILON) return new Point2(0.0, 0.0);
        double side = signedDistance(wall, fromX, fromZ);
        if (Math.abs(side) < EPSILON) side = -signedDistance(wall, attemptedX, attemptedZ);
        double direction = side < 0.0 ? -1.0 : 1.0;
        return new Point2(-dz / length * direction, dx / length * direction);
    }

    public static boolean crosses(WallDefinition wall,
                                  double fromX, double fromY, double fromZ,
                                  double toX, double toY, double toZ) {
        return crosses(wall, fromX, fromY, fromZ, toX, toY, toZ, 0.0);
    }

    public static boolean crosses(WallDefinition wall,
                                  double fromX, double fromY, double fromZ,
                                  double toX, double toY, double toZ,
                                  double endpointMargin) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double fromSide = cross(dx, dz, fromX - wall.x1(), fromZ - wall.z1());
        double toSide = cross(dx, dz, toX - wall.x1(), toZ - wall.z1());

        if (Math.abs(fromSide) < EPSILON && Math.abs(toSide) < EPSILON) return false;
        if (fromSide * toSide > 0) return false;

        double denominator = fromSide - toSide;
        if (Math.abs(denominator) < EPSILON) return false;
        double movementT = fromSide / denominator;
        if (movementT < 0 || movementT > 1) return false;

        double hitX = fromX + (toX - fromX) * movementT;
        double hitY = fromY + (toY - fromY) * movementT;
        double hitZ = fromZ + (toZ - fromZ) * movementT;

        if (!wall.infiniteHeight()) {
            double minY = Math.min(wall.y1(), wall.y2());
            double maxY = Math.max(wall.y1(), wall.y2()) + 1.0;
            if (hitY < minY || hitY > maxY) return false;
        }

        if (wall.infiniteWidth()) return true;
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared < EPSILON) return false;
        double segmentT = ((hitX - wall.x1()) * dx + (hitZ - wall.z1()) * dz) / lengthSquared;
        double marginT = Math.max(0.0, endpointMargin) / Math.sqrt(lengthSquared);
        return segmentT >= -marginT && segmentT <= 1 + marginT;
    }

    public static double projection(WallDefinition wall, double x, double z) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        return ((x - wall.x1()) * dx + (z - wall.z1()) * dz) / (dx * dx + dz * dz);
    }

    private static double projectionBlocks(WallDefinition wall, double x, double z) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        if (length < EPSILON) return 0.0;
        return ((x - wall.x1()) * dx + (z - wall.z1()) * dz) / length;
    }

    private static double horizontalDistanceToWall(WallDefinition wall, double x, double z) {
        if (wall.infiniteWidth()) return Math.abs(signedDistance(wall, x, z));
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared < EPSILON) return Math.hypot(x - wall.x1(), z - wall.z1());
        double t = clamp(((x - wall.x1()) * dx + (z - wall.z1()) * dz) / lengthSquared, 0.0, 1.0);
        double closestX = wall.x1() + dx * t;
        double closestZ = wall.z1() + dz * t;
        return Math.hypot(x - closestX, z - closestZ);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double cross(double ax, double az, double bx, double bz) {
        return ax * bz - az * bx;
    }
}
