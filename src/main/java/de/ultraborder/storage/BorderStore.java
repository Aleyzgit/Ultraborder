package de.ultraborder.storage;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.BorderShape;
import de.ultraborder.model.WallDefinition;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class BorderStore {
    private final UltraBorderPlugin plugin;
    private final Map<String, BorderDefinition> borders = new LinkedHashMap<>();
    private final Map<String, WallDefinition> walls = new LinkedHashMap<>();

    public BorderStore(UltraBorderPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        borders.clear();
        walls.clear();
        ConfigurationSection borderSection = plugin.getConfig().getConfigurationSection("borders");
        if (borderSection != null) {
            for (String key : borderSection.getKeys(false)) {
                ConfigurationSection s = borderSection.getConfigurationSection(key);
                if (s == null) continue;
                try {
                    String world = s.getString("world", key);
                    BorderDefinition border = new BorderDefinition(world, BorderShape.parse(s.getString("shape", "circle")),
                        s.getDouble("center-x"), s.getDouble("center-z"), s.getDouble("radius", 1000), s.getBoolean("enabled", true));
                    borders.put(normalize(world), border);
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Ungültige Border '" + key + "': " + ex.getMessage());
                }
            }
        }
        ConfigurationSection wallSection = plugin.getConfig().getConfigurationSection("walls");
        if (wallSection != null) {
            for (String key : wallSection.getKeys(false)) {
                ConfigurationSection s = wallSection.getConfigurationSection(key);
                if (s == null) continue;
                try {
                    WallDefinition wall = new WallDefinition(key, s.getString("world", "world"),
                        s.getDouble("pos1.x"), s.getDouble("pos1.y"), s.getDouble("pos1.z"),
                        s.getDouble("pos2.x"), s.getDouble("pos2.y"), s.getDouble("pos2.z"),
                        s.getBoolean("infinite-width"), s.getBoolean("infinite-height"), s.getBoolean("enabled", true));
                    walls.put(normalize(key), wall);
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Ungültige Wall '" + key + "': " + ex.getMessage());
                }
            }
        }
    }

    public void save() {
        plugin.getConfig().set("borders", null);
        for (BorderDefinition border : borders.values()) {
            String path = "borders." + border.world();
            plugin.getConfig().set(path + ".world", border.world());
            plugin.getConfig().set(path + ".shape", border.shape().name().toLowerCase(Locale.ROOT));
            plugin.getConfig().set(path + ".center-x", border.centerX());
            plugin.getConfig().set(path + ".center-z", border.centerZ());
            plugin.getConfig().set(path + ".radius", border.radius());
            plugin.getConfig().set(path + ".enabled", border.enabled());
        }
        plugin.getConfig().set("walls", null);
        for (WallDefinition wall : walls.values()) {
            String path = "walls." + wall.name();
            plugin.getConfig().set(path + ".world", wall.world());
            plugin.getConfig().set(path + ".pos1.x", wall.x1());
            plugin.getConfig().set(path + ".pos1.y", wall.y1());
            plugin.getConfig().set(path + ".pos1.z", wall.z1());
            plugin.getConfig().set(path + ".pos2.x", wall.x2());
            plugin.getConfig().set(path + ".pos2.y", wall.y2());
            plugin.getConfig().set(path + ".pos2.z", wall.z2());
            plugin.getConfig().set(path + ".infinite-width", wall.infiniteWidth());
            plugin.getConfig().set(path + ".infinite-height", wall.infiniteHeight());
            plugin.getConfig().set(path + ".enabled", wall.enabled());
        }
        plugin.saveConfig();
    }

    public Optional<BorderDefinition> border(String world) { return Optional.ofNullable(borders.get(normalize(world))); }
    public Collection<BorderDefinition> borders() { return borders.values(); }
    public Collection<WallDefinition> walls() { return walls.values(); }
    public Collection<WallDefinition> walls(String world) { return walls.values().stream().filter(w -> w.world().equalsIgnoreCase(world)).toList(); }
    public Optional<WallDefinition> wall(String name) { return Optional.ofNullable(walls.get(normalize(name))); }
    public void put(BorderDefinition border) { borders.put(normalize(border.world()), border); save(); }
    public void put(WallDefinition wall) { walls.put(normalize(wall.name()), wall); save(); }
    public boolean removeBorder(String world) { boolean changed = borders.remove(normalize(world)) != null; if (changed) save(); return changed; }
    public boolean removeWall(String name) { boolean changed = walls.remove(normalize(name)) != null; if (changed) save(); return changed; }

    private static String normalize(String value) { return value.toLowerCase(Locale.ROOT); }
}
