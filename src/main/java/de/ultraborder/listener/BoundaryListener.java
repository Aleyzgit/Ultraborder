package de.ultraborder.listener;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.geometry.Geometry;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

public final class BoundaryListener implements Listener {
    private static final double PLAYER_MARGIN = 0.31;
    private final UltraBorderPlugin plugin;
    private final BorderStore store;

    public BoundaryListener(UltraBorderPlugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent || event.getTo() == null || event.getPlayer().hasPermission("ultraborder.bypass")) return;
        Player player = event.getPlayer();
        Location destination = event.getTo();
        boolean clampedToBorder = !managedVehicle(player) && borderBlocksDestination(destination);
        if (clampedToBorder) destination = clampInsideBorder(destination);

        WallDefinition collision = samePosition(event.getFrom(), destination)
            ? null : wallCollision(player, event.getFrom(), destination);
        if (collision != null) {
            event.setTo(event.getFrom());
            repel(player, collision, event.getFrom(), destination);
        } else if (clampedToBorder) {
            event.setTo(destination);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null || event.getPlayer().hasPermission("ultraborder.bypass")) return;
        if (borderBlocksDestination(event.getTo())) event.setCancelled(true);
    }

    private WallDefinition wallCollision(Player player, Location from, Location to) {
        if (from.getWorld() != to.getWorld()) return null;
        if (!player.isInsideVehicle() && player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
            for (WallDefinition wall : store.walls(to.getWorld().getName())) {
                if (wall.enabled() && Geometry.collides(wall,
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

    private double wallClearance() {
        return PLAYER_MARGIN
            + Math.max(0.0, plugin.getConfig().getDouble("wall-physics.extra-clearance", 0.1));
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
