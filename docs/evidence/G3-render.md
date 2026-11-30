# G3 render evidence (2026-11-30)

Scope:
- Client replaces the renderers for `minecraft:happy_ghast` / `minecraft:minecart`.
- Proxy entities identified by a synchronized, hidden custom name `flymetothemcoo:proxy` (scoreboard tags are server-only).
- Non-proxy entities delegate to the vanilla renderer, so unrelated HappyGhasts/Minecarts remain visible.
- Full BlockBench graph ported from ImmersiveAircraft 26.2: cubes, meshes, bones, textures, UVs.
- World geometry uses `DeferredRenderBuffer` + 26.2 `SubmitNodeCollector`; GUI uses HiOre `OreEntityPreview` PIP.
- Bundled resources: `bamboo_hopper.bbmodel` + PNG texture; `biplane.bbmodel` + decoded embedded PNG texture.
- HiOre preview screen is a declarative `SceneBuilder` with a `tabView`; it uses `Fabric26EntityHandle` and the same proxy renderer.

Evidence:
- `docs/evidence/g3-hiore-preview.png` — HiOre preview screen: two tabs, Bamboo Hopper model visible in the preview well.
- `docs/evidence/g3-bbmodel-render.png` — world proxy with the Bamboo Hopper model.
- `docs/evidence/g3-bbmodel-fallback.png` — proxy model + separately summoned non-proxy baby Happy Ghast, showing vanilla fallback.
- `docs/evidence/g3-placeholder.png` — earlier placeholder slice.
- Build: `./gradlew build` → BUILD SUCCESSFUL; core tests 2/2.
- Client log: `Loaded .bbmodel ...bamboo_hopper.bbmodel (58 objects, 1 textures)`, `...biplane.bbmodel (9 objects, 1 textures)`; HiOre scene mounted on `VehiclePreviewScreen`.

Key findings/fixes:
1. Scoreboard tags are not synchronized to the client; switched to hidden custom name marker.
2. Missing `super.extractRenderState` left `entityType` unset and crashed `EntityRenderDispatcher.submit` with a null renderer; fixed by calling super first.
3. Gson 2.14 classfile warnings vs `-Werror`; compiler lint excludes `-classfile` but keeps `-Werror` for source.
4. HiOre `SceneSize.LARGE` at GUI scale 2 overflowed the screen; use `SceneSize.MEDIUM` + `tabView`.
5. `OreEntityPreview` needed a handle; `Fabric26EntityHandle` + a client-side fake HappyGhast/Minecart drives the same renderer without custom registry content.

Commands used (RCON + PrintWindow; no keyboard/mouse injection):
- `kill @e[type=!player]`
- `execute as Player195 at Player195 run flymetothemcoo proxy air|ground`
- `ride Player195 dismount`
- `gamemode spectator Player195`
- `tp ...`
- client auto-open: `-Dflymetothemcoo.preview=true`

Still open:
- Animator expressions (mxparser) and propeller animation.
- LOD selection by distance; currently static model only.
- Sodium/Iris visual check.
- Dedicated vanilla-client screenshot comparison (Fabric Loader/no-FlyMe client).
- Non-owner live interaction test.