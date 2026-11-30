# G3 render evidence (2026-11-30)

Scope:
- Client replaces renderers for `minecraft:happy_ghast` / `minecraft:minecart`.
- Proxy entities use a synchronized hidden custom name marker; scoreboard tags are server-only.
- Non-proxy entities delegate to vanilla renderers.
- Full BlockBench graph ported from ImmersiveAircraft 26.2: cube, mesh, bone, texture, UV.
- World geometry uses `DeferredRenderBuffer` + 26.2 `SubmitNodeCollector`.
- GUI preview uses HiOre `OreEntityPreview` PIP + `Fabric26EntityHandle` with a client-side fake entity.
- Bundled models/textures: `bamboo_hopper.bbmodel` + PNG; `biplane.bbmodel` + IA official `textures/entity/biplane.png`.

Evidence:
- `docs/evidence/g3-hiore-preview.png` — HiOre screen, Bamboo Hopper preview, model visible.
- `docs/evidence/g3-bbmodel-far.png` — world scene: proxy model + second proxy model.
- `docs/evidence/g3-bbmodel-fallback.png` — proxy model plus a separately summoned non-proxy baby Happy Ghast; vanilla fallback remains visible.
- `docs/evidence/g3-proxy-baby-single.png` — two consecutive spawn commands, one proxy only; `Age=-32768`.
- `docs/evidence/g3-biplane-texture.png` — biplane texture after copying the official IA 26.2 texture.
- Build: `./gradlew build` → BUILD SUCCESSFUL; core tests 2/2.
- Client logs: `bamboo_hopper.bbmodel (58 objects, 1 textures)`, `biplane.bbmodel (9 objects, 1 textures)`, HiOre scene mounted.

Fixes:
1. Scoreboard tags are not client-synced; use hidden custom name marker.
2. Missing `super.extractRenderState` caused `EntityRenderDispatcher` null-renderer crash; fixed.
3. Gson classfile warnings vs `-Werror`; `-Xlint:all,-classfile`.
4. HiOre `SceneSize.LARGE` overflowed at GUI scale 2; use `SceneSize.MEDIUM`.
5. GUI preview handle: public `Fabric26EntityHandle` + fake entity; no registry content.
6. Preview widget size is set to 160×160 after mount; model target scale 2.5 blocks.
7. Proxy grew into an adult because `setBaby(true)` was one-shot. Added `ServerTickEvents.END_SERVER_TICK` age lock (`setAge(-32768)`, `setBaby(true)`, `setNoAi(true)`); RCON verified `Age=-32768`.
8. Two consecutive spawns left old proxies, causing both the mapped ghast and the model to be visible. Added same-owner `discard()` cleanup before spawn; RCON verified one proxy after two spawns.
9. Biplane wing texture was rooted in IA's `banner_0` mesh: it is a banner surface that needs the banner-pattern pipeline, but our renderer drew it with the model atlas, painting the whole crafting-table texture over the wings. Fixed by skipping `banner_*` meshes until banner support exists; see `g3-biplane-texture.png`.

Commands:
- RCON: `execute as Player195 at Player195 run flymetothemcoo proxy air|ground`, `ride ... dismount`, `gamemode spectator`, `tp ...`.
- Client auto-open: `-Dflymetothemcoo.preview=true`.
- Screenshot: Win32 `PrintWindow(PW_RENDERFULLCONTENT)`, no mouse/keyboard focus.

Still open:
- Animator expressions (mxparser) / propeller animation.
- Distance LOD; currently static.
- Sodium/Iris visual check.
- Vanilla/no-FlyMe client screenshot (a no-FlyMe Fabric test client was built under `.research/vanilla-client`, auto-connect still pending).
- Non-owner live interaction test.
Handoff:
- `HIORE_3D_PREVIEW_REQUIREMENTS.md` contains the generic HiOre 3D preview control/API requirements for transfer to the HiOre repository.