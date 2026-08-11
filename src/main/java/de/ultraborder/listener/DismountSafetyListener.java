package de.ultraborder.listener;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.geometry.Geometry;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class DismountSafetyListener implements Listener {
    private static final double PLAYER_MARGIN = 0.31;

    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final WallProtectionListener wallProtection;
    private final Map<UUID, Long> pendingChecks = new HashMap<>();
    private long nextCheckId;

    public DismountSafetyListener(UltraBorderPlugin plugin, BorderStore store,
                                  WallProtectionListener wallProtection) {
        this.plugin = plugin;
        this.store = store;
        this.wallProtection = wallProtection;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Location mountSide = event.getDismounted().getLocation().clone();
        long checkId = ++nextCheckId;
        pendingChecks.put(player.getUniqueId(), checkId);
        plugin.getServer().getScheduler().runTask(plugin, () -> correct(player, mountSide, checkId, false));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> correct(player, mountSide, checkId, true), 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        pendingChecks.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingChecks.remove(event.getPlayer().getUniqueId());
    }

    private void correct(Player player, Location mountSide, long checkId, boolean lastCheck) {
        if (!Long.valueOf(checkId).equals(pendingChecks.get(player.getUniqueId()))) return;
        if (!player.isOnline() || player.isInsideVehicle()) {
            if (lastCheck) pendingChecks.remove(player.getUniqueId(), checkId);
            return;
        }
        Location current = player.getLocation();
        Location safe = current.clone();
        boolean changed = false;

        if (!WallProtectionListener.canBypass(player)
            && wallProtection.crossesWall(mountSide, current, PLAYER_MARGIN)) {
            safe = mountSide.clone().add(0.0, 0.5, 0.0);
            safe.setYaw(current.getYaw());
            safe.setPitch(current.getPitch());
            changed = true;
        }

        if (!player.hasPermission("ultraborder.bypass")) {
            BorderDefinition border = store.border(safe.getWorld().getName())
                .filter(BorderDefinition::enabled).orElse(null);
            if (border != null && !Geometry.isInside(border, safe.getX(), safe.getZ(), PLAYER_MARGIN)) {
                Geometry.Point2 point = Geometry.clampInside(border, safe.getX(), safe.getZ(), PLAYER_MARGIN);
                safe.setX(point.x());
                safe.setZ(point.z());
                changed = true;
            }
        }

        if (changed) {
            player.setVelocity(new Vector());
            player.teleport(safe, PlayerTeleportEvent.TeleportCause.PLUGIN);
        }
        if (lastCheck) pendingChecks.remove(player.getUniqueId(), checkId);
    }
}
