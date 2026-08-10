package de.ultraborder.listener;

import de.ultraborder.geometry.Geometry;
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
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;

public final class WallProtectionListener implements Listener {
    private final BorderStore store;

    public WallProtectionListener(BorderStore store) {
        this.store = store;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        Player player = event.getPlayer();
        if (player != null && !canBypass(player)
            && crossesWall(player.getEyeLocation(), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (event.getEntered() instanceof Player player && !canBypass(player)
            && crossesWall(player.getEyeLocation(), event.getVehicle().getLocation())) {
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
        if (crossesWall(center(event.getBlock()), center(event.getBlock().getRelative(event.getDirection())))) {
            event.setCancelled(true);
            return;
        }
        for (Block block : event.getBlocks()) {
            if (crossesWall(center(block), center(block.getRelative(event.getDirection())))) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        BlockFace movement = event.getDirection().getOppositeFace();
        for (Block block : event.getBlocks()) {
            if (crossesWall(center(block), center(block.getRelative(movement)))) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (!(event.getBlock().getBlockData() instanceof Directional directional)) return;
        if (crossesWall(center(event.getBlock()), center(event.getBlock().getRelative(directional.getFacing())))) {
            event.setCancelled(true);
        }
    }

    private void cancelCrossWallInteraction(org.bukkit.event.Cancellable event, Player player, Entity target) {
        if (!canBypass(player) && crossesWall(player.getEyeLocation(), target.getLocation())) event.setCancelled(true);
    }

    public boolean crossesWall(Location from, Location to) {
        if (from.getWorld() == null || from.getWorld() != to.getWorld()) return false;
        for (WallDefinition wall : store.walls(from.getWorld().getName())) {
            if (wall.enabled() && Geometry.crosses(wall,
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ())) {
                return true;
            }
        }
        return false;
    }

    public static boolean canBypass(Player player) {
        return player.hasPermission("ultraborder.bypass")
            || player.getGameMode() == GameMode.CREATIVE
            || player.getGameMode() == GameMode.SPECTATOR;
    }

    private static Location center(Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }
}
