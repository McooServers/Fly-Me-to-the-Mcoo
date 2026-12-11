# Fly Me to the Mcoo

A server-authoritative vehicle platform for **Minecraft Java Edition 26.2** (Fabric). The server
owns physics, research, crafting, repair, fuel, summoning and storage. The client mod adds the
Garage GUI, flight controls, HUD and custom vehicle rendering. Players without the client mod can
join and play normally.

## Requirements

- Minecraft Java Edition 26.2
- Fabric Loader 0.19.3 or newer
- Fabric API 0.161.0+26.2 or newer
- Java 25
- **Optional client GUI**: HiOre `26.53.62+26.2` or newer, installed separately in `mods/`
  (LGPL-3.0-only). HiOre is never bundled with this mod.

## Installation

- **Server**: install Fabric Loader and Fabric API for 26.2, then place
  `flymetothemcoo-<version>-standalone.jar` in `mods/`. HiOre is neither required nor supported on a
  dedicated server. Run `/flymetothemcoo reload` after adding or replacing vehicle packs.
- **Client**: install Fabric Loader, Fabric API and the same
  `flymetothemcoo-<version>-standalone.jar` in `mods/`. To use the Garage, install HiOre
  `26.53.62+26.2` or newer as a separate jar. Without HiOre, connecting, driving, HUD and world
  vehicle rendering still work, but `/flymetothemcoo garage` explains that HiOre is required.
- **Vanilla client**: no Fabric or mods needed. Players join normally and observe vehicles as
  vanilla proxy entities.

## Vehicle packs

The platform jar contains **no third-party vehicle models or textures**. Every vehicle is provided
by a server-side `pack_format=1` `.zip` pack:

1. Put one pack per vehicle in `config/flymetothemcoo/packs/` on the server.
2. Run `/flymetothemcoo reload`.
3. Connected clients download only the assets they are missing and refresh automatically.

Packs must declare their license, author, vehicle type, research cost, crafting and repair
materials, and accepted fuel. The old `config/flymetothemcoo/vehicles/` folder format is no longer
loaded; if it still exists, the server logs a one-time migration warning and continues with zero or
more `.zip` packs.

## Controls

| Action | Default key |
| :--- | :--- |
| Open garage | `V` |
| Pitch down / forward | `W` |
| Pitch up / backward | `S` |
| Steer left / right | `A` / `D` |
| Throttle up | `Space` |
| Throttle down / brake | `Left Shift` |
| Dismount | `R` |
| Free look | `Left Alt` |
| Mouse control toggle | `M` |

Every binding can be changed either in Minecraft **Options → Controls** or in the Garage
**Settings** tab; both edit the same key mappings. Hold the refuel button in the maintenance modal
to refuel continuously.

## Usage

- `/flymetothemcoo garage` — open the vehicle Garage (requires HiOre on the client).
- `/flymetothemcoo mouseflight <on|off|toggle>` — toggle mouse-flight steering.
- `/flymetothemcoo hud <topleft|topright|bottomleft|bottomright|off>` — move or hide the HUD.
- Administrators (permission level 2): `reload`, `list`, `give`, `remove`, `summon`, `store`.

## Compatibility

- Vanilla 26.2 clients can join servers without any registry or payload errors.
- Sodium and Iris are supported; vehicles use the standard 26.2 render pipeline and LOD.
- The client only caches assets distributed by the currently connected server, keyed by SHA-256.

## License

GPL-3.0-only. Flight physics, animation, camera and `.bbmodel` rendering code are derived from
[ImmersiveAircraft](https://github.com/Luke100000/ImmersiveAircraft), also GPL-3.0. See `LICENSE` and
`NOTICE`. HiOre is a separate LGPL-3.0-only client dependency.

## Disclaimer

This is an unofficial mod. It is not affiliated with or endorsed by Mojang Studios or Microsoft.