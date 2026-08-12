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
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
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
    private final Set<UUID> correcting = new HashSet<>();
    private final Map<UUID, Location> lastWallLocations = new HashMap<>();
    private final Map<UUID, Location> safeWallLocations = new HashMap<>();
    private BukkitTask scanTask;
    private long scanTicks;

    public EntityBoundaryListener(UltraBorderPlugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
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
        safeWallLocations.clear();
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        beginWallTracking(event.getMount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        beginWallTracking(event.getVehicle());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLivingEntityMove(EntityMoveEvent event) {
        if (event.getEntity() instanceof Player) return;
        Entity entity = event.getEntity();
        if (correcting.contains(entity.getUniqueId())) return;
        WallDefinition wall = hasWallBypassPassenger(entity) ? null
            : collidingWall(entity, event.getFrom(), event.getTo());
        if (wall != null) {
            Location attempted = event.getTo().clone();
            Location safe = safeWallLocation(entity, event.getFrom());
            event.setTo(safe);
            repelFromWall(entity, wall, event.getFrom(), attempted);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!entity.isValid()) return;
                returnInside(entity, safe);
                repelFromWall(entity, wall, safe, attempted);
            });
            return;
        }
        rememberSafeWallLocation(entity, event.getTo());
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
        if (!hasWallBypassPassenger(entity) && collidingWall(entity, event.getFrom(), event.getTo()) != null) {
            event.setCancelled(true);
            return;
        }
        rememberSafeWallLocation(entity, event.getTo());
        if ((!containmentEnabled() && !hasRestrictedPlayerPassenger(entity)) || hasBypassPassenger(entity)) return;
        BorderDefinition border = activeBorder(event.getTo().getWorld());
        if (border != null && !inside(border, entity, event.getTo())) event.setCancelled(true);
    }

    private void scanLoadedEntities() {
        scanWallMountsAndEntities();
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

    private void scanWallMountsAndEntities() {
        boolean trackNonLiving = plugin.getConfig().getBoolean("wall-physics.track-non-living-entities", true);
        Set<UUID> seen = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            boolean hasWalls = store.walls(world.getName()).stream().anyMatch(WallDefinition::enabled);
            if (!hasWalls) continue;
            for (Entity entity : world.getEntities()) {
                boolean mountedRoot = !entity.getPassengers().isEmpty();
                boolean mustTickTrack = mountedRoot || entity instanceof Vehicle
                    || (trackNonLiving && !(entity instanceof LivingEntity));
                if (!mustTickTrack || entity instanceof Player || entity.getVehicle() != null
                    || !entity.isValid() || correcting.contains(entity.getUniqueId())
                    || hasWallBypassPassenger(entity)) continue;
                UUID id = entity.getUniqueId();
                seen.add(id);
                Location current = entity.getLocation().clone();
                Location previous = lastWallLocations.get(id);
                if (previous == null || previous.getWorld() != current.getWorld()) {
                    lastWallLocations.put(id, current);
                    rememberSafeWallLocation(entity, current);
                    continue;
                }
                WallDefinition wall = collidingWall(entity, previous, current);
                if (wall == null) {
                    lastWallLocations.put(id, current);
                    rememberSafeWallLocation(entity, current);
                    continue;
                }
                Location safe = safeWallLocation(entity, previous);
                lastWallLocations.put(id, safe.clone());
                returnFromWall(entity, wall, safe, current);
            }
        }
        lastWallLocations.keySet().retainAll(seen);
    }

    private void beginWallTracking(Entity entity) {
        Entity root = entity;
        while (root.getVehicle() != null) root = root.getVehicle();
        if (root instanceof Player || !root.isValid()) return;
        Location current = root.getLocation().clone();
        lastWallLocations.put(root.getUniqueId(), current);
        ensureSafeWallAnchor(root, current, current, wallMargin(root));
        rememberSafeWallLocation(root, current);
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
            : collidingWall(entity, from, to);
        if (wall != null) {
            returnFromWall(entity, wall, safeWallLocation(entity, from), to);
            return;
        }
        rememberSafeWallLocation(entity, to);
        if ((!containmentEnabled() && !hasRestrictedPlayerPassenger(entity)) || hasBypassPassenger(entity)) return;
        BorderDefinition border = activeBorder(to.getWorld());
        if (border == null || inside(border, entity, to)) return;

        Location safe = safeLocation(border, entity, to);
        safe.setY(from.getY());
        returnInside(entity, safe);
    }

    private WallDefinition collidingWall(Entity entity, Location from, Location to) {
        if (from.getWorld() == null || from.getWorld() != to.getWorld()) return null;
        double clearance = wallMargin(entity);
        ensureSafeWallAnchor(entity, from, to, clearance);
        Location anchor = safeWallLocations.get(entity.getUniqueId());
        for (WallDefinition wall : store.walls(from.getWorld().getName())) {
            if (!wall.enabled()) continue;
            if (Geometry.isWithinWallZone(wall, from.getX(), from.getY(), from.getZ(), clearance)
                && anchor != null && anchor.getWorld() == from.getWorld()) {
                if (Geometry.isOppositeSide(wall, anchor.getX(), anchor.getZ(),
                    to.getX(), to.getZ())) return wall;
            }
            if (Geometry.collides(wall, from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ(), clearance)) return wall;
        }
        return null;
    }

    private void ensureSafeWallAnchor(Entity entity, Location from, Location attempted, double clearance) {
        if (!insideAnyWallZone(from, clearance)) {
            safeWallLocations.put(entity.getUniqueId(), from.clone());
            return;
        }
        Location existing = safeWallLocations.get(entity.getUniqueId());
        if (existing != null && existing.getWorld() == from.getWorld()) return;

        Location safe = from.clone();
        for (WallDefinition wall : store.walls(from.getWorld().getName())) {
            if (!wall.enabled() || !Geometry.isWithinWallZone(wall,
                safe.getX(), safe.getY(), safe.getZ(), clearance)) continue;
            double distance = Math.abs(Geometry.signedDistance(wall, safe.getX(), safe.getZ()));
            Geometry.Point2 normal = Geometry.outwardNormal(wall, safe.getX(), safe.getZ(),
                attempted.getX(), attempted.getZ());
            double correction = clearance - distance + 0.05;
            safe.add(normal.x() * correction, 0.0, normal.z() * correction);
        }
        safeWallLocations.put(entity.getUniqueId(), safe);
    }

    private void rememberSafeWallLocation(Entity entity, Location location) {
        if (location.getWorld() == null || insideAnyWallZone(location, wallMargin(entity))) return;
        safeWallLocations.put(entity.getUniqueId(), location.clone());
    }

    private Location safeWallLocation(Entity entity, Location fallback) {
        Location safe = safeWallLocations.get(entity.getUniqueId());
        return safe != null && safe.getWorld() == fallback.getWorld() ? safe.clone() : fallback.clone();
    }

    private boolean insideAnyWallZone(Location location, double clearance) {
        if (location.getWorld() == null) return false;
        for (WallDefinition wall : store.walls(location.getWorld().getName())) {
            if (wall.enabled() && Geometry.isWithinWallZone(wall,
                location.getX(), location.getY(), location.getZ(), clearance)) return true;
        }
        return false;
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
