package de.ultraborder.command;

import de.ultraborder.UltraBorderPlugin;
import de.ultraborder.model.BorderDefinition;
import de.ultraborder.model.BorderShape;
import de.ultraborder.model.WallDefinition;
import de.ultraborder.storage.BorderStore;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class UltraBorderCommand implements CommandExecutor, TabCompleter {
    private static final String PREFIX = "§8[§bUltraBorder§8] §7";
    private final UltraBorderPlugin plugin;
    private final BorderStore store;
    private final Map<UUID, Selection> selections = new HashMap<>();

    public UltraBorderCommand(UltraBorderPlugin plugin, BorderStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) { help(sender); return true; }
        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "pos1" -> setPosition(sender, true, args);
                case "pos2" -> setPosition(sender, false, args);
                case "selection" -> selection(sender, args);
                case "border" -> border(sender, args);
                case "wall" -> wall(sender, args);
                case "modrequired" -> {
                    if (args.length != 2) throw new IllegalArgumentException("Syntax: /ub modrequired <true|false>");
                    plugin.modBridge().setRequired(bool(args[1]));
                    success(sender, "Clientmod-Pflicht: " + plugin.modBridge().isRequired());
                }
                case "reload" -> { plugin.reloadEverything(); success(sender, "Konfiguration neu geladen."); }
                default -> error(sender, "Unbekannter Unterbefehl. Nutze /ub help.");
            }
        } catch (IllegalArgumentException ex) { error(sender, ex.getMessage()); }
        return true;
    }

    private void setPosition(CommandSender sender, boolean first, String[] args) {
        Player player = requirePlayer(sender);
        Location location;
        if (args.length == 1) location = player.getLocation();
        else if (args.length == 4) location = new Location(player.getWorld(), number(args[1], "X"), number(args[2], "Y"), number(args[3], "Z"));
        else throw new IllegalArgumentException("Syntax: /ub pos" + (first ? "1" : "2") + " [x y z]");
        Selection old = selections.getOrDefault(player.getUniqueId(), new Selection(null, null));
        Selection selection = first ? new Selection(location, old.pos2()) : new Selection(old.pos1(), location);
        selections.put(player.getUniqueId(), selection);
        success(sender, "Pos" + (first ? "1" : "2") + " gesetzt: " + format(location));
        sender.sendMessage(PREFIX + selectionHint(selection));
    }

    private void selection(CommandSender sender, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("clear")) {
            Player player = requirePlayer(sender);
            selections.remove(player.getUniqueId());
            success(sender, "Auswahl geleert. Setze die Endpunkte mit /ub pos1 und /ub pos2.");
            return;
        }
        requireLength(args, 1, "/ub selection [clear]");
        Player player = requirePlayer(sender);
        Selection selection = selections.getOrDefault(player.getUniqueId(), new Selection(null, null));
        sender.sendMessage(PREFIX + "Pos1: §f" + (selection.pos1() == null ? "nicht gesetzt" : format(selection.pos1())));
        sender.sendMessage(PREFIX + "Pos2: §f" + (selection.pos2() == null ? "nicht gesetzt" : format(selection.pos2())));
        sender.sendMessage(PREFIX + selectionHint(selection));
    }

    private static String selectionHint(Selection selection) {
        if (selection.pos1() == null && selection.pos2() == null) return "Setze die Endpunkte mit /ub pos1 und /ub pos2.";
        if (selection.pos1() == null) return "Setze den fehlenden Endpunkt mit /ub pos1.";
        if (selection.pos2() == null) return "Setze den fehlenden Endpunkt mit /ub pos2.";
        if (!selection.pos1().getWorld().equals(selection.pos2().getWorld())) {
            return "§eSetze beide Endpunkte in derselben Welt.";
        }
        return "Auswahl bereit. Erstelle die Wand mit /ub wall create <name>.";
    }

    private void border(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (args.length < 2) throw new IllegalArgumentException("Syntax: /ub border <create|center|radius|shape|delete|info>");
        String world = player.getWorld().getName();
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length != 4 && args.length != 6) throw new IllegalArgumentException("Syntax: /ub border create <circle|square> <radius> [centerX centerZ]");
                BorderShape shape = BorderShape.parse(args[2]);
                double radius = positive(args[3], "Radius");
                double x = args.length == 6 ? number(args[4], "centerX") : 0;
                double z = args.length == 6 ? number(args[5], "centerZ") : 0;
                store.put(new BorderDefinition(world, shape, x, z, radius, true));
                success(sender, shape.name().toLowerCase(Locale.ROOT) + "-Border mit Radius " + radius + " und Mitte " + x + ", " + z + " erstellt.");
            }
            case "center" -> {
                requireLength(args, 4, "/ub border center <x> <z>");
                store.put(requireBorder(world).withCenter(number(args[2], "X"), number(args[3], "Z")));
                success(sender, "Border-Mitte geändert.");
            }
            case "radius" -> {
                requireLength(args, 3, "/ub border radius <radius>");
                store.put(requireBorder(world).withRadius(positive(args[2], "Radius")));
                success(sender, "Border-Radius geändert.");
            }
            case "shape", "form" -> {
                requireLength(args, 3, "/ub border shape <circle|square>");
                store.put(requireBorder(world).withShape(BorderShape.parse(args[2])));
                success(sender, "Border-Form geändert.");
            }
            case "delete", "remove" -> {
                if (!store.removeBorder(world)) throw new IllegalArgumentException("In dieser Welt existiert keine Border.");
                plugin.clearVisualBorders();
                success(sender, "Border gelöscht.");
            }
            case "info" -> {
                BorderDefinition b = requireBorder(world);
                sender.sendMessage(PREFIX + "Form=§f" + b.shape().name().toLowerCase(Locale.ROOT) + "§7, Radius=§f" + b.radius() + "§7, Mitte=§f" + b.centerX() + ", " + b.centerZ());
            }
            default -> throw new IllegalArgumentException("Syntax: /ub border <create|center|radius|shape|delete|info>");
        }
    }

    private void wall(CommandSender sender, String[] args) {
        if (args.length < 2) throw new IllegalArgumentException("Syntax: /ub wall <create|center|infinitewidth|infiniteheight|delete|list|info>");
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> createWall(sender, args);
            case "center" -> {
                requireLength(args, 5, "/ub wall center <name> <x> <z>");
                WallDefinition wall = requireWall(args[2]);
                store.put(wall.withCenter(number(args[3], "X"), number(args[4], "Z")));
                success(sender, "Wall '" + wall.name() + "' verschoben.");
            }
            case "infinitewidth", "infinite-width" -> {
                requireLength(args, 4, "/ub wall infinitewidth <name> <true|false>");
                WallDefinition wall = requireWall(args[2]);
                store.put(wall.withInfiniteWidth(bool(args[3])));
                success(sender, "Unendliche Breite für '" + wall.name() + "' geändert.");
            }
            case "infiniteheight", "infinite-height" -> {
                requireLength(args, 4, "/ub wall infiniteheight <name> <true|false>");
                WallDefinition wall = requireWall(args[2]);
                store.put(wall.withInfiniteHeight(bool(args[3])));
                success(sender, "Unendliche Höhe für '" + wall.name() + "' geändert.");
            }
            case "delete", "remove" -> {
                requireLength(args, 3, "/ub wall delete <name>");
                if (!store.removeWall(args[2])) throw new IllegalArgumentException("Wall nicht gefunden: " + args[2]);
                success(sender, "Wall gelöscht.");
            }
            case "list" -> sender.sendMessage(PREFIX + "Walls: §f" + (store.walls().isEmpty() ? "keine" : String.join("§7, §f", store.walls().stream().map(WallDefinition::name).toList())));
            case "info" -> {
                requireLength(args, 3, "/ub wall info <name>");
                WallDefinition w = requireWall(args[2]);
                sender.sendMessage(PREFIX + "§f" + w.name() + "§7 in §f" + w.world() + "§7: " + point(w.x1(), w.y1(), w.z1()) + " -> " + point(w.x2(), w.y2(), w.z2()) + ", infiniteWidth=§f" + w.infiniteWidth() + "§7, infiniteHeight=§f" + w.infiniteHeight());
            }
            default -> throw new IllegalArgumentException("Syntax: /ub wall <create|center|infinitewidth|infiniteheight|delete|list|info>");
        }
    }

    private void createWall(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (args.length < 3 || args.length > 5) throw new IllegalArgumentException("Syntax: /ub wall create <name> [infiniteWidth] [infiniteHeight]");
        if (!args[2].matches("[A-Za-z0-9_-]{1,32}")) throw new IllegalArgumentException("Name: nur A-Z, 0-9, _ und -, maximal 32 Zeichen.");
        Selection selection = selections.get(player.getUniqueId());
        if (selection == null || selection.pos1() == null || selection.pos2() == null) throw new IllegalArgumentException("Setze zuerst /ub pos1 und /ub pos2.");
        if (selection.pos1().getWorld() != selection.pos2().getWorld()) throw new IllegalArgumentException("Pos1 und Pos2 müssen in derselben Welt liegen.");
        boolean infiniteWidth = args.length >= 4 && bool(args[3]);
        boolean infiniteHeight = args.length >= 5 && bool(args[4]);
        Location a = selection.pos1();
        Location b = selection.pos2();
        WallDefinition wall = new WallDefinition(args[2], a.getWorld().getName(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), infiniteWidth, infiniteHeight, true);
        store.put(wall);
        success(sender, "Wall '" + wall.name() + "' erstellt (beidseitig blockierend). Mitte X/Z: " + String.format(Locale.ROOT, "%.2f %.2f", (a.getX() + b.getX()) / 2, (a.getZ() + b.getZ()) / 2));
    }

    private void help(CommandSender sender) {
        sender.sendMessage("§b§lUltraBorder §7– Befehle");
        sender.sendMessage("§f/ub border create <circle|square> <radius> [x z]");
        sender.sendMessage("§f/ub border <center x z|radius r|shape form|info|delete>");
        sender.sendMessage("§f/ub pos1 [x y z] §7und §f/ub pos2 [x y z] §7– Endpunkte setzen");
        sender.sendMessage("§f/ub selection §7– Endpunkte und nächsten Schritt anzeigen");
        sender.sendMessage("§f/ub selection clear §7– Eigene Endpunkte zurücksetzen");
        sender.sendMessage("§f/ub wall create <name> [infiniteWidth] [infiniteHeight]");
        sender.sendMessage("§f/ub modrequired <true|false>");
        sender.sendMessage("§f/ub wall <center name x z|infinitewidth name bool|infiniteheight name bool|info name|list|delete name>");
        sender.sendMessage("§f/ub reload");
    }

    private BorderDefinition requireBorder(String world) { return store.border(world).orElseThrow(() -> new IllegalArgumentException("In dieser Welt existiert keine Border.")); }
    private WallDefinition requireWall(String name) { return store.wall(name).orElseThrow(() -> new IllegalArgumentException("Wall nicht gefunden: " + name)); }
    private static Player requirePlayer(CommandSender sender) { if (sender instanceof Player p) return p; throw new IllegalArgumentException("Dieser Befehl benötigt einen Spieler."); }
    private static void requireLength(String[] args, int length, String syntax) { if (args.length != length) throw new IllegalArgumentException("Syntax: " + syntax); }
    private static double number(String value, String label) { try { double n = Double.parseDouble(value); if (!Double.isFinite(n)) throw new NumberFormatException(); return n; } catch (NumberFormatException ex) { throw new IllegalArgumentException(label + " muss eine Zahl sein."); } }
    private static double positive(String value, String label) { double n = number(value, label); if (n <= 0) throw new IllegalArgumentException(label + " muss größer als 0 sein."); return n; }
    private static boolean bool(String value) { if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("ja")) return true; if (value.equalsIgnoreCase("false") || value.equalsIgnoreCase("nein")) return false; throw new IllegalArgumentException("Erwartet: true oder false."); }
    private static String format(Location l) { return point(l.getX(), l.getY(), l.getZ()) + " in " + l.getWorld().getName(); }
    private static String point(double x, double y, double z) { return String.format(Locale.ROOT, "%.2f %.2f %.2f", x, y, z); }
    private static void success(CommandSender sender, String text) { sender.sendMessage(PREFIX + "§a" + text); }
    private static void error(CommandSender sender, String text) { sender.sendMessage(PREFIX + "§c" + text); }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) return List.of();
        List<String> choices = new ArrayList<>();
        if (args.length == 1) choices.addAll(List.of("help", "pos1", "pos2", "selection", "border", "wall", "modrequired", "reload"));
        else if (args.length == 2 && args[0].equalsIgnoreCase("selection") && sender instanceof Player) choices.add("clear");
        else if (args.length == 2 && args[0].equalsIgnoreCase("modrequired")) choices.addAll(List.of("true", "false"));
        else if (args.length == 2 && args[0].equalsIgnoreCase("border")) choices.addAll(List.of("create", "center", "radius", "shape", "info", "delete"));
        else if (args.length == 2 && args[0].equalsIgnoreCase("wall")) choices.addAll(List.of("create", "center", "infinitewidth", "infiniteheight", "info", "list", "delete"));
        else if (args.length == 3 && args[0].equalsIgnoreCase("border") && (args[1].equalsIgnoreCase("create") || args[1].equalsIgnoreCase("shape"))) choices.addAll(List.of("circle", "square"));
        else if (args.length == 3 && args[0].equalsIgnoreCase("wall") && !args[1].equalsIgnoreCase("create") && !args[1].equalsIgnoreCase("list")) choices.addAll(store.walls().stream().map(WallDefinition::name).toList());
        else if (args.length >= 4 && args[0].equalsIgnoreCase("wall") && (args[1].toLowerCase(Locale.ROOT).startsWith("infinite") || args[1].equalsIgnoreCase("create"))) choices.addAll(List.of("true", "false"));
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(v -> v.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }

    private record Selection(Location pos1, Location pos2) {}
}
