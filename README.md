# UltraBorder

UltraBorder is a server plugin with an optional Fabric client mod. It supports circular or square world borders and freely aligned, two-sided walls.

## Features

- One custom border per world: `circle` or `square`, with a configurable center and radius.
- Any number of named straight or diagonal walls per world.
- Finite or infinite width and finite or full-world height.
- Two-sided wall collision for normal movement in Survival and Adventure mode.
- Walls act as authoritative two-sided hard borders in every game mode. Use `/tp` or the explicit bypass permission to switch sides.
- Fast vehicles are returned inside the world border without intentionally ejecting their passengers.
- Optional prevention and correction of non-player entities outside the world border.
- Two-sided collision and knockback for players, vehicles, mounts, living entities, items, projectiles, and other moving entities at custom walls.
- Post-dismount validation prevents rapid mount, dismount, and sneak timing from leaving players beyond a wall or world border.
- Ender Pearl and Chorus Fruit teleports cannot cross or land inside custom walls.
- Piston and dispenser actions cannot move content across custom walls.
- Nether portals cannot be created or used within a configurable radius of a wall or world-border edge, including the corresponding 8:1-scaled location in the linked dimension.
- Bypass permission: `ultraborder.bypass`.
- With the client mod: GPU-rendered surfaces using Minecraft's animated vanilla world-border texture and rendering pipeline.
- Rendering up to the client's effective render distance, independent of entity distance and particles.
- Without the client mod: the plugin remains usable and displays particles as a fallback. Square borders still use Minecraft's native world border.
- The client mod can be optional or required by the server administrator.
- Configuration is stored in `plugins/UltraBorder/config.yml`.
- Command tab completion is included.

## Compatibility

- Server: one JAR supports Paper and Purpur on Minecraft 1.21.x, 26.1.x, 26.2, 26.3, 26.4, and 26.4.1. Minecraft 26.4.1 was tested on Paper 81 (alpha) and Purpur 2668 (experimental).
- Spigot and Bukkit-derived servers may work because the implementation uses Bukkit API classes, but they are not part of the tested release matrix.
- Client mod: separate Fabric builds are provided for Minecraft 1.21.11, 26.1.x, 26.2, 26.3, 26.4, and 26.4.1. Install the artifact matching the client's Minecraft release line.
- Minecraft 26.x client builds require Java 25. The 1.21 client build requires Java 21.
- The Minecraft 26.2 client submits geometry through Minecraft's backend-neutral rendering API and works with both OpenGL and Vulkan.
- Players without the client mod may join when `client-mod.required` is set to `false`.

## Installation

1. Place the built UltraBorder server-plugin JAR in the server's `plugins` directory.
2. Optionally install the matching UltraBorder client-mod JAR, Fabric Loader, and Fabric API on each client.
3. Start or restart the server.

By default, the client mod is optional.

## Client Mod Requirement

The requirement can be configured permanently in `plugins/UltraBorder/config.yml`:

```yaml
client-mod:
  required: false
  handshake-timeout-ticks: 100
  kick-message: "§cThe UltraBorder client mod is required on this server."
  disable-particles-for-modded-players: true
```

- `required: false`: players with and without the client mod may join.
- `required: true`: players without a compatible client mod are disconnected after the handshake timeout.
- `handshake-timeout-ticks`: time allowed for the client mod handshake. Twenty ticks equal approximately one second.
- `disable-particles-for-modded-players`: disables the fallback particles for players using the client mod.

The setting can also be changed while the server is running:

```text
/ub modrequired <true|false>
```

This command saves the new value to the configuration file.

## World-Border Entity Control

Entity handling applies only to the configured world border and never to custom walls:

```yaml
world-border-entities:
  enabled: true
  prevent-spawns-outside: true
  keep-entities-inside: true
  scan-interval-ticks: 10
  extra-margin: 0.1
```

- `enabled`: master switch for all world-border entity handling.
- `prevent-spawns-outside`: cancels non-player entity spawns outside the border.
- `keep-entities-inside`: immediately returns moving vehicles and periodically returns other loaded entities.
- `scan-interval-ticks`: interval used to check loaded non-player entities. Vehicle movement is checked immediately.
- `extra-margin`: additional distance kept between an entity's bounding box and the border.

Paper keeps vehicle passengers attached during border correction. A compatible fallback is used on Bukkit-based servers without Paper's passenger-retention teleport flag.

## Wall Physics

Walls keep both sides playable. They do not define an inside or outside area like a world border. Instead, an entity that touches a wall is kept on its current side and pushed away from the surface.

```yaml
wall-physics:
  extra-clearance: 0.1
  knockback: 0.45
  track-non-living-entities: true
```

- `extra-clearance`: additional collision distance beyond the player's or entity's bounding-box radius.
- `knockback`: horizontal speed applied away from the wall after a collision.
- `track-non-living-entities`: enables tick-level fallback tracking for objects without movement events, including items and projectiles.

## Wall Exploit Protection

Survival and Adventure players cannot place entities such as boats or minecarts on the opposite side of a custom wall. Cross-wall mounting and entity interaction are cancelled. Boats, minecarts, pigs, horses, camels, striders, items, projectiles, and other moving entities are kept on their current side and pushed away from the wall. The continuous collision zone closes finite-wall endpoint gaps, including intersections with a world border. The player's safe side is captured before entering any mount or bed; immediate and delayed checks restore that side after dismounting or leaving the bed. This prevents boats, horses, pigs, beds, and similar position-changing mechanics from using an object inside the wall as a bridge. Pistons and dispensers are also prevented from moving or dispensing through a wall.

Creative and Spectator movement obeys custom walls. Players with `ultraborder.bypass` retain an explicit administrative bypass.

Ender Pearls, Chorus Fruit, portals, plugin teleports, dismounts, and other non-command position changes are treated as physical movement and cannot switch wall sides. A successful `/tp` command updates the player's assigned wall side. Players with `ultraborder.bypass` are exempt.

Minecraft's automatic dismount and bed-exit position changes are also treated as physical movement. If Minecraft selects a position across a wall, UltraBorder replaces it with the player's stored safe-side position before the teleport is applied and keeps the delayed validation active.

Every moving entity also maintains its own last safe wall-side position. If a ridden pig, horse, camel, strider, boat, minecart, or another entity is reported slightly beyond the wall because of movement desynchronization, UltraBorder restores the entire mount and passenger stack to the last position outside the collision zone.

## Nether Portal Protection

UltraBorder checks both ends of every Overworld-to-Nether portal route. Coordinates are projected with Minecraft's vanilla 8:1 scale, so a wall or border in the Nether also protects its corresponding Overworld portal location and vice versa. Portal search may not relocate a destination across a wall. Existing portals, automatic paired portals, players, entities, vehicles, and mounted passengers use the same checks.

```yaml
portal-protection:
  enabled: true
  safety-radius: 5.0
  block-creation: true
  block-use: true
  blocked-message: "§cNether portals cannot be created or used near an UltraBorder wall or border."
```

The radius is measured in blocks in the dimension containing the protected boundary. End portals are not affected. Players with `ultraborder.bypass` may still use protected Nether portals for administrative purposes.

## Commands

```text
/ub border create <circle|square> <radius> [centerX centerZ]
/ub border center <x> <z>
/ub border radius <radius>
/ub border shape <circle|square>
/ub border info
/ub border delete

/ub pos1 [x y z]
/ub pos2 [x y z]
/ub selection
/ub selection clear
/ub wall create <name> [infiniteWidth] [infiniteHeight]
/ub wall center <name> <x> <z>
/ub wall infinitewidth <name> <true|false>
/ub wall infiniteheight <name> <true|false>
/ub wall info <name>
/ub wall list
/ub wall delete <name>

/ub modrequired <true|false>
/ub reload
```

Running `/ub pos1` or `/ub pos2` without coordinates uses the player's current position. For walls with finite height, the two Y coordinates define the lower and upper edges.

Run `/ub selection` to review both endpoints and see which step comes next before creating a wall.
Run `/ub selection clear` to reset your endpoints before starting a new wall. Existing walls stay in place.

## Permissions

```text
ultraborder.admin
ultraborder.bypass
```

- `ultraborder.admin`: grants access to UltraBorder administration commands. It is assigned to server operators by default.
- `ultraborder.bypass`: allows a player to cross all configured borders and walls.

## Rendering

The unmodified Minecraft client can natively display only one axis-aligned square world border. Circular borders, diagonal walls, and multiple independent walls cannot be transmitted as native world borders through the vanilla protocol.

The optional Fabric client mod therefore builds circles and walls as world geometry. It uses Minecraft's built-in `forcefield` texture and world-border rendering pipeline. No particles or entities are used for the modded rendering, so entity distance does not affect its visibility.

Players without the mod receive the server-side particle fallback for circular borders and walls. Collision remains enforced by the server in both cases.

## Building

Build and test the server plugin:

```text
mvn test package
```

Build the Fabric client mod on Windows:

```text
cd client-mod
gradlew.bat build
```

Build a Minecraft 26.x Fabric client from the dedicated multi-version project:

```text
cd client-mod-26x
../client-mod/gradlew.bat -p . build -Ptarget=26.1
../client-mod/gradlew.bat -p . build -Ptarget=26.2
../client-mod/gradlew.bat -p . build -Ptarget=26.3
../client-mod/gradlew.bat -p . build -Ptarget=26.4
../client-mod/gradlew.bat -p . build -Ptarget=26.4.1
```

On Linux or macOS:

```text
cd client-mod
./gradlew build
```

For the 26.x project on Linux or macOS, use the same target values with the wrapper from the client project.

The build output contains a server-plugin JAR and a client-mod JAR. Their exact names and locations may vary between versions and build configurations.

## License

This project is licensed under the Creative Commons Attribution 4.0 International license (`CC BY 4.0`). See [LICENSE](LICENSE) for the complete license text.

## Example

Create a circular border centered at `0, 0` with a radius of 1,000 blocks:

```text
/ub border create circle 1000 0 0
```

Create an infinitely wide and infinitely high wall using the player's current positions:

```text
/ub pos1
/ub pos2
/ub wall create middle true true
```
