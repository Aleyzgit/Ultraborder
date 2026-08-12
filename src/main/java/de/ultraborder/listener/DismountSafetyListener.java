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
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBedLeaveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class DismountSafetyListener implements Listener {
    private static final double PLAYER_MARGIN = 0.31;

    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final WallProtectionListener wallProtection;
    private final Map<UUID, Long> pendingChecks = new HashMap<>();
    private final Map<UUID, Location> safetyAnchors = new HashMap<>();
    private final Set<UUID> correctingTeleports = new HashSet<>();
    private long nextCheckId;

    public DismountSafetyListener(UltraBorderPlugin plugin, BorderStore store,
                                  WallProtectionListener wallProtection) {
        this.plugin = plugin;
        this.store = store;
        this.wallProtection = wallProtection;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (event.getEntity() instanceof Player player && !WallProtectionListener.canBypass(player)) {
            safetyAnchors.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (event.getEntered() instanceof Player player && !WallProtectionListener.canBypass(player)) {
            safetyAnchors.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (event.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK) return;
        Player player = event.getPlayer();
        if (!WallProtectionListener.canBypass(player)) {
            safetyAnchors.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Location mountSide = safetyAnchors.remove(player.getUniqueId());
        if (mountSide == null) mountSide = event.getDismounted().getLocation().clone();
        scheduleCorrection(player, mountSide);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedLeave(PlayerBedLeaveEvent event) {
        Player player = event.getPlayer();
        Location bedSide = safetyAnchors.remove(player.getUniqueId());
        if (bedSide == null) bedSide = player.getLocation().clone();
        scheduleCorrection(player, bedSide);
    }

    private void scheduleCorrection(Player player, Location safeSide) {
        long checkId = ++nextCheckId;
        pendingChecks.put(player.getUniqueId(), checkId);
        plugin.getServer().getScheduler().runTask(plugin, () -> correct(player, safeSide, checkId, false));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> correct(player, safeSide, checkId, true), 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (correctingTeleports.contains(event.getPlayer().getUniqueId())) return;
        String cause = event.getCause().name();
        if (cause.equals("DISMOUNT") || cause.equals("EXIT_BED")) return;
        pendingChecks.remove(event.getPlayer().getUniqueId());
        safetyAnchors.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingChecks.remove(event.getPlayer().getUniqueId());
        safetyAnchors.remove(event.getPlayer().getUniqueId());
        correctingTeleports.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        pendingChecks.remove(event.getPlayer().getUniqueId());
        safetyAnchors.remove(event.getPlayer().getUniqueId());
        correctingTeleports.remove(event.getPlayer().getUniqueId());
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
            && wallProtection.crossesWall(mountSide, current, PLAYER_MARGIN
                + Math.max(0.0, plugin.getConfig().getDouble("wall-physics.extra-clearance", 0.1)))) {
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
            UUID id = player.getUniqueId();
            correctingTeleports.add(id);
            try {
                player.teleport(safe, PlayerTeleportEvent.TeleportCause.PLUGIN);
            } finally {
                correctingTeleports.remove(id);
            }
        }
        if (lastCheck) pendingChecks.remove(player.getUniqueId(), checkId);
    }
}
