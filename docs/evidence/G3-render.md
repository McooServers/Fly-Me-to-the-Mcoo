# G3 render evidence (2026-11-30)

Scope:
- Client replaces the renderer for `minecraft:happy_ghast` and `minecraft:minecart`.
- Proxy entities are identified by a synchronized hidden custom name `flymetothemcoo:proxy` (scoreboard tags are server-only on the client).
- Proxy geometry is submitted through the 26.2 `DeferredRenderBuffer` + `SubmitNodeCollector` path adapted from ImmersiveAircraft 26.2.
- Non-proxy HappyGhasts/Minecarts delegate to the vanilla renderer, so unrelated vanilla entities are not hidden.
- The first `.bbmodel` slice parses bundled BlockBench cube elements (`objects/bamboo_hopper.bbmodel`, 51 cubes) and renders a static model. Bones/animations/mesh elements and the real texture are still pending.

Evidence:
- `docs/evidence/g3-bbmodel-render.png` — proxy model visible in the world; vanilla proxy hidden.
- `docs/evidence/g3-bbmodel-fallback.png` — proxy model plus a separately summoned non-proxy baby Happy Ghast; fallback renderer keeps the vanilla entity visible.
- `docs/evidence/g3-placeholder.png` — earlier placeholder cube slice.
- Build: `./gradlew build --offline` → BUILD SUCCESSFUL; core tests 2/2.

Key findings:
1. **Scoreboard tags do not reach the client.** `entity.entityTags()` was empty in client renderers. Fixed with a hidden, synchronized custom name marker.
2. **Missing `super.extractRenderState` crashed the client.** The first `.bbmodel` pass omitted the super call, leaving `EntityRenderState.entityType` unset; `EntityRenderDispatcher.submit` then found a null renderer and crashed with `Cannot invoke EntityRenderer.getRenderOffset ... because "renderer" is null`. Fixed by calling `super.extractRenderState(...)` before proxy/fallback dispatch.
3. **Gson classfile warnings vs `-Werror`.** Gson 2.14 references optional `com.google.errorprone.annotations.InlineMe`; javac emitted `[classfile]` warnings and `-Werror` failed the build. The project's compiler lint now excludes `-classfile` while keeping `-Werror` for source warnings.

Commands used (RCON; no keyboard/mouse injection):
- `kill @e[type=!player]`
- `execute as Player195 at Player195 run flymetothemcoo proxy air`
- `ride Player195 dismount`
- `gamemode spectator Player195`
- `tp @e[type=minecraft:happy_ghast,limit=1] ...`
- `summon minecraft:happy_ghast ... {NoAI:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,Baby:1b}`

Screenshot method:
- Win32 `PrintWindow(hwnd, ..., PW_RENDERFULLCONTENT)` on the Minecraft window; works while covered, does not move the user's mouse.

Still open for G3:
- Mesh elements (biplane) and real textures.
- Bone animations / propeller animation / LOD.
- Model orientation and seat/camera alignment.
- GUI `OreModelPreview` PIP.
- Sodium/Iris check.
- Vanilla client screenshot comparison.