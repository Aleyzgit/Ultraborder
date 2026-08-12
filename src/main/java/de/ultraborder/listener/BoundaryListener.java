package de.ultraborder.listener;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.geometry.Geometry;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BoundaryListener implements Listener {
    private static final double PLAYER_MARGIN = 0.31;
    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final Map<UUID, Location> lastSafeWallLocations = new HashMap<>();

    public BoundaryListener(UltraBorderPlugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent || event.getTo() == null || event.getPlayer().hasPermission("ultraborder.bypass")) return;
        Player player = event.getPlayer();
        ensureSafeAnchor(player, event.getFrom());
        Location destination = event.getTo();
        boolean clampedToBorder = !managedVehicle(player) && borderBlocksDestination(destination);
        if (clampedToBorder) destination = clampInsideBorder(destination);

        WallDefinition collision = samePosition(event.getFrom(), destination)
            ? null : wallCollision(player, event.getFrom(), destination, true);
        if (collision != null) {
            destination = clampToPlayerSide(player, collision, event.getFrom(), destination);
            if (borderBlocksDestination(destination)) destination = clampInsideBorder(destination);
            event.setTo(destination);
            repel(player, collision, event.getFrom(), destination);
        } else if (clampedToBorder) {
            event.setTo(destination);
        }
        Location accepted = collision == null ? destination : event.getFrom();
        rememberSafeLocation(player, accepted);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null) return;
        Player player = event.getPlayer();
        if (player.hasPermission("ultraborder.bypass")) {
            rememberSafeLocation(player, event.getTo());
            return;
        }
        if (borderBlocksDestination(event.getTo())) {
            event.setCancelled(true);
            return;
        }
        if (restrictedWallTeleport(event)) {
            ensureSafeAnchor(player, event.getFrom());
            WallDefinition collision = wallCollision(player, event.getFrom(), event.getTo(), false);
            if (collision != null) {
                Location anchor = lastSafeWallLocations.get(player.getUniqueId());
                if (isUsableAnchor(anchor, event.getFrom())) {
                    Location safe = anchor.clone();
                    safe.setYaw(event.getTo().getYaw());
                    safe.setPitch(event.getTo().getPitch());
                    event.setTo(safe);
                } else {
                    event.setCancelled(true);
                }
                player.setVelocity(new Vector());
                return;
            }
        }
        rememberSafeLocation(player, event.getTo());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        ensureSafeAnchor(event.getPlayer(), event.getPlayer().getLocation());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastSafeWallLocations.remove(event.getPlayer().getUniqueId());
    }

    private WallDefinition wallCollision(Player player, Location from, Location to, boolean skipMountedPlayer) {
        if (from.getWorld() != to.getWorld()) return null;
        if (!skipMountedPlayer || !player.isInsideVehicle()) {
            for (WallDefinition wall : store.walls(to.getWorld().getName())) {
                if (!wall.enabled()) continue;
                Location anchor = lastSafeWallLocations.get(player.getUniqueId());
                if (Geometry.isWithinWallZone(wall, from.getX(), from.getY(), from.getZ(), wallClearance())
                    && isUsableAnchor(anchor, from)) {
                    if (Geometry.isOppositeSide(wall, anchor.getX(), anchor.getZ(),
                        to.getX(), to.getZ())) return wall;
                }
                if (Geometry.collides(wall,
                    from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), wallClearance())) {
                    return wall;
                }
            }
        }
        return null;
    }

    private void repel(Player player, WallDefinition wall, Location from, Location attempted) {
        Geometry.Point2 normal = Geometry.outwardNormal(wall, from.getX(), from.getZ(),
            attempted.getX(), attempted.getZ());
        Vector velocity = player.getVelocity();
        double outwardSpeed = velocity.getX() * normal.x() + velocity.getZ() * normal.z();
        double knockback = Math.max(0.0, plugin.getConfig().getDouble("wall-physics.knockback", 0.45));
        double addition = Math.max(0.0, knockback - outwardSpeed);
        velocity.setX(velocity.getX() + normal.x() * addition);
        velocity.setZ(velocity.getZ() + normal.z() * addition);
        player.setVelocity(velocity);
    }

    private Location clampToPlayerSide(Player player, WallDefinition wall, Location from, Location attempted) {
        Location anchor = lastSafeWallLocations.get(player.getUniqueId());
        double side = isUsableAnchor(anchor, from)
            ? Geometry.signedDistance(wall, anchor.getX(), anchor.getZ())
            : Geometry.signedDistance(wall, from.getX(), from.getZ());
        if (Math.abs(side) < 1.0e-9) side = -Geometry.signedDistance(wall, attempted.getX(), attempted.getZ());
        Geometry.Point2 point = Geometry.clampToWallSide(wall, attempted.getX(), attempted.getZ(),
            side, wallClearance());
        Location safe = attempted.clone();
        safe.setX(point.x());
        safe.setZ(point.z());
        return safe;
    }

    private double wallClearance() {
        return PLAYER_MARGIN
            + Math.max(0.0, plugin.getConfig().getDouble("wall-physics.extra-clearance", 0.1));
    }

    private void rememberSafeLocation(Player player, Location location) {
        if (location.getWorld() == null || insideAnyWallZone(location)) return;
        lastSafeWallLocations.put(player.getUniqueId(), location.clone());
    }

    private void ensureSafeAnchor(Player player, Location location) {
        if (location.getWorld() == null) return;
        if (!insideAnyWallZone(location)) {
            rememberSafeLocation(player, location);
            return;
        }
        if (isUsableAnchor(lastSafeWallLocations.get(player.getUniqueId()), location)) return;

        Location safe = location.clone();
        for (WallDefinition wall : store.walls(location.getWorld().getName())) {
            if (!wall.enabled() || !Geometry.isWithinWallZone(wall,
                safe.getX(), safe.getY(), safe.getZ(), wallClearance())) continue;
            double distance = Math.abs(Geometry.signedDistance(wall, safe.getX(), safe.getZ()));
            Geometry.Point2 normal = Geometry.outwardNormal(wall, safe.getX(), safe.getZ(), safe.getX(), safe.getZ());
            double correction = wallClearance() - distance + 0.05;
            safe.add(normal.x() * correction, 0.0, normal.z() * correction);
        }
        if (borderBlocksDestination(safe)) safe = clampInsideBorder(safe);
        lastSafeWallLocations.put(player.getUniqueId(), safe);
    }

    private boolean insideAnyWallZone(Location location) {
        for (WallDefinition wall : store.walls(location.getWorld().getName())) {
            if (wall.enabled() && Geometry.isWithinWallZone(wall,
                location.getX(), location.getY(), location.getZ(), wallClearance())) return true;
        }
        return false;
    }

    private static boolean isUsableAnchor(Location anchor, Location reference) {
        return anchor != null && anchor.getWorld() == reference.getWorld();
    }

    private static boolean restrictedWallTeleport(PlayerTeleportEvent event) {
        return !event.getCause().name().equals("COMMAND");
    }

    private boolean managedVehicle(Player player) {
        return player.isInsideVehicle()
            && plugin.getConfig().getBoolean("world-border-entities.enabled", true)
            && plugin.getConfig().getBoolean("world-border-entities.keep-entities-inside", true);
    }

    private Location clampInsideBorder(Location location) {
        BorderDefinition border = store.border(location.getWorld().getName()).orElse(null);
        if (border == null || !border.enabled()) return location;
        Geometry.Point2 point = Geometry.clampInside(border, location.getX(), location.getZ(), PLAYER_MARGIN);
        Location safe = location.clone();
        safe.setX(point.x());
        safe.setZ(point.z());
        return safe;
    }

    private boolean borderBlocksDestination(Location to) {
        BorderDefinition border = store.border(to.getWorld().getName()).orElse(null);
        return border != null && border.enabled() && !Geometry.isInside(border, to.getX(), to.getZ(), PLAYER_MARGIN);
    }

    private static boolean samePosition(Location a, Location b) {
        return a.getX() == b.getX() && a.getY() == b.getY() && a.getZ() == b.getZ();
    }
}
