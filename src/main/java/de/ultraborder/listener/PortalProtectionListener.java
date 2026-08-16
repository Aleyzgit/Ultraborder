package de.ultraborder.listener;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.geometry.Geometry;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.world.PortalCreateEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PortalProtectionListener implements Listener {
    private static final String CONFIG_ROOT = "portal-protection";

    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final Map<UUID, Long> lastNotice = new HashMap<>();

    public PortalProtectionListener(UltraBorderPlugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent event) {
        if (!enabled() || !blockCreation() || event.getReason() == PortalCreateEvent.CreateReason.END_PLATFORM) return;
        for (BlockState block : event.getBlocks()) {
            Location location = block.getLocation().add(0.5, 0.5, 0.5);
            if (protectedHereOrLinked(location)) {
                event.setCancelled(true);
                if (event.getEntity() instanceof Player player) notifyBlocked(player);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent event) {
        if (!enabled() || !blockUse() || event.getTo() == null
            || event.getPlayer().hasPermission("ultraborder.bypass")) return;
        if (portalRouteBlocked(event.getFrom(), event.getTo())) {
            event.setCancelled(true);
            event.setCanCreatePortal(false);
            notifyBlocked(event.getPlayer());
            return;
        }
        limitPortalSearch(event.getFrom(), event.getTo(), event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        if (!enabled() || !blockUse() || event.getTo() == null || event.getEntity() instanceof Player) return;
        if (hasBypassPassenger(event.getEntity())) return;
        if (portalRouteBlocked(event.getFrom(), event.getTo())) {
            event.setCancelled(true);
            event.setCanCreatePortal(false);
            return;
        }
        limitPortalSearch(event.getFrom(), event.getTo(), event);
    }

    private boolean portalRouteBlocked(Location from, Location to) {
        if (!isNetherLink(from.getWorld(), to.getWorld())) return false;
        double radius = safetyRadius();
        if (nearBoundary(from, radius) || nearBoundary(to, radius)) return true;

        Location expectedTarget = mapCoordinates(from, to.getWorld());
        Location expectedSource = mapCoordinates(to, from.getWorld());
        return expectedTarget == null || expectedSource == null
            || nearBoundary(expectedTarget, radius)
            || nearBoundary(expectedSource, radius)
            || crossesBoundary(expectedTarget, to, radius)
            || crossesBoundary(from, expectedSource, radius);
    }

    private boolean protectedHereOrLinked(Location location) {
        double radius = safetyRadius();
        if (nearBoundary(location, radius)) return true;
        for (World world : Bukkit.getWorlds()) {
            if (!isNetherLink(location.getWorld(), world)) continue;
            Location mapped = mapCoordinates(location, world);
            if (mapped != null && nearBoundary(mapped, radius)) return true;
        }
        return false;
    }

    private boolean nearBoundary(Location location, double radius) {
        if (location.getWorld() == null) return false;
        BorderDefinition border = store.border(location.getWorld().getName()).orElse(null);
        if (border != null && border.enabled()
            && Geometry.distanceToBorderBoundary(border, location.getX(), location.getZ()) <= radius) return true;
        for (WallDefinition wall : store.walls(location.getWorld().getName())) {
            if (wall.enabled() && Geometry.distanceToWall(wall,
                location.getX(), location.getY(), location.getZ()) <= radius) return true;
        }
        return false;
    }

    private double nearestBoundaryDistance(Location location) {
        if (location.getWorld() == null) return Double.POSITIVE_INFINITY;
        double nearest = Double.POSITIVE_INFINITY;
        BorderDefinition border = store.border(location.getWorld().getName()).orElse(null);
        if (border != null && border.enabled()) {
            nearest = Geometry.distanceToBorderBoundary(border, location.getX(), location.getZ());
        }
        for (WallDefinition wall : store.walls(location.getWorld().getName())) {
            if (!wall.enabled()) continue;
            nearest = Math.min(nearest, Geometry.distanceToWall(wall,
                location.getX(), location.getY(), location.getZ()));
        }
        return nearest;
    }

    private void limitPortalSearch(Location from, Location to, PlayerPortalEvent event) {
        Location expected = mapCoordinates(from, to.getWorld());
        int limit = safeSearchRadius(expected);
        if (limit < event.getSearchRadius()) event.setSearchRadius(limit);
        if (limit < event.getCreationRadius()) event.setCreationRadius(limit);
    }

    private void limitPortalSearch(Location from, Location to, EntityPortalEvent event) {
        Location expected = mapCoordinates(from, to.getWorld());
        int limit = safeSearchRadius(expected);
        if (limit < event.getSearchRadius()) event.setSearchRadius(limit);
        if (limit < event.getCreationRadius()) event.setCreationRadius(limit);
    }

    private int safeSearchRadius(Location expected) {
        if (expected == null) return 0;
        double available = nearestBoundaryDistance(expected) - safetyRadius();
        if (!Double.isFinite(available)) return Integer.MAX_VALUE;
        return Math.max(0, (int) Math.floor(available / Math.sqrt(2.0)));
    }

    private boolean crossesBoundary(Location from, Location to, double radius) {
        if (from.getWorld() == null || from.getWorld() != to.getWorld()) return true;
        BorderDefinition border = store.border(from.getWorld().getName()).orElse(null);
        if (border != null && border.enabled()
            && Geometry.isInside(border, from.getX(), from.getZ(), 0.0)
                != Geometry.isInside(border, to.getX(), to.getZ(), 0.0)) return true;
        for (WallDefinition wall : store.walls(from.getWorld().getName())) {
            if (wall.enabled() && Geometry.crosses(wall,
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), radius)) return true;
        }
        return false;
    }

    private static Location mapCoordinates(Location source, World targetWorld) {
        if (source.getWorld() == null || !isNetherLink(source.getWorld(), targetWorld)) return null;
        double scale = source.getWorld().getEnvironment() == World.Environment.NORMAL ? 0.125 : 8.0;
        return new Location(targetWorld, source.getX() * scale, source.getY(), source.getZ() * scale,
            source.getYaw(), source.getPitch());
    }

    private static boolean isNetherLink(World first, World second) {
        if (first == null || second == null) return false;
        return first.getEnvironment() == World.Environment.NORMAL && second.getEnvironment() == World.Environment.NETHER
            || first.getEnvironment() == World.Environment.NETHER && second.getEnvironment() == World.Environment.NORMAL;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean(CONFIG_ROOT + ".enabled", true);
    }

    private boolean blockCreation() {
        return plugin.getConfig().getBoolean(CONFIG_ROOT + ".block-creation", true);
    }

    private boolean blockUse() {
        return plugin.getConfig().getBoolean(CONFIG_ROOT + ".block-use", true);
    }

    private double safetyRadius() {
        return Math.max(0.0, plugin.getConfig().getDouble(CONFIG_ROOT + ".safety-radius", 5.0));
    }

    private void notifyBlocked(Player player) {
        long now = System.currentTimeMillis();
        Long previous = lastNotice.put(player.getUniqueId(), now);
        if (previous != null && now - previous < 2000L) return;
        player.sendMessage(plugin.getConfig().getString(CONFIG_ROOT + ".blocked-message",
            "§cNether portals cannot be created or used near an UltraBorder wall or border."));
    }

    private static boolean hasBypassPassenger(Entity entity) {
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof Player player && player.hasPermission("ultraborder.bypass")) return true;
            if (hasBypassPassenger(passenger)) return true;
        }
        return false;
    }
}
