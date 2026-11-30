# G2 proxy evidence (2026-11-30)

Environment:
- Minecraft 26.2, Fabric Loader 0.19.3, Fabric API 0.161.0+26.2, Java 25.0.4
- Dedicated dev server + dev client, offline mode, RCON enabled locally
- Client username: `Player195` (offline UUID `6a12f6e4-e9d6-38e2-bb44-10484bb75cf2`)

Method:
- No global keyboard/mouse injection was used for the final capture.
- Server commands were sent through RCON (`op`, `execute as ... run flymetothemcoo proxy air|ground`, `tp`, `ride ... dismount`).
- Screenshots were captured with Win32 `PrintWindow(..., PW_RENDERFULLCONTENT)` on the Minecraft window handle; this works while the game window is covered and does not move the user's mouse or type into another window.

Air proxy:
- Command: `execute as Player195 at Player195 run flymetothemcoo proxy air`
- Result: `Spawned air proxy.`
- `data get entity Player195 RootVehicle` showed:
  - `id: "minecraft:happy_ghast"`
  - `Tags: ["flymetothemcoo:proxy", "flymetothemcoo:owner:6a12...", "flymetothemcoo:type:air"]`
  - `NoAI: 1b`, `Silent: 1b`, `Invulnerable: 1b`, `Glowing: 1b`, `PersistenceRequired: 1b`, `NoGravity: 1b`
  - Negative `Age` (baby), `Health: 20.0f`
- Screenshots:
  - `docs/evidence/g2-proxy-air-close.png` — baby proxy close-up, red glow outline
  - `docs/evidence/g2-proxy-air-spectator.png` — spectator overview, red glowing proxy above terrain

Ground proxy:
- Command: `execute as Player195 at Player195 run flymetothemcoo proxy ground`
- Result: `Spawned ground proxy.`
- `ride Player195 dismount` → `Player195 stopped riding Minecart`
- Screenshot: `docs/evidence/g2-proxy-ground.png` — minecart proxy with glow outline

Known limitations (still open for G2/G3):
- The dev client still renders the vanilla proxy entity; hiding it and drawing `.bbmodel` is G3 (`OreModelPreview`/world renderer).
- Non-owner ride/interaction was not yet tested with a second live player. The server callback rejects non-owner use, and `ProxyTagsTest` covers owner-tag matching, but the runtime Gate still needs a second client.
- The baby Happy Ghast appears small/boxy in first person; driver camera/seat visual needs the G3 renderer and a dedicated camera check.