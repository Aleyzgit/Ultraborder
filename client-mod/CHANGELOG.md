# UltraBorder Fabric Client Mod Changelog

All notable changes to the UltraBorder Fabric client mod are documented in this file.

## 1.2.8 - 2026-08-16

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.8 server portal-protection release.
- No client-side rendering or network protocol changes were required.

## 1.2.7 - 2026-08-12

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.7 server mount-protection release.
- No client-side rendering or network protocol changes were required.

## 1.2.6 - 2026-08-12

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.6 server hard-wall release.
- No client-side rendering or network protocol changes were required.

## 1.2.5 - 2026-08-12

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.5 server entity-side-lock release.
- No client-side rendering or network protocol changes were required.

## 1.2.4 - 2026-08-12

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.4 server dismount-protection release.
- No client-side rendering or network protocol changes were required.

## 1.2.3 - 2026-08-11

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.3 server teleport-protection release.
- No client-side rendering or network protocol changes were required.

## 1.2.2 - 2026-08-11

### Changed

- Synchronized the Fabric client version with the UltraBorder 1.2.2 server wall-physics release.
- No client-side rendering or network protocol changes were required.

## 1.2.1 - 2026-08-11

### Changed

- Brightened the custom world-border and wall tint to a clearer vanilla-style light blue.
- Applied the updated tint consistently to the Fabric builds for Minecraft 1.21.11, 26.1.x, and 26.2.

### Fixed

- Client-mod version synchronized with the server plugin collision and mount-safety release.

## 1.2.0 - 2026-08-11

### Added

- Added separate Fabric client builds for Minecraft 1.21.11, 26.1.x, and 26.2.
- Added Java 25 client builds for the unobfuscated Minecraft 26.x codebase.
- Added a dedicated 26.2 renderer that uses Minecraft's backend-neutral rendering submission API and supports both OpenGL and Vulkan.

### Changed

- The 26.1 and 26.2 clients share the existing UltraBorder handshake and synchronization protocol.
- Each Fabric artifact declares only the Minecraft release line it was built and tested against.

## 1.1.2 - 2026-08-11

### Changed

- Client-mod version synchronized with server plugin release 1.1.2.
- No client-side rendering or network protocol changes were required for the dismount safety fix.

## 1.1.1 - 2026-08-10

### Changed

- Client-mod version synchronized with server plugin release 1.1.1.
- No client-side rendering or network protocol changes were required for the wall exploit fixes.

## 1.1.0 - 2026-08-10

### Changed

- Client-mod version synchronized with server plugin release 1.1.0.
- No client-side rendering or network protocol changes were required for entity containment.

## 1.0.1 - 2026-08-10

### Changed

- Client-mod version synchronized with server plugin release 1.0.1.
- No client-side rendering or protocol changes were required for this release.

## 1.0.0 - 2026-08-10

### Added

- Client-to-server handshake for detecting compatible UltraBorder clients.
- Server-to-client synchronization of borders and walls.
- GPU-rendered circular borders and custom walls.
- Minecraft's built-in animated world-border texture and rendering pipeline.
- Rendering based on effective client render distance instead of entity distance.
- Support for finite and infinite wall dimensions.
- Automatic state updates after joining, respawning, changing worlds, or editing geometry.
- Client-mod icon and Fabric metadata.
