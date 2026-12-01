# Fly Me to the Mcoo

A Fabric vehicle mod for **Minecraft Java Edition 26.2**. The server is authoritative; the client mod provides the GUI, controls, and custom vehicle rendering. Players without the client mod can still join a server that runs the mod and play vanilla.

## Requirements

- Minecraft Java Edition 26.2
- Fabric Loader 0.19.3 or newer
- Fabric API 0.161.0+26.2 or newer
- Java 25

## Installation

- **Server**: put the mod jar into `mods/`. Vehicle definitions and models live under `config/flymetothemcoo/` on the server. Run `/flymetothemcoo reload` after editing them.
- **Client**: put the same mod jar into `mods/` to use the vehicle GUI, controls, HUD, and custom models. The client does not need local vehicle model files; the server distributes them.
- **Vanilla client**: players without the mod can connect and play normally. They only observe vehicles as vanilla proxy entities.

## Current status

Playable in early form: server-authoritative flight, fuel/health, persistence & reconnect, a browser-style GUI (open with `/flymetothemcoo garage`), config-driven vehicle definitions with hot reload (`/flymetothemcoo reload`) and server-side model distribution. The project is moving toward a general, pack-driven vehicle platform.

## License

GPL-3.0-only. This project reuses code and models from [ImmersiveAircraft](https://github.com/Luke100000/ImmersiveAircraft), also GPL-3.0. See `LICENSE` and `NOTICE`.

## Disclaimer

This is an unofficial mod. It is not affiliated with or endorsed by Mojang Studios or Microsoft.