package de.ultraborder.render;

import de.ultraborder.geometry.Geometry;
import de.ultraborder.network.ModBridge;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.BorderShape;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BorderRenderer {
    private final Plugin plugin;
    private final BorderStore store;
    private final Map<UUID, WorldBorder> virtualBorders = new HashMap<>();
    private BukkitTask task;
    private double distance;
    private double horizontalStep;
    private double verticalStep;
    private Particle.DustOptions dust;

    public BorderRenderer(Plugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("rendering.enabled", true)) return;
        distance = Math.max(4, plugin.getConfig().getDouble("rendering.distance", 32));
        horizontalStep = Math.max(0.5, plugin.getConfig().getDouble("rendering.horizontal-step", 1.25));
        verticalStep = Math.max(0.5, plugin.getConfig().getDouble("rendering.vertical-step", 2));
        int red = clamp(plugin.getConfig().getInt("rendering.color.red", 32));
        int green = clamp(plugin.getConfig().getInt("rendering.color.green", 160));
        int blue = clamp(plugin.getConfig().getInt("rendering.color.blue", 255));
        float size = (float) Math.max(0.1, plugin.getConfig().getDouble("rendering.particle-size", 1));
        dust = new Particle.DustOptions(Color.fromRGB(red, green, blue), size);
        long interval = Math.max(1, plugin.getConfig().getLong("rendering.interval-ticks", 5));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::render, 1, interval);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (Player player : Bukkit.getOnlinePlayers()) player.setWorldBorder(null);
        virtualBorders.clear();
    }

    private void render() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            BorderDefinition border = store.border(player.getWorld().getName()).filter(BorderDefinition::enabled).orElse(null);
            syncVanillaBorder(player, border);
            if (ModBridge.hasClientMod(player) && plugin.getConfig().getBoolean("client-mod.disable-particles-for-modded-players", true)) {
                continue;
            }
            if (border != null && border.shape() == BorderShape.CIRCLE) renderCircle(player, border);
            for (WallDefinition wall : store.walls(player.getWorld().getName())) {
                if (wall.enabled()) renderWall(player, wall);
            }
        }
    }

    private void syncVanillaBorder(Player player, BorderDefinition border) {
        if (border == null || border.shape() != BorderShape.SQUARE) {
            if (virtualBorders.remove(player.getUniqueId()) != null) player.setWorldBorder(null);
            return;
        }
        WorldBorder visual = virtualBorders.computeIfAbsent(player.getUniqueId(), ignored -> Bukkit.createWorldBorder());
        visual.setCenter(border.centerX(), border.centerZ());
        visual.setSize(border.radius() * 2);
        visual.setWarningDistance(0);
        player.setWorldBorder(visual);
    }

    private void renderCircle(Player player, BorderDefinition border) {
        Location eye = player.getEyeLocation();
        double angle = Math.atan2(eye.getZ() - border.centerZ(), eye.getX() - border.centerX());
        double halfArc = Math.min(Math.PI, distance / border.radius() + 0.15);
        double angleStep = Math.max(0.002, horizontalStep / border.radius());
        for (double a = angle - halfArc; a <= angle + halfArc; a += angleStep) {
            double x = border.centerX() + Math.cos(a) * border.radius();
            double z = border.centerZ() + Math.sin(a) * border.radius();
            if (squaredDistance2D(eye.getX(), eye.getZ(), x, z) <= distance * distance) renderColumn(player, x, z, null);
        }
    }

    private void renderWall(Player player, WallDefinition wall) {
        Location eye = player.getEyeLocation();
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        double centerT = Geometry.projection(wall, eye.getX(), eye.getZ());
        double radiusT = distance / length;
        double start = wall.infiniteWidth() ? centerT - radiusT : Math.max(0, centerT - radiusT);
        double end = wall.infiniteWidth() ? centerT + radiusT : Math.min(1, centerT + radiusT);
        double stepT = horizontalStep / length;
        for (double t = start; t <= end; t += stepT) {
            double x = wall.x1() + dx * t;
            double z = wall.z1() + dz * t;
            if (squaredDistance2D(eye.getX(), eye.getZ(), x, z) <= distance * distance) renderColumn(player, x, z, wall);
        }
    }

    private void renderColumn(Player player, double x, double z, WallDefinition wall) {
        World world = player.getWorld();
        double min = Math.max(world.getMinHeight(), player.getY() - distance / 2);
        double max = Math.min(world.getMaxHeight(), player.getY() + distance / 2);
        if (wall != null && !wall.infiniteHeight()) {
            min = Math.max(min, Math.min(wall.y1(), wall.y2()));
            max = Math.min(max, Math.max(wall.y1(), wall.y2()) + 1);
        }
        for (double y = min; y <= max; y += verticalStep) {
            player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
        }
    }

    private static double squaredDistance2D(double x1, double z1, double x2, double z2) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return dx * dx + dz * dz;
    }

    private static int clamp(int value) { return Math.max(0, Math.min(255, value)); }
}
