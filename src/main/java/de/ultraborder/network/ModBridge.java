package de.ultraborder.network;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class ModBridge implements Listener, PluginMessageListener {
    public static final String HELLO_CHANNEL = "ultraborder:hello";
    public static final String SYNC_CHANNEL = "ultraborder:sync";
    private static final int MAGIC = 0x55425231;
    private static final int PROTOCOL = 1;
    private static ModBridge instance;

    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final Set<UUID> moddedPlayers = new HashSet<>();

    public ModBridge(UltraBorderPlugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
        instance = this;
    }

    public void start() {
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, HELLO_CHANNEL, this);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, SYNC_CHANNEL);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::syncAll, 40, 40);
    }

    public void stop() {
        moddedPlayers.clear();
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin, HELLO_CHANNEL, this);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, SYNC_CHANNEL);
        if (instance == this) instance = null;
    }

    public static boolean hasClientMod(Player player) {
        return instance != null && instance.moddedPlayers.contains(player.getUniqueId());
    }

    public boolean isRequired() {
        return plugin.getConfig().getBoolean("client-mod.required", false);
    }

    public void setRequired(boolean required) {
        plugin.getConfig().set("client-mod.required", required);
        plugin.saveConfig();
        if (required) {
            for (Player player : Bukkit.getOnlinePlayers()) scheduleRequirementCheck(player);
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] data) {
        if (!channel.equals(HELLO_CHANNEL) || data.length < 4) return;
        int protocol = ((data[0] & 0xff) << 24) | ((data[1] & 0xff) << 16) | ((data[2] & 0xff) << 8) | (data[3] & 0xff);
        if (protocol != PROTOCOL) return;
        moddedPlayers.add(player.getUniqueId());
        sync(player);
        plugin.getLogger().info(player.getName() + " nutzt die UltraBorder-Clientmod (Protokoll " + protocol + ").");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        scheduleRequirementCheck(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        moddedPlayers.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        scheduleSync(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        scheduleSync(event.getPlayer());
    }

    public void syncAll() {
        for (Player player : Bukkit.getOnlinePlayers()) if (hasClientMod(player)) sync(player);
    }

    private void scheduleSync(Player player) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (player.isOnline() && hasClientMod(player)) sync(player); }, 2);
    }

    private void scheduleRequirementCheck(Player player) {
        long timeout = Math.max(20, plugin.getConfig().getLong("client-mod.handshake-timeout-ticks", 100));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && isRequired() && !hasClientMod(player)) {
                player.kickPlayer(plugin.getConfig().getString("client-mod.kick-message", "§cDie UltraBorder-Clientmod wird benötigt."));
            }
        }, timeout);
    }

    private void sync(Player player) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeInt(MAGIC);
                out.writeInt(PROTOCOL);
                writeString(out, player.getWorld().getName());
                BorderDefinition border = store.border(player.getWorld().getName()).filter(BorderDefinition::enabled).orElse(null);
                out.writeBoolean(border != null);
                if (border != null) {
                    out.writeByte(border.shape().ordinal());
                    out.writeDouble(border.centerX());
                    out.writeDouble(border.centerZ());
                    out.writeDouble(border.radius());
                }
                var walls = store.walls(player.getWorld().getName()).stream().filter(WallDefinition::enabled).toList();
                out.writeInt(walls.size());
                for (WallDefinition wall : walls) {
                    writeString(out, wall.name());
                    out.writeDouble(wall.x1()); out.writeDouble(wall.y1()); out.writeDouble(wall.z1());
                    out.writeDouble(wall.x2()); out.writeDouble(wall.y2()); out.writeDouble(wall.z2());
                    out.writeBoolean(wall.infiniteWidth());
                    out.writeBoolean(wall.infiniteHeight());
                }
            }
            byte[] payload = bytes.toByteArray();
            if (payload.length > 32766) {
                plugin.getLogger().warning("Sync für " + player.getName() + " ist zu groß (" + payload.length + " Bytes).");
                return;
            }
            player.sendPluginMessage(plugin, SYNC_CHANNEL, payload);
        } catch (IOException ex) {
            plugin.getLogger().warning("Client-Sync fehlgeschlagen: " + ex.getMessage());
        }
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 4096) throw new IOException("String zu lang");
        out.writeShort(bytes.length);
        out.write(bytes);
    }
}
