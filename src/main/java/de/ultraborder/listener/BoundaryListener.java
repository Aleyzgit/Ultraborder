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
        if (samePosition(event.getFrom(), event.getTo())) return;
        if (blocked(event.getPlayer(), event.getFrom(), event.getTo())) event.setTo(event.getFrom());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null || event.getPlayer().hasPermission("ultraborder.bypass")) return;
        if (borderBlocksDestination(event.getTo())) event.setCancelled(true);
    }

    private boolean blocked(Player player, Location from, Location to) {
        boolean vehicleIsManaged = player.isInsideVehicle()
            && plugin.getConfig().getBoolean("world-border-entities.enabled", true)
            && plugin.getConfig().getBoolean("world-border-entities.keep-entities-inside", true);
        if (from.getWorld() != to.getWorld()) return !vehicleIsManaged && borderBlocksDestination(to);
        if (!vehicleIsManaged && borderBlocksDestination(to)) return true;
        if (!player.isInsideVehicle() && player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR) {
            for (WallDefinition wall : store.walls(to.getWorld().getName())) {
                if (wall.enabled() && Geometry.crosses(wall, from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean borderBlocksDestination(Location to) {
        BorderDefinition border = store.border(to.getWorld().getName()).orElse(null);
        return border != null && border.enabled() && !Geometry.isInside(border, to.getX(), to.getZ(), PLAYER_MARGIN);
    }

    private static boolean samePosition(Location a, Location b) {
        return a.getX() == b.getX() && a.getY() == b.getY() && a.getZ() == b.getZ();
    }
}
