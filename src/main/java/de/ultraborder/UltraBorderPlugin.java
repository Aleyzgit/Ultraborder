package de.ultraborder;

import de.ultraborder.command.UltraBorderCommand;
import de.ultraborder.listener.BoundaryListener;
import de.ultraborder.listener.DismountSafetyListener;
import de.ultraborder.listener.EntityBoundaryListener;
import de.ultraborder.listener.PortalProtectionListener;
import de.ultraborder.listener.WallProtectionListener;
import de.ultraborder.network.ModBridge;
import de.ultraborder.render.BorderRenderer;
import de.ultraborder.storage.BorderStore;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class UltraBorderPlugin extends JavaPlugin {
    private BorderStore store;
    private BorderRenderer renderer;
    private ModBridge modBridge;
    private EntityBoundaryListener entityBoundaryListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new BorderStore(this);
        store.load();
        renderer = new BorderRenderer(this, store);
        modBridge = new ModBridge(this, store);
        modBridge.start();
        UltraBorderCommand handler = new UltraBorderCommand(this, store);
        PluginCommand command = getCommand("ultraborder");
        if (command == null) throw new IllegalStateException("Befehl ultraborder fehlt in plugin.yml");
        command.setExecutor(handler);
        command.setTabCompleter(handler);
        getServer().getPluginManager().registerEvents(new BoundaryListener(this, store), this);
        getServer().getPluginManager().registerEvents(new PortalProtectionListener(this, store), this);
        WallProtectionListener wallProtection = new WallProtectionListener(store);
        getServer().getPluginManager().registerEvents(wallProtection, this);
        getServer().getPluginManager().registerEvents(new DismountSafetyListener(this, store, wallProtection), this);
        entityBoundaryListener = new EntityBoundaryListener(this, store);
        getServer().getPluginManager().registerEvents(entityBoundaryListener, this);
        entityBoundaryListener.start();
        renderer.start();
        getLogger().info("UltraBorder ist aktiv: " + store.borders().size() + " Borders, " + store.walls().size() + " Walls.");
    }

    @Override
    public void onDisable() {
        if (entityBoundaryListener != null) entityBoundaryListener.stop();
        if (modBridge != null) modBridge.stop();
        if (renderer != null) renderer.stop();
        if (store != null) store.save();
    }

    public void reloadEverything() {
        reloadConfig();
        store.load();
        renderer.start();
        modBridge.syncAll();
    }

    public ModBridge modBridge() { return modBridge; }

    public void clearVisualBorders() {
        renderer.start();
    }
}
