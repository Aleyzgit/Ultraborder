package de.ultraborder.listener;

import de.ultraborder.geometry.Geometry;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;

public final class WallProtectionListener implements Listener {
    private static final double PLAYER_MARGIN = 0.31;
    private static final double BLOCK_MARGIN = 0.5;
    private final BorderStore store;

    public WallProtectionListener(BorderStore store) {
        this.store = store;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        Player player = event.getPlayer();
        if (player != null && !canBypass(player)
            && crossesWall(player.getEyeLocation(), event.getEntity().getLocation(), horizontalMargin(event.getEntity()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (event.getEntered() instanceof Player player
            && ((!canBypass(player) && crossesWall(player.getEyeLocation(), event.getVehicle().getLocation(),
                horizontalMargin(event.getVehicle()))) || outsideBorder(player, event.getVehicle()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityMount(EntityMountEvent event) {
        if (event.getEntity() instanceof Player player
            && ((!canBypass(player) && crossesWall(player.getEyeLocation(), event.getMount().getLocation(),
                horizontalMargin(event.getMount()))) || outsideBorder(player, event.getMount()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        cancelCrossWallInteraction(event, event.getPlayer(), event.getRightClicked());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        cancelCrossWallInteraction(event, event.getPlayer(), event.getRightClicked());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (crossesWall(center(event.getBlock()), center(event.getBlock().getRelative(event.getDirection())), BLOCK_MARGIN)) {
            event.setCancelled(true);
            return;
        }
        for (Block block : event.getBlocks()) {
            if (crossesWall(center(block), center(block.getRelative(event.getDirection())), BLOCK_MARGIN)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        BlockFace movement = event.getDirection().getOppositeFace();
        for (Block block : event.getBlocks()) {
            if (crossesWall(center(block), center(block.getRelative(movement)), BLOCK_MARGIN)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (!(event.getBlock().getBlockData() instanceof Directional directional)) return;
        if (crossesWall(center(event.getBlock()), center(event.getBlock().getRelative(directional.getFacing())), BLOCK_MARGIN)) {
            event.setCancelled(true);
        }
    }

    private void cancelCrossWallInteraction(org.bukkit.event.Cancellable event, Player player, Entity target) {
        if (!canBypass(player)
            && crossesWall(player.getEyeLocation(), target.getLocation(), Math.max(PLAYER_MARGIN, horizontalMargin(target)))) {
            event.setCancelled(true);
        }
    }

    public boolean crossesWall(Location from, Location to) {
        return crossesWall(from, to, 0.0);
    }

    public boolean crossesWall(Location from, Location to, double endpointMargin) {
        return collidingWall(from, to, endpointMargin) != null;
    }

    public WallDefinition collidingWall(Location from, Location to, double clearance) {
        if (from.getWorld() == null || from.getWorld() != to.getWorld()) return null;
        for (WallDefinition wall : store.walls(from.getWorld().getName())) {
            if (wall.enabled() && Geometry.collides(wall,
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), clearance)) {
                return wall;
            }
        }
        return null;
    }

    public static boolean canBypass(Player player) {
        return player.hasPermission("ultraborder.bypass")
            || player.getGameMode() == GameMode.CREATIVE
            || player.getGameMode() == GameMode.SPECTATOR;
    }

    private static Location center(Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }

    private static double horizontalMargin(Entity entity) {
        return Math.max(entity.getBoundingBox().getWidthX(), entity.getBoundingBox().getWidthZ()) * 0.5;
    }

    private boolean outsideBorder(Player player, Entity mount) {
        if (player.hasPermission("ultraborder.bypass") || mount.getWorld() != player.getWorld()) return false;
        BorderDefinition border = store.border(mount.getWorld().getName())
            .filter(BorderDefinition::enabled).orElse(null);
        return border != null && !Geometry.isInside(border, mount.getX(), mount.getZ(),
            Math.max(PLAYER_MARGIN, horizontalMargin(mount)));
    }
}
