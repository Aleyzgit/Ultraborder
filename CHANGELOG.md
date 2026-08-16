# UltraBorder Server Plugin Changelog

All notable changes to the UltraBorder server plugin are documented in this file.

## 1.2.8 - 2026-08-16

### Added

- Added configurable Nether-portal protection around custom walls and world borders.
- Added Overworld-to-Nether coordinate projection using the vanilla 8:1 scale, so a boundary in either dimension also protects its corresponding portal location in the linked dimension.
- Added independent switches for blocking portal creation and portal use, with a configurable safety radius that defaults to five blocks.
- Added the same portal-route validation for players, entities, vehicles, and mounted passenger stacks.

### Fixed

- Prevented Nether portal search and automatic paired-portal creation from selecting a destination across a custom wall.
- Prevented existing portals near a wall or world-border edge from being used as a boundary bypass.
- Prevented creating an Overworld portal at coordinates that map too close to a Nether boundary, and vice versa.

### Preserved

- The `ultraborder.bypass` permission remains an explicit administrative exception for portal use.
- End portals and End platform creation are unaffected.

## 1.2.7 - 2026-08-12

### Added

- Added immediate safe-side capture when a player mounts any rideable entity or enters any vehicle near a custom wall.
- Added an authoritative every-tick wall check for complete mount and passenger stacks.

### Fixed

- Prevented player-controlled saddled pigs from crossing a custom wall even when the pig's normal movement event is delayed or omitted by the server.
- Closed the one-tick mount window that could occur when mounting and accelerating toward a wall immediately.
- Boats, minecarts, horses, pigs, camels, striders, and other occupied entities are now restored together to their last safe side.

### Preserved

- Custom walls remain two-sided: entities may live on either side, but physical movement cannot switch sides.
- Successful player `/tp` commands remain the intended way to move a player across a wall.

## 1.2.6 - 2026-08-12

### Added

- Added an authoritative two-sided hard-border mode for every custom wall.
- Added world-border-style position clamping that keeps players at the configured clearance on their assigned side.

### Changed

- Each player and entity is assigned to the side from which it approaches a wall; neither side is globally considered inside or outside.
- Physical movement, mounts, vehicles, Ender Pearls, Chorus Fruit, portals, beds, dismounts, and non-command teleports can no longer change the assigned side.
- A successful `/tp` command updates the player's assigned side and is the normal way to cross a wall.
- Creative and Spectator movement now obeys hard walls. The explicit `ultraborder.bypass` permission remains available for administrative exceptions.

### Fixed

- Removed the remaining overlap state where repeated movement inside the collision zone could eventually select the opposite side.
- Wall collision now corrects the destination to the assigned side instead of only cancelling or rolling back a single movement event.

## 1.2.5 - 2026-08-12

### Added

- Added persistent safe-side tracking for every moving non-player entity, not only players.
- Added a generic side-lock check shared by pigs, horses, camels, striders, boats, minecarts, and other mounts or vehicles.

### Fixed

- Prevented saddled pigs controlled with a Carrot on a Stick from crossing custom walls.
- Prevented mount desynchronization from turning a tiny position already beyond the wall into an accepted movement away from it.
- Mounts and all passengers are now restored to the last position outside the complete wall collision zone.
- Living-entity movement receives both an immediate corrected destination and a next-tick passenger-retaining correction.
- The same protection is applied to vehicle movement, entity teleports, and fallback-tracked non-living entities.

### Preserved

- Both wall sides remain playable; each entity is bound only to the side from which it approached the wall.

## 1.2.4 - 2026-08-12

### Fixed

- Prevented boats facing a wall from placing their passenger on the opposite side during dismount.
- Dismount and bed-exit teleports are now treated as physical wall movement and validated before Minecraft applies their destination.
- Automatic `DISMOUNT` and `EXIT_BED` teleports no longer cancel the immediate and delayed safe-side checks.
- The fix applies generically to boats, minecarts, horses, pigs, camels, striders, and other mounts.

### Preserved

- Players can still dismount normally when Minecraft selects a destination on their current side of the wall.
- Intentional administrative and plugin teleports retain their existing behavior.

## 1.2.3 - 2026-08-11

### Added

- Added full-path wall validation for Ender Pearl and Chorus Fruit teleports.
- Added per-player tracking of the last safe wall side.

### Fixed

- Prevented Ender Pearls from teleporting players through custom walls, including pearls thrown while riding a vehicle or mount.
- Players already overlapping the wall collision zone are now bound to their last safe side instead of being able to choose either side.
- Players found inside a wall after joining or reloading receive a deterministic safe-side anchor.
- Blocked pearl destinations inside the wall collision zone as well as destinations beyond the wall.

### Preserved

- Creative players, Spectators, permission bypasses, and intentional plugin or command teleports can still cross custom walls.

## 1.2.2 - 2026-08-11

### Added

- Added two-sided wall knockback for players, mounts, vehicles, living entities, items, projectiles, and other moving entities.
- Added configurable wall clearance, knockback strength, and non-living entity tracking.
- Added pre-entry side anchors for every mount and for beds.

### Fixed

- Replaced center-point crossing checks with a continuous collision zone that accounts for entity bounding-box width.
- Sealed the remaining diagonal gap where a wall meets a world border.
- Living mount movement is now cancelled directly before the server applies it, preventing pigs, horses, camels, and striders from overriding a correction.
- Added a next-tick correction fallback for boats, minecarts, and other Bukkit vehicles.
- Entities already touching a wall may slide along it or move away, but cannot move closer or switch sides.
- Prevented dismounting from a boat, horse, pig, or other mount placed inside the collision zone to escape onto the opposite side.
- Prevented bed exit placement from moving a player through a wall.
- Internal safety teleports no longer cancel the delayed follow-up validation.

## 1.2.1 - 2026-08-11

### Fixed

- Closed an intersection bypass where world-border clamping skipped the custom-wall collision check.
- Added bounding-box-aware endpoint protection so players, mounts, vehicles, placed entities, pistons, and dispensers cannot squeeze around finite wall ends.
- Added immediate wall and world-border enforcement for pigs, horses, camels, striders, and other living mounts.
- Prevented mounting an entity that is already outside the world border.
- Prevented non-player entity teleports from bypassing active walls or enabled entity containment.
- Fast movement paths are checked as complete segments so mounts cannot tunnel through a wall between ticks.

## 1.2.0 - 2026-08-11

### Added

- Added one server build compatible with Paper and Purpur across Minecraft 1.21.x, 26.1.x, and 26.2.
- Added matching client protocol support for separate Fabric builds targeting the 1.21, 26.1, and 26.2 release lines.

### Changed

- The server plugin now compiles against the oldest supported 1.21 API while retaining all existing border, wall, vehicle, and client-handshake features.
- Plugin metadata now declares the 1.21 API baseline so newer Paper and Purpur versions can load the same JAR.

## 1.1.2 - 2026-08-11

### Fixed

- Closed a timing exploit where rapidly placing, mounting, sneaking, and dismounting a boat could leave the player outside a custom wall or world border.
- Added immediate and delayed post-dismount safety checks that restore players to the mount's safe side.
- Players whose movement starts outside a world border are now clamped back inside instead of being returned to an already invalid location.
- Intentional teleports still cancel pending dismount correction and remain allowed across custom walls.

## 1.1.1 - 2026-08-10

### Fixed

- Prevented players from placing boats, minecarts, and other placeable entities through custom walls.
- Prevented entering vehicles and interacting with entities through custom walls.
- Prevented occupied and unoccupied vehicles from crossing custom walls.
- Prevented pistons from pushing or pulling blocks through custom walls.
- Prevented dispensers from dispensing through custom walls.
- Vehicle wall correction now moves the vehicle and its passengers together instead of correcting the rider separately.

### Preserved

- Creative players, Spectators, and players with `ultraborder.bypass` can still bypass walls.
- Teleports across custom walls remain allowed.

## 1.1.0 - 2026-08-10

### Added

- Configurable prevention of non-player entity spawns outside custom world borders.
- Immediate world-border correction for fast vehicles such as boosted boats.
- Periodic correction for other loaded entities, including fish and dropped entities.
- Bounding-box-aware safety margins for circular and square borders.
- Configuration switches for entity handling, spawn prevention, containment, scan interval, and margin.

### Changed

- Mounted players are no longer corrected separately when their managed vehicle reaches the world border.
- Paper vehicle teleports retain passengers; Bukkit-based servers use a passenger restoration fallback.
- Entity handling affects world borders only and does not change wall behavior.

## 1.0.1 - 2026-08-10

### Changed

- Creative and Spectator players can now pass through custom walls.
- Survival and Adventure players continue to be blocked by custom walls.
- Teleports can now cross custom walls in every game mode.
- Teleports to a location outside the configured world border remain blocked.
- Server plugin version updated to 1.0.1.

## 1.0.0 - 2026-08-10

### Added

- Circular and square world borders with configurable centers and radii.
- Named straight or diagonal walls with finite or infinite width and height.
- Two-sided server-side wall and border collision.
- Position selection using coordinates or the player's current position.
- Native square world-border display for unmodified clients.
- Particle fallback rendering for circular borders and walls.
- Client-mod handshake and geometry synchronization.
- Configurable optional or required client-mod mode.
- Administrative commands, permissions, persistence, and tab completion.
- Project icon and CC BY 4.0 license.
