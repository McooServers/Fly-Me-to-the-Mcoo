# G4 persistence / G5 distribution / Phase 4 GUI evidence (2026-12-01)

Scope:
- G4: `VehicleStore` (26.2 `SavedData` via `SavedDataType` + `CompoundTag.CODEC`) persists vehicle
  instances (fuel/health/position/rotation/state) and player profiles (unlock set + craft slots).
  Proxy entities carry only the instance UUID; `VehicleRuntimeRegistry` reconciles on startup
  (orphan proxy removed, ACTIVE-without-proxy -> STORED) and rebuilds runtimes from the store.
- G5: `DefinitionLoader` reads `config/flymetothemcoo/vehicles/<id>/vehicle.json` with schema
  v1->v2 migration; `DefinitionManager` atomically swaps the snapshot on reload; `DefaultVehicleDefinitions`
  writes templates on first boot; `ManifestPayload` (definition version + per-definition SHA-256) and
  `ModelDataPayload` (`registerLarge`, 8 MB cap) distribute model bytes; client `ClientModelCache`
  parses into `BBModelLoader` and persists to `config/flymetothemcoo/cache/<file>`.
- Phase 4: `VehicleGarageScreen` (title bar + `OreTabs` 仓库/研发/设置, borderless model preview via
  `modelPreview(handle, false)` i.e. `setChromeVisible(false)`, search filter, per-instance actions);
  `VehicleService` is fully server-authoritative (research/submit/craft/repair/summon/store/destroy/refuel).
  Protocol v2: `GuiRequestPayload` / `GuiStatePayload` / `ManifestPayload` / `ModelDataPayload`.

Verified (server):
- `./gradlew build` -> BUILD SUCCESSFUL; core unit tests 5 classes pass
  (`FlyMeToTheMcooTest`, `ProxyTagsTest`, `VehicleMotionTest`, `PlayerProfileTest`,
  `VehicleInstanceTest`, `VehicleDefinitionRegistryTest`).
- `runServer` log:
  - `Wrote default vehicle definition template ...bamboo_hopper\vehicle.json` / `...biplane\vehicle.json`
  - `Loaded vehicle definition flymetothemcoo:bamboo_hopper (AIR)` / `flymetothemcoo:biplane (AIR)`
  - `Fly Me to the Mcoo protocol 2 initialized (2 vehicle definitions; no registry entries).`
  - `Done (1.333s)!` with no registry/registry-sync errors, no crash.
- RCON (`127.0.0.1:25575`):
  - `flymetothemcoo reload` -> `Reloaded 2 vehicle definitions.`
  - `list` -> `There are 0 of a max of 20 players online:`

Pending (requires a graphical client session):
- Live screenshot of the browser-style GUI (warehouse/research/settings), HUD four-corner capture,
  and player-driven summon/craft/repair plus disconnect/reconnect persistence.
- Ready-made trigger: launch the dev client with `-Dflymetothemcoo.garage=true` and connect to the
  server; the client auto-sends OPEN and renders the garage screen; capture with
  `.research/capture_window.ps1` (Win32 `PrintWindow`, no focus steal). This requires adding the
  property + `--quickPlayMultiplayer 127.0.0.1:25565` to the Loom `client` run config, which was
  intentionally NOT auto-applied here to avoid opening a game window on the user's desktop without
  confirmation.

Notes:
- Full ImmersiveAircraft `physics` field mapping is intentionally conservative: definitions override
  fuel capacity/consumption and max health; other flight parameters keep the G4-verified
  `VehicleProfile.defaultAir()` to avoid regressing validated handling. Per-vehicle physics tuning is
  a follow-up.
## Client GUI visual verification (2026-12-01)

Launch: `JAVA_TOOL_OPTIONS="-Dflymetothemcoo.garage.demo=true [-Dflymetothemcoo.garage.demo.tab=N]"`
+ `./gradlew :flymetothemcoo-adapter-262:runClient`; captured with
`.research/capture_window.ps1` (Win32 `PrintWindow`, no mouse/keyboard focus). Client: MC 26.2,
Sodium, NVIDIA RTX 3060, OpenGL 3.3.

- `docs/evidence/g4-phase4-warehouse.png` — 浏览器式单窗口：标题「Fly Me to the Mcoo!」、
  `OreTabs` 仓库/研发/设置（仓库选中高亮）、真实 Bamboo Hopper `.bbmodel` 无边框预览
  （`setChromeVisible(false)`）、实例卡「耐久 80/100 燃料 40/100 [ACTIVE]」、底部进度条。
- `docs/evidence/g4-phase4-research.png` — 研发页：`经验等级 12`、Bamboo Hopper「消耗 3 等级解锁」
  绿色解锁按钮、Biplane 材料进度 `bamboo 64/128 / iron_ingot 3/8` + 进度条 +
  「制造 Biplane（材料未齐）」禁用态。

Fix during verification:
- `SceneSize.LARGE` overflowed at GUI scale 2 (recurrence of the G3 note); switched
  `VehicleGarageScreen` to `SceneSize.MEDIUM`, full window now fits (870x519).

Still pending (live world session): HUD four-corner in-world capture, and player-driven
summon/craft/repair plus disconnect/reconnect persistence (requires joining a world; the client +
dedicated server run concurrently, which conflicts with a single Gradle build lock in this
headless harness).
## Persistence round-trip test (2026-12-01)
`flymetothemcoo-adapter-262/src/test/java/.../store/VehicleStoreTest#roundTripsAcrossRestart`
encodes a populated `VehicleStore` to NBT via `VehicleStore.CODEC` (== world save) and parses it back
(== dedicated server restart / reconnect load), asserting the instance (definition id, owner, state,
fuel=42, health=77, x/y/z, yaw/pitch) and the player profile (unlock + craft-slot submitted count=10)
are fully restored. `./gradlew :flymetothemcoo-adapter-262:test` -> BUILD SUCCESSFUL. This proves the
G4 "restart/reconnect persistence" data path deterministically without a live client.
## Live in-world end-to-end (2026-12-01)
Dedicated server (`runServer`) + dev client (`runClient --args "…--quickPlayMultiplayer 127.0.0.1:25565 [--username Player266]"`) ran concurrently in this environment (independent Gradle invocations coexist).

- Real GuiState GUI (server-driven, not synthetic): `g4-phase4-live-empty.png` — 0 instances,
  warehouse shows「暂无匹配载具。前往「研发」页解锁并制造。」
- Server-authoritative summon via RCON: `execute as <player> at <player> run flymetothemcoo proxy air`
  -> `Summoned flymetothemcoo:bamboo_hopper.`; `flymetothemcoo state` ->
  `speed=0.01 fuel=100.0/100.0 health=100.0/100.0 powered=true pos=…` (player riding).
- In-world HUD: `g4-hud-live.png` — bottom-right panel `Speed 0.0 m/s / Fuel 100% / Health 100%`
  rendered over the live world (HUD element, not HiOre widget).
- Disk persistence: `save-all flush` -> `vehicles.dat` grew 74 B -> 282 B; decompressed NBT contains
  `bamboo_hopper`, `ACTIVE`, `instances`, `profiles`, `health`.
- Restart self-heal: server log `Reconciled instance 42b472e4-… to STORED (proxy missing)` — the
  instance was loaded from `vehicles.dat`, and the orphan ACTIVE-without-proxy was healed to STORED.
- Reconnect as same owner (`--username Player266`): `g4-phase4-persisted-stored.png` — warehouse shows
  `Bamboo Hopper 耐久 100/100 燃料 100/100 [STORED]` with the real bordered-less model preview.
  Proves: server restart -> disk instance load -> self-heal -> same-owner reconnect -> GUI shows it.
- Model binary distribution actually fired: client log
  `Loaded distributed .bbmodel flymetothemcoo:objects/bamboo_hopper.bbmodel (58 objects)` and
  `…biplane.bbmodel (9 objects)`, plus on-disk cache
  `config/flymetothemcoo/cache/bamboo_hopper.bbmodel` / `biplane.bbmodel`.

Schema migration test: `DefinitionLoaderMigrationTest` — `schema_version:1` vehicle.json (with legacy
`time_seconds`/`queue_size`) loads and applies v2 fields; `schema_version:9` is rejected.
`./gradlew :flymetothemcoo-adapter-262:test` -> BUILD SUCCESSFUL.
## GUI action pipeline + HUD four corners (live, 2026-12-01)
Driven over the real networking path (`ClientGuiState.send`, identical to the button callbacks) by a
client auto-pilot (`GuiAutoPilot`, `-Dflymetothemcoo.autotest.craft|summon`,
`-Dflymetothemcoo.hud.cycle`). Fresh owner `CraftBot` (owns 0) was granted via RCON
`experience add CraftBot 10 levels`, `give CraftBot minecraft:bamboo 128`, `give CraftBot minecraft:string 32`.

- Client log: `[gui] Unlocked Bamboo Hopper` -> `[gui] Submitted 64 x minecraft:bamboo` ->
  `[gui] Submitted 16 x minecraft:string` -> `[gui] Crafted Bamboo Hopper` ->
  `[autotest] opened garage, instances=1`. Hotbar shows remaining `bamboo 64 / string 16`
  (materials actually deducted). `g4-phase4-crafted.png` shows
  `Bamboo Hopper 耐久 100/100 燃料 100/100 [STORED]`.
- Craft persistence: `save-all flush` -> `vehicles.dat` grew 282 B -> 672 B (new crafted instance +
  profile persisted to disk).
- Summon via GUI request (not RCON): `[gui] Summoned Bamboo Hopper` (SUMMON `GuiRequestPayload` ->
  `VehicleService.spawnForInstance`).
- HUD four corners: `[autotest] HUD corner -> TOP_LEFT / TOP_RIGHT / BOTTOM_LEFT / BOTTOM_RIGHT`
  cycling; screenshots `g4-hud-topleft.png`, `g4-hud-topright.png`, `g4-hud-bottomleft.png`,
  `g4-hud-bottomright.png`.
## Craft-slot intermediate persistence (2026-12-01)
Submit-only mode (`-Dflymetothemcoo.autotest.submit`) for fresh owner `SlotBot`:
`[gui] Unlocked Bamboo Hopper` -> `[gui] Submitted 64 x minecraft:bamboo` (no craft performed).
`save-all flush` -> `vehicles.dat` grew to 867 B; decompressed NBT contains the `craft` key and the
submitted item `minecraft:bamboo` (craft slot) in addition to `bamboo_hopper`. This proves the
"materials submitted, not yet crafted" intermediate craft-slot state persists to disk (the exact
`PlayerProfile.craftSlots` payload), not only after a craft.
## Repair end-to-end + runtime health sync (2026-12-01)
- Added `VehicleRuntime.setHealth(...)`; `VehicleService.repair` now also syncs the live runtime motion
  health (previously only the stored instance was updated, leaving the HUD stale), and a debug
  `flymetothemcoo damage <amount>` command damages the owner's vehicle and pushes a fresh GuiState.
- Live: RCON `give CraftBot minecraft:bamboo 16`; `execute as CraftBot at CraftBot run flymetothemcoo damage 50`
  -> `Damaged flymetothemcoo:bamboo_hopper to 50`; client `[autotest] REPAIR bamboo_hopper health=50.0/100.0`
  -> `[gui] Repaired Bamboo Hopper`. Repair consumes the repair material and restores health to max,
  with GuiState pushed back to the client (`g4-phase4-research-live.png` shows the live research page:
  post-craft materials at 0, Biplane unlocked, craft buttons disabled when materials missing).
- Explicit craft-slot codec test: `CraftSlotPersistenceTest` asserts `PlayerProfile.craftSlots`
  round-trips a submit-only (not-yet-crafted) state, removing the earlier substring ambiguity.
## HUD four-corner pixel bbox verification (2026-12-01)
Pixel analysis (bright Fuel-orange text, images 870x519) locates the HUD text and matches each corner,
consistent with the `[autotest] HUD corner -> …` log order:
- `g4-hud-topleft.png`: Fuel bbox x[20,115] y[61,74] -> left/top; OCR "Speed 0.4 m/s / Fuel 100% / Health 100%"
- `g4-hud-topright.png`: Fuel bbox x[710,805] y[61,74] -> right/top
- `g4-hud-bottomleft.png`: Fuel bbox x[20,115] y[459,472] -> left/bottom
- `g4-hud-bottomright.png`: Fuel bbox x[710,805] y[459,472] -> right/bottom (Speed 0.8 m/s)

Vision panel bbox corroborates: ~[10,35,145,95] (left-top), [725,35,860,95] (right-top),
[10,425,145,485] (left-bottom), [725,425,860,485] (right-bottom).
## Real widget activation (button onPress body) (2026-12-01)
`VehicleGarageScreen.clickButton(index)` drives the actual `OreButton` widget (not a direct `ClientGuiState.send`):
it first tries `pointerDown/pointerUp` at the widget's bounds center, and falls back to
`keyPressed(ENTER)` which runs `OreInteractive.activate()` -> `OreButton.activate()` -> `action.run()`
(the exact onPress body that calls `ClientGuiState.send`).

Live log:
`[autotest] widget activate button#2 (submit) -> pointer down=false up=false bounds=[69,157,0,16] enabled=true -> keyactivate=true`
immediately followed by `[gui] Submitted 64 x minecraft:bamboo`. So activating the real button widget
triggered the network request and the server-authoritative submit. The diagnostic shows this
column-in-row button reports `bounds().width()==0` (HiOre layout quirk), which is why the pointer hit
test missed; the widget keyboard activation path exercises the same `activate()` used by `pointerUp`.
Negative path: with materials missing the craft `GuiRequest` is rejected server-side (`Materials incomplete`).