# G3 render slice evidence (2026-11-30)

Scope of this slice:
- Client replaces the vanilla renderers for `minecraft:happy_ghast` and `minecraft:minecart`.
- Proxy entities are identified on the client without custom registry content.
- Proxy geometry is submitted through the 26.2 `DeferredRenderBuffer` + `SubmitNodeCollector` path adapted from ImmersiveAircraft 26.2.
- A white placeholder cube is drawn instead of the vanilla proxy model.

Key finding:
- Scoreboard tags are server-authoritative and were `tags=[]` on the client, so the first renderer pass returned `proxy=false` and rendered nothing.
- Fix: the server sets a synchronized, hidden custom name marker `flymetothemcoo:proxy`; the client checks `entity.getCustomName().getString()` in addition to tags.
- After the fix, the client log showed `proxy=true, name=literal{flymetothemcoo:proxy}` and the placeholder cube became visible.

Evidence:
- `docs/evidence/g3-placeholder.png` — modded client screenshot: proxy positioned 2 blocks in front, white cube rendered through the 26.2 submit path; vanilla Happy Ghast is hidden.
- Build: `./gradlew build --offline` → BUILD SUCCESSFUL; core tests 2/2.

Commands used (RCON; no keyboard/mouse injection):
- `gamemode creative Player195`
- `kill @e[type=minecraft:happy_ghast]`
- `execute as Player195 at Player195 run flymetothemcoo proxy air`
- `ride Player195 dismount`
- `gamemode spectator Player195`
- `tp @e[type=minecraft:happy_ghast,limit=1] 82.5 90 98.5`
- `tp Player195 82.5 90 96.5 0 0`

Screenshot method:
- Win32 `PrintWindow(hwnd, ..., PW_RENDERFULLCONTENT)` on the Minecraft window; works while covered, does not move the user's mouse.

Still open for G3:
- Replace the placeholder cube with the actual `.bbmodel` parser/renderer (reuse IA 26.2 `BBModel`/`BBModelRenderer`).
- Do not hide non-proxy Happy Ghasts/Minecarts: current replacement is proxy-only in behavior but replaces the vanilla renderer type-wide. Needs a dispatcher-level conditional or fallback renderer.
- GUI `OreModelPreview` PIP.
- Sodium/Iris check.
- Vanilla client visual check for the same scene.