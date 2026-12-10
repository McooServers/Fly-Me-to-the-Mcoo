# Fly Me to the Mcoo

A Fabric vehicle mod for **Minecraft Java Edition 26.2**. The server is authoritative; the client mod provides the GUI, controls, and custom vehicle rendering. Players without the client mod can still join a server that runs the mod and play vanilla.

## Requirements

- Minecraft Java Edition 26.2
- Fabric Loader 0.19.3 or newer
- Fabric API 0.161.0+26.2 or newer
- Java 25
- **Client GUI only**: HiOre `26.45.52+26.2` or newer, installed as a separate client-side mod (LGPL-3.0-only). HiOre is optional and is never bundled with this mod.

## Installation

- **Server**: install Fabric Loader and Fabric API for 26.2, then put `flymetothemcoo-<version>-standalone.jar` into `mods/`. HiOre is not required on a dedicated server and must not be installed there. Vehicle packs live under `config/flymetothemcoo/packs/` on the server; run `/flymetothemcoo reload` after adding or editing them.
- **Client**: install Fabric Loader, Fabric API, and the same `flymetothemcoo-<version>-standalone.jar`. To use the Garage and 3D preview GUI, also install HiOre `26.45.52+26.2` or newer as a separate mod jar in `mods/`. Without HiOre, connecting, driving, HUD, and world vehicle rendering still work; `/flymetothemcoo garage` and the preview screen show a chat notice explaining that HiOre is required. The client does not need local vehicle model files; the server distributes them.
- **Vanilla client**: players without Fabric or the mod can connect and play normally. They only observe vehicles as vanilla proxy entities.

## Current status

Playable in early form: server-authoritative flight, fuel/health, persistence & reconnect, a browser-style GUI (open with `/flymetothemcoo garage` when HiOre is installed), config-driven vehicle definitions with hot reload (`/flymetothemcoo reload`) and server-side model distribution. The project is moving toward a general, pack-driven vehicle platform.

## License

GPL-3.0-only. This project reuses code and models from [ImmersiveAircraft](https://github.com/Luke100000/ImmersiveAircraft), also GPL-3.0. See `LICENSE` and `NOTICE`.

## Disclaimer

This is an unofficial mod. It is not affiliated with or endorsed by Mojang Studios or Microsoft.