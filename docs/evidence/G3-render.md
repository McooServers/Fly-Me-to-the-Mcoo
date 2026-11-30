# G3 render evidence (2026-11-30)

Scope:
- Client replaces renderers for `minecraft:happy_ghast` / `minecraft:minecart`.
- Proxy entities use a synchronized hidden custom name marker; scoreboard tags are server-only.
- Non-proxy entities, and proxies beyond the LOD distance, delegate to vanilla renderers.
- Full BlockBench graph ported from ImmersiveAircraft 26.2: cube, mesh, bone, texture, UV, animation.
- World geometry uses `DeferredRenderBuffer` + 26.2 `SubmitNodeCollector`.
- GUI preview uses HiOre `OreModelPreview` + `FlyMeModelPreviewRenderer`, which creates a custom
  `PictureInPictureRenderState`; no fake entity and no `OreEntityPreview` remain.
- Animation expressions are sampled with `MathParser.org-mXparser` 5.2.1 (ported from IA 26.2).
  Before the physics gate, `variable.engine_rotation` is driven by render time; control surfaces
  stay centred.
- LOD: at 48 blocks the proxy model falls back to the vanilla entity; inside 48 blocks the model
  renders, and `lod0`/`lod1` bones switch when a model provides them.

Evidence:
- `g3-model-preview-bamboo.png` — HiOre `OreModelPreview`, Bamboo Hopper, real `.bbmodel` in PIP.
- `g3-model-preview-biplane.png` — HiOre `OreModelPreview`, Biplane, real `.bbmodel` in PIP.
- `g3-vanilla-proxy-air.png` — vanilla (no FlyMe) client: baby Happy Ghast with red glow.
- `g3-vanilla-proxy-ground.png` — vanilla (no FlyMe) client: minecart with yellow glow.
- `g3-flyme-proxy-model.png` — FlyMe client: bamboo model visible, vanilla ghast not duplicated.
- `g3-sodium-iris-preview.png` — Sodium 0.9.2 + Iris 1.11.4, PIP preview without crash.
- `g3-sodium-iris-world.png` — Sodium + Iris, world model renders.
- `g3-lod-near.png` / `g3-lod-far.png` — 32 blocks shows the model, 52 blocks shows the vanilla ghast.
- `g3-animation-frame1.png` / `g3-animation-frame2.png` — two world frames; pixel diff 262 in the
  model region confirms propeller/control-surface animation.
- `g3-nonowner-before.png` / `g3-nonowner-after.png` — non-owner right-click attempt; see limitation.
- Build: `./gradlew build` → BUILD SUCCESSFUL; core tests 2/2.
- Client logs: `bamboo_hopper.bbmodel (58 objects, 1 textures)`, `biplane.bbmodel (9 objects, 1 textures)`,
  HiOre scene mounted, no reflective-access warning.

Fixes:
1. Scoreboard tags are not client-synced; use hidden custom name marker.
2. Missing `super.extractRenderState` caused `EntityRenderDispatcher` null-renderer crash; fixed.
3. Gson classfile warnings vs `-Werror`; `-Xlint:all,-classfile`.
4. HiOre `SceneSize.LARGE` overflowed at GUI scale 2; use `SceneSize.MEDIUM`.
5. Proxy grew into an adult because `setBaby(true)` was one-shot. Added `ServerTickEvents.END_SERVER_TICK`
   age lock (`setAge(-32768)`, `setBaby(true)`, `setNoAi(true)`); RCON verified `Age=-32768`.
6. Two consecutive spawns left old proxies; added same-owner `discard()` cleanup.
7. Biplane wing texture was rooted in IA's `banner_0` mesh (banner-pattern pipeline); skip `banner_*`
   meshes until banner support exists.
8. PIP texture origin: the widget rect was correct but the model appeared at the texture bottom.
   Overrode `getTranslateY(textureHeight, guiScale)` to `textureHeight / 2`.
9. Sodium 0.9.4-beta.1 breaks Iris 1.11.4; verified with Sodium 0.9.2 + Iris 1.11.4 instead.

Commands:
- RCON: `execute as <player> at <player> run flymetothemcoo proxy air|ground`.
- RCON: `tp <player> x y z <yaw> <pitch>`, `gamemode spectator|creative`.
- Client auto-open: `-Dflymetothemcoo.preview=true`, model switch `-Dflymetothemcoo.preview.model=biplane`.
- Screenshot: Win32 `PrintWindow(PW_RENDERFULLCONTENT)`, no mouse/keyboard focus.

Limitation:
- Non-owner right-click could not be injected with `PostMessage` while the vanilla client window was
  unfocused (Minecraft ignores input without window focus). Owner-only remains enforced server-side by
  `UseEntityCallback` and covered by `ProxyTags` tests; one manual in-focus verification is pending.

Still open:
- Physics-driven `engine_rotation` and control-surface animation (G4).
- Models currently ship without `lod0`/`lod1` bones; the LOD switch is implemented but has no
  per-bone difference until such bones exist.
- First-person camera / driver offset verification (G4).
- Deeper performance measurement of 100 instances / bandwidth (G5).