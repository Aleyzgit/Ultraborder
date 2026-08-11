package de.ultraborder.listener;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.geometry.Geometry;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import io.papermc.paper.event.entity.EntityMoveEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class EntityBoundaryListener implements Listener {
    private static final String CONFIG_ROOT = "world-border-entities";

    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final WallProtectionListener wallProtection;
    private final Set<UUID> correcting = new HashSet<>();
    private final Map<UUID, Location> lastWallLocations = new HashMap<>();
    private BukkitTask scanTask;
    private long scanTicks;

    public EntityBoundaryListener(UltraBorderPlugin plugin, BorderStore store, WallProtectionListener wallProtection) {
        this.plugin = plugin;
        this.store = store;
        this.wallProtection = wallProtection;
    }

    public void start() {
        stop();
        scanTask = Bukkit.getScheduler().runTaskTimer(plugin, this::scanLoadedEntities, 1L, 1L);
    }

    public void stop() {
        if (scanTask != null) scanTask.cancel();
        scanTask = null;
        correcting.clear();
        lastWallLocations.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent event) {
        if (!enabled() || !plugin.getConfig().getBoolean(CONFIG_ROOT + ".prevent-spawns-outside", true)) return;
        Entity entity = event.getEntity();
        if (entity instanceof Player) return;
        BorderDefinition border = activeBorder(event.getLocation().getWorld());
        if (border != null && !inside(border, entity, event.getLocation())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleMove(VehicleMoveEvent event) {
        protectMovingEntity(event.getVehicle(), event.getFrom(), event.getTo());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLivingEntityMove(EntityMoveEvent event) {
        if (event.getEntity() instanceof Player) return;
        Entity entity = event.getEntity();
        if (correcting.contains(entity.getUniqueId())) return;
        WallDefinition wall = hasWallBypassPassenger(entity) ? null
            : wallProtection.collidingWall(event.getFrom(), event.getTo(), wallMargin(entity));
        if (wall != null) {
            event.setCancelled(true);
            repelFromWall(entity, wall, event.getFrom(), event.getTo());
            return;
        }
        if ((!containmentEnabled() && !hasRestrictedPlayerPassenger(entity)) || hasBypassPassenger(entity)) return;
        BorderDefinition border = activeBorder(event.getTo().getWorld());
        if (border == null || inside(border, entity, event.getTo())) return;
        Location safe = safeLocation(border, entity, event.getTo());
        safe.setY(event.getFrom().getY());
        entity.setVelocity(new Vector());
        event.setTo(safe);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Player || correcting.contains(entity.getUniqueId())) return;
        if (!hasWallBypassPassenger(entity)
            && wallProtection.crossesWall(event.getFrom(), event.getTo(), wallMargin(entity))) {
            event.setCancelled(true);
            return;
        }
        if ((!containmentEnabled() && !hasRestrictedPlayerPassenger(entity)) || hasBypassPassenger(entity)) return;
        BorderDefinition border = activeBorder(event.getTo().getWorld());
        if (border != null && !inside(border, entity, event.getTo())) event.setCancelled(true);
    }

    private void scanLoadedEntities() {
        scanNonLivingWallEntities();
        if (!containmentEnabled()) return;
        long interval = Math.max(1L, plugin.getConfig().getLong(CONFIG_ROOT + ".scan-interval-ticks", 10L));
        if (++scanTicks % interval != 0L) return;

        for (BorderDefinition border : store.borders()) {
            if (!border.enabled()) continue;
            World world = Bukkit.getWorld(border.world());
            if (world == null) continue;
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Player || !entity.isValid() || entity.getVehicle() != null
                    || correcting.contains(entity.getUniqueId()) || hasBypassPassenger(entity)) continue;
                Location location = entity.getLocation();
                if (!inside(border, entity, location)) returnInside(entity, safeLocation(border, entity, location));
            }
        }
    }

    private void scanNonLivingWallEntities() {
        if (!plugin.getConfig().getBoolean("wall-physics.track-non-living-entities", true)) {
            lastWallLocations.clear();
            return;
        }
        Set<UUID> seen = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            boolean hasWalls = store.walls(world.getName()).stream().anyMatch(WallDefinition::enabled);
            if (!hasWalls) continue;
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Player || entity instanceof LivingEntity || entity instanceof Vehicle
                    || entity.getVehicle() != null || !entity.isValid() || correcting.contains(entity.getUniqueId())
                    || hasWallBypassPassenger(entity)) continue;
                UUID id = entity.getUniqueId();
                seen.add(id);
                Location current = entity.getLocation().clone();
                Location previous = lastWallLocations.put(id, current);
                if (previous == null || previous.getWorld() != current.getWorld()) continue;
                WallDefinition wall = wallProtection.collidingWall(previous, current, wallMargin(entity));
                if (wall == null) continue;
                lastWallLocations.put(id, previous.clone());
                returnFromWall(entity, wall, previous, current);
            }
        }
        lastWallLocations.keySet().retainAll(seen);
    }

    private void returnInside(Entity entity, Location destination) {
        UUID id = entity.getUniqueId();
        if (!correcting.add(id)) return;
        try {
            entity.setVelocity(new Vector());
            teleportRetainingPassengers(entity, destination);
        } finally {
            correcting.remove(id);
        }
    }

    private void protectMovingEntity(Entity entity, Location from, Location to) {
        if (correcting.contains(entity.getUniqueId())) return;
        WallDefinition wall = hasWallBypassPassenger(entity) ? null
            : wallProtection.collidingWall(from, to, wallMargin(entity));
        if (wall != null) {
            returnFromWall(entity, wall, from, to);
            return;
        }
        if ((!containmentEnabled() && !hasRestrictedPlayerPassenger(entity)) || hasBypassPassenger(entity)) return;
        BorderDefinition border = activeBorder(to.getWorld());
        if (border == null || inside(border, entity, to)) return;

        Location safe = safeLocation(border, entity, to);
        safe.setY(from.getY());
        returnInside(entity, safe);
    }

    private void returnFromWall(Entity entity, WallDefinition wall, Location from, Location attempted) {
        Location safe = from.clone();
        returnInside(entity, safe);
        repelFromWall(entity, wall, from, attempted);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!entity.isValid()) return;
            returnInside(entity, safe);
            repelFromWall(entity, wall, from, attempted);
        });
    }

    private void repelFromWall(Entity entity, WallDefinition wall, Location from, Location attempted) {
        Geometry.Point2 normal = Geometry.outwardNormal(wall, from.getX(), from.getZ(),
            attempted.getX(), attempted.getZ());
        Vector velocity = entity.getVelocity();
        double outwardSpeed = velocity.getX() * normal.x() + velocity.getZ() * normal.z();
        double strength = Math.max(0.0, plugin.getConfig().getDouble("wall-physics.knockback", 0.45));
        double addition = Math.max(0.0, strength - outwardSpeed);
        velocity.setX(velocity.getX() + normal.x() * addition);
        velocity.setZ(velocity.getZ() + normal.z() * addition);
        entity.setVelocity(velocity);
    }

    private boolean teleportRetainingPassengers(Entity entity, Location destination) {
        if (entity.getPassengers().isEmpty()) return entity.teleport(destination);

        try {
            Class<?> flagType = Class.forName("io.papermc.paper.entity.TeleportFlag");
            Class<?> stateType = Class.forName("io.papermc.paper.entity.TeleportFlag$EntityState");
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object retainPassengers = Enum.valueOf((Class<? extends Enum>) stateType.asSubclass(Enum.class), "RETAIN_PASSENGERS");
            Object flags = Array.newInstance(flagType, 1);
            Array.set(flags, 0, retainPassengers);
            Method teleport = Entity.class.getMethod("teleport", Location.class, flags.getClass());
            return Boolean.TRUE.equals(teleport.invoke(entity, destination, flags));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return teleportWithPassengerFallback(entity, destination);
        }
    }

    private boolean teleportWithPassengerFallback(Entity entity, Location destination) {
        List<Entity> passengers = new ArrayList<>(entity.getPassengers());
        for (Entity passenger : passengers) entity.removePassenger(passenger);
        boolean moved = entity.teleport(destination);
        if (!moved) return false;
        for (Entity passenger : passengers) {
            if (!passenger.isValid()) continue;
            passenger.teleport(destination);
            entity.addPassenger(passenger);
        }
        return true;
    }

    private Location safeLocation(BorderDefinition border, Entity entity, Location source) {
        Geometry.Point2 point = Geometry.clampInside(border, source.getX(), source.getZ(), borderMargin(entity));
        Location safe = source.clone();
        safe.setX(point.x());
        safe.setZ(point.z());
        return safe;
    }

    private boolean inside(BorderDefinition border, Entity entity, Location location) {
        return Geometry.isInside(border, location.getX(), location.getZ(), borderMargin(entity));
    }

    private double borderMargin(Entity entity) {
        double extra = Math.max(0.0, plugin.getConfig().getDouble(CONFIG_ROOT + ".extra-margin", 0.1));
        return Math.max(entity.getBoundingBox().getWidthX(), entity.getBoundingBox().getWidthZ()) * 0.5 + extra;
    }

    private double wallMargin(Entity entity) {
        double extra = Math.max(0.0, plugin.getConfig().getDouble("wall-physics.extra-clearance", 0.1));
        return Math.max(entity.getBoundingBox().getWidthX(), entity.getBoundingBox().getWidthZ()) * 0.5 + extra;
    }

    private BorderDefinition activeBorder(World world) {
        if (world == null) return null;
        return store.border(world.getName()).filter(BorderDefinition::enabled).orElse(null);
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean(CONFIG_ROOT + ".enabled", true);
    }

    private boolean containmentEnabled() {
        return enabled() && plugin.getConfig().getBoolean(CONFIG_ROOT + ".keep-entities-inside", true);
    }

    private static boolean hasWallBypassPassenger(Entity entity) {
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof Player player && WallProtectionListener.canBypass(player)) return true;
            if (hasWallBypassPassenger(passenger)) return true;
        }
        return false;
    }

    private static boolean hasBypassPassenger(Entity entity) {
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof Player player && player.hasPermission("ultraborder.bypass")) return true;
            if (hasBypassPassenger(passenger)) return true;
        }
        return false;
    }

    private static boolean hasRestrictedPlayerPassenger(Entity entity) {
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof Player player && !player.hasPermission("ultraborder.bypass")) return true;
            if (hasRestrictedPlayerPassenger(passenger)) return true;
        }
        return false;
    }
}
