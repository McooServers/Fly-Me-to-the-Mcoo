# T3 验证证据：IA 26.2 物理 / 动画 / 相机移植与统一代理碰撞箱双端实机验证（2026-12-09）

## 1. 测试环境

- **游戏与平台**：Minecraft Java Edition **26.2**，Fabric Loader **0.19.3**，Fabric API **0.161.0+26.2**，Java **25**
- **客户端渲染组合**：Sodium **0.9.2** + Iris **1.11.4**（NVIDIA GeForce RTX 3060 / OpenGL 3.3.0）
- **基线版本**：`26.11.5+26.2`（`gradle.properties`）
- **测试端配置**：
  - 专用服务端：`:flymetothemcoo-adapter-262:runServer`（`127.0.0.1:25565`，RCON `127.0.0.1:25575`）
  - 装 mod 客户端：`T3Pilot`（`:flymetothemcoo-adapter-262:runClient`，启用 `-Dflymetothemcoo.t3probe=true` 与 GPU `Screenshot.takeScreenshot` 抓帧）
  - 未装 mod 原版客户端：`T3Vanilla`（官方 Mojang 26.2 `minecraft-client.jar` + 89 个原版依赖 jar，**零 Fabric Loader / 零 Mixin / 零 FlyMe**）

---

## 2. 单元测试与构建验证

运行 `./gradlew check --console=plain` 全绿通过（`-Xlint:all,-classfile -Werror` 零警告）：

- `:docsCheck`：`docsCheck OK (version=26.11.5+26.2, active_docs=6)`
- `:flymetothemcoo-core:test`：
  - `VehicleSimulationTest`（4/4 通过）：
    - `fullFlightLifecycleTakeoffCeilingGlideAndLanding`：地面起滑 → 加速离地（`!onGround`, `speed > 5 m/s`, `engineRotation` 推进, 消耗燃料）→ 爬升触及 `maxAltitudeY = 80.0` 严格不越界 → `fuel = 0` 断油无动力滑翔降落回地面（`onGround == true`, `y == groundY`）。
    - `steerProducesYawAndRollAndPressingInterpolatedFeedback`：验证 `yaw`、`roll` 与 `pressingInterpolatedX/Z` 响应。
    - `unifiedHitboxComputesFromDescriptorsAndClamps`：验证显式 `hitbox`、多 `BoundingBoxDescriptor` 包络计算（`[0.5, 4.0]` 钳位）与默认回退。
    - `vehiclePropertiesMergesOverridesOverIaDefaults`：验证 IA `bambooHopperDefaults` / `biplaneDefaults` 与覆盖合并。
  - 其余核心测试（`FlyMeToTheMcooTest`、`PlayerProfileTest`、`ProxyTagsTest`、`VehicleDefinitionRegistryTest`、`VehicleInstanceTest`）全部通过。
- `:flymetothemcoo-adapter-262:test`：
  - `DefinitionLoaderMigrationTest#loadsIaPropertiesHitboxSeatCameraAndMaxAltitude` 验证从 `vehicle.json` 解析 IA `properties`/`physics`、`hitbox`/`bounding_boxes`、`seats`（含 `cameraOffsetX/Y/Z`）、`camera.third_person_distance` 与 `limits.max_altitude_y`。

---

## 3. 统一代理碰撞箱与双端实测结论

### 3.1 实机统一碰撞箱接口与 RCON 验证

已通过 `ProxyEntityAdapter`（统一抽象 `AIR` / `HappyGhast` 与 `GROUND` / `Minecart`）+ `EntityDimensionsMixin` + `LivingEntityDimensionsMixin` 覆写代理实体尺寸与 `blocksBuilding = true`：

- **GROUND 代理（`minecraft:minecart`，`debug_ground` 配置 `1.80 × 1.00`）**：
  ```text
  > flymetothemcoo proxy ground
  Summoned flymetothemcoo:debug_ground (hitbox=1.80x1.00, aabb=1.80x1.00x1.80).
  > flymetothemcoo testplace 0 0 0 -> BLOCKED | aabb=[-19.40..-17.60, 64.00..65.00, -69.40..-67.60] size=(1.80 x 1.00 x 1.80)
  > flymetothemcoo testplace 1 0 0 -> BLOCKED | aabb=[-19.40..-17.60, 63.96..64.96, -69.40..-67.60] size=(1.80 x 1.00 x 1.80)
  > flymetothemcoo testplace 2 0 0 -> ALLOWED | aabb=[-19.40..-17.60, 63.96..64.96, -69.40..-67.60] size=(1.80 x 1.00 x 1.80)
  ```
- **AIR 代理（幼年 `minecraft:happy_ghast`，`bamboo_hopper` 配置 `3.00 × 1.50`）**：
  ```text
  > flymetothemcoo proxy air
  Summoned flymetothemcoo:bamboo_hopper (hitbox=3.00x1.50, aabb=3.00x1.50x3.00).
  > flymetothemcoo testplace 0 0 0 -> BLOCKED | aabb=[-19.99..-16.99, 63.96..65.46, -67.95..-64.95] size=(3.00 x 1.50 x 3.00) scale=1.000
  > flymetothemcoo testplace 1 0 0 -> BLOCKED | size=(3.00 x 1.50 x 3.00) scale=1.000
  > flymetothemcoo testplace 2 0 0 -> BLOCKED | size=(3.00 x 1.50 x 3.00) scale=1.000
  > flymetothemcoo testplace 3 0 0 -> ALLOWED | aabb=[-19.98..-16.98, 63.00..64.50, -67.93..-64.93] size=(3.00 x 1.50 x 3.00) scale=1.000
  ```
- **装 mod 客户端同步**：`ProxyConfigPayload`（经 `ServerPlayNetworking.canSend` 隔离）将 `hitboxWidth/Height` 同步到客户端 `ClientProxyStateRegistry` 并调用 `refreshDimensions()`，在 `t3-mouseflight.png`（`F3+B`）中可见白色实体命中盒精确显示为 `3.00 × 1.50 × 3.00`。

### 3.2 原版 26.2 客户端 `Attributes.SCALE` 实测与明确工程结论

1. **原版字节码硬限制已核实**：检查 MC 26.2 `HappyGhast.sanitizeScale(float)` 字节码证实其实现为 `return Math.min(scale, 1.0f);`。幼年快乐恶魂基础碰撞箱为 `0.95 × 0.95`（`Age = -30988`），实测服务端写入 `minecraft:scale` 后：`attributes: [{id: "minecraft:movement_speed", base: 0.05d}, {id: "minecraft:scale", base: 1.0d}]`——原版客户端最高仅接受 `scale = 1.0`（可缩小、无法放大超过 `0.95 × 0.95`）。
2. **原版客户端放方块安全边界实测结论**：
   - 未装 mod 原版客户端 `T3Vanilla` 视角下，幼年快乐恶魂自身客户端命中盒仍为 `0.95 × 0.95`；
   - 当原版玩家在载具 `3.00 × 1.50` 范围内但 `0.95` 核心外侧（如偏移 `(1, 0, 0)`）尝试放置方块时，服务端 `Level.isUnobstructed(...)`（`testplace 1 0 0 -> BLOCKED`）会**权威拦截放置请求并下发原版方块回滚包**，**不会把载具卡进方块或触发窒息掉血**；
   - **Phase 3 工程决策依据**：若未来平台期要求原版客户端自身客户端预测也与超大载具碰撞箱 1:1 对齐（不发生瞬间放块回弹），可选方案是在载具包 `hitbox > 0.95` 时对**原版代理外观**使用成年 `HappyGhast`（基础 `4.0 × 4.0`）配合 `Attributes.SCALE = clamp(width / 4.0, 0.24, 1.0)`（需权衡原版玩家视觉体积变大），而服务端与装 mod 客户端均由 `LivingEntityDimensionsMixin` 保持精确 `w × h`；对当前 PoC 与小型载具，保持幼年快乐恶魂 + 服务端统一 AABB 权威拦截已可完全杜绝卡方块问题。

---

## 4. IA 26.2 侧挂物理、绝对 Y 限高与 mXparser 动画变量实测

### 4.1 完整飞行闭环实机日志（`bamboo_hopper`，`maxy = 78.0`）

| 阶段 | 时间 | 实测状态（RCON `flymetothemcoo state` + 客户端 `[t3probe]`） |
| :--- | :--- | :--- |
| 地面待机 | `22:07:45` | `speed=0.00 fuel=100.0/100.0 powered=true pos=-18.48,63.00,-66.43 rot=(yaw=-3.8,pitch=-1.0,roll=0.0) engine=0.00 onGround=true maxY=256.0 bb=3.00x1.50x3.00` |
| 设置绝对限高 | `22:07:51` | `flymetothemcoo maxy 78` → `Set maxAltitudeY=78.00 for flymetothemcoo:bamboo_hopper.` |
| 施加起飞+转向+抬头输入 | `22:08:09` | `flymetothemcoo drive 1.0 0.8 -0.25 220` |
| 起滑加速与动画激活 | `22:08:10` | `STAGE4_ACTIVE_ANIMATION engRot=2.43 press=(0.33,0.67,-0.10) att=(yaw=-17.17,pitch=-1.00,roll=0.00)` |
| 离地盘旋爬升 | `22:08:16` | `att=(yaw=-230.05,pitch=-27.03,roll=-18.76) engRot=118.06 press=(0.62,1.00,-0.20)` |
| 高空巡航与 Y 轴限高生效 | `22:08:22` | `speed=11.88 fuel=66.4/100.0 powered=true pos=-26.75,77.78,-34.08 rot=(yaw=-4.8,pitch=-27.2,roll=0.6) engine=1.00 onGround=false maxY=78.0` |
| 截断燃料（滑翔起始） | `22:08:29` | `flymetothemcoo fuel set 0` → `speed=12.03 fuel=0.0/100.0 powered=false pos=-22.12,77.99,29.36 rot=(yaw=-3.8,pitch=-26.6,roll=0.0) onGround=false maxY=78.0` |
| 无动力滑翔降落 | `22:08:38` | `speed=0.00 fuel=0.0/100.0 powered=false pos=-19.22,68.00,74.75 rot=(yaw=-3.8,pitch=-1.0,roll=-0.0) engine=0.00 onGround=true` |
| 下机视角恢复 | `22:08:49` | `ride T3Pilot dismount` → `STAGE5_DISMOUNTED cameraType=FIRST_PERSON camPos=(-19.22,69.67,74.75) camRot=(-3.77,-26.78) mouseFlight=false` |

### 4.2 物理变量驱动动画对比（`t3-anim-idle.png` vs `t3-anim-active.png`）

- 待机帧（`t3-anim-idle.png`）：`engRot=0.00`，`press=(0.00, 0.00, 0.00)`
- 飞行帧（`t3-anim-active.png`）：`engRot=2.43`（后续持续增至 `404.41`），`press=(0.33, 0.67, -0.10)`（随后增至 `(0.63, 1.00, -0.20)`），`roll` 倾斜至 `-18.77°`、`pitch` 抬升至 `-52.85°`
- PNG 像素通道差异（`854×480`）：`145,487 / 1,640,160` 字节变化（**8.87%**），证实 `BBAnimationVariables`（`engine_rotation` + `pressing_interpolated_x/y/z`）驱动的螺旋桨旋转与舵面偏转已实时反映到世界模型。

---

## 5. 相机、驾驶位与 `MouseFlight` 截图索引

- `docs/evidence/t3-cam-first-person.png` — 第一人称驾驶位与自定义相机偏移（`seat=(0, 0.625, 0.9375)`, `camOffset=(0, 0.25, 0.35)`，`camDist=1.91`），视野正对座舱玻璃与前方地形，无模型穿模遮挡。
- `docs/evidence/t3-cam-third-person.png` — 第三人称自定义距（`third_person_distance=6.0`，`camDist=5.71`），完整收纳 1:1 比例 Bamboo Hopper 翼展与尾翼。
- `docs/evidence/t3-mouseflight.png` — `MouseFlight` 开启状态（`mouseFlight=true`）：准星按 `CROSSHAIR_HEIGHT=0.33` 上移，机头方向绿色准心框投影与 `F3+B` 白色 `3.00×1.50×3.00` 统一碰撞箱同屏可见。
- `docs/evidence/t3-anim-idle.png` / `docs/evidence/t3-anim-active.png` — 待机与主动驱动飞行帧动画/姿态对比（像素差异 **8.87%**）。
- `docs/evidence/t3-cam-dismounted.png` — 下机后自动恢复 `FIRST_PERSON`、`mouseFlight=false` 且关闭 `ENTITY_HITBOXES`，无视角/滚转残留。

---

## 6. 未装 Mod 原版 26.2 客户端兼容性与零 Registry 污染证明

1. 服务端启动日志确认：
   - `Fly Me to the Mcoo protocol 2 initialized (2 vehicle definitions; no registry entries).`
   - 未注册任何 `EntityType` / `Item` / `Block` / `ParticleType` / `SoundEvent` / `MenuType`。
2. 原版 Mojang 26.2 客户端 `T3Vanilla`（`Reloading ResourceManager: vanilla`，无 Fabric/Mixin/FlyMe）连接同一服务端：
   - 服务端日志：`T3Vanilla[/127.0.0.1:5918] logged in with entity id 1357 ... T3Vanilla joined the game`
   - 服务端 `ServerPlayNetworking.canSend` 自动屏蔽全部自定义 payload（`HudPayload` / `ProxyConfigPayload` / `ProxyTelemetryPayload` / `GuiStatePayload` / `ManifestPayload` / `ModelDataPayload`）。
   - `T3Vanilla` 附近实测 `flymetothemcoo proxy air` → 服务端仍以 `3.00 × 1.50 × 3.00` 统一碰撞箱拦截 `(1, 0, 0)` 方块放置（`BLOCKED`），`T3Vanilla` 全程零报错、零掉线。
