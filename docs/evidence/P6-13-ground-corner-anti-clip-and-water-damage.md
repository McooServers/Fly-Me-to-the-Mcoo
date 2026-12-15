# P6-13 地面夹角防穿模与入水即损（26.48.98+26.2）

> 范围：`GROUND` 地面载具。AIR 飞行载具的浮力、水面阻尼与 `proxy.isInWater()` 路径不变。

## 现象

1. 地面载具倒车抵在方块夹角（90° 墙角、台阶 + 墙角、坑边）处，反复按 `A`/`D` 摆头，车身会一点点挤进方块；持续操作后整车进入方块内部并可在地下“正常行驶”。
2. 地面载具开进水里/水下后只降低抓地力与速度，仍可继续驾驶，违反 `REQUIREMENTS.md` FR-10/FR-14 与 D6 的“入水即损坏”期望。

## 根因

### 夹角穿模

- `GroundPhysicsSolver.step` 在碰撞解析前直接执行 `yaw = yaw + yawRate * dt`，长车身（`body_length` 4.75–5.87）在墙边转向时会先把车头/车尾扫进固体，下一 tick 起点即已重叠。
- `GroundMoveResolver` 对已重叠起点的放行条件是 `targetOverlap <= startOverlap`（只比较阻塞子盒**数量**）。车头嵌入 1 个子盒 0.05 格时，继续推进到 0.35 格仍然只有 1 个子盒重叠（`1 <= 1`），每次按键都能向方块里挤深一点；`escapesOnItsOwn` 的“同数量 + 倒车方向”分支同样会放行背面墙的加深。
- 最小平移推离只检查候选位姿“完全自由”，没有校验从起点到候选的路径，也没有校验候选脚下是否有地板：存在跨薄墙“传送”或把车推入地下空腔的理论路径。
- 车体一旦被写入固体，原版 heightmap 地面采样仍会返回脚下地板/墙顶附近的高度，车辆于是可以在地下继续行驶。

### 入水不损坏

- 原逻辑仅把 `proxy.isInWater()` 作为水阻标志传入求解器，没有任何服务端入水损坏规则。
- GROUND 代理是 `noPhysics + noGravity` 的原版矿车，依赖 `Entity#isInWater()` 的流体更新可能滞后或被跳过，不能作为损坏判定的唯一依据。
- 缺少“真实水方块 + 水面高度”的底盘检测，也没有耐久归零、`ACTIVE_DISABLED`、断动力与一次性反馈链路。

## 修复

### 1. 旋转护栏（`GroundMoveResolver` + `GroundPhysicsSolver`）

- 新增 `GroundMoveResolver.Context`（`previousYaw` + last-known-safe `(x,z,yaw)`），由 `VehicleRuntime` 每载具复用，热路径零分配。
- `guardYaw` 在**任何平移之前**校验本 tick 的目标 `yaw`：
  - 起点足迹完全自由：目标 `yaw` 若碰撞，则在 `[startYaw, targetYaw]` 间做 5 次角度二分，回退到最大安全增量；
  - 起点已重叠（贴墙）：只有目标 `yaw` 的 `escapeDepth` 严格小于起点（或 safe yaw 更浅）才接受，否则保持上一个合法 `yaw`。
- `Result.yaw` 返回实际接受的旋转，`VehicleRuntime` 调用新增的 `GroundPhysicsSolver.setYaw(...)` 写回；被裁剪时 `steeringClipped` 让下一 tick 的 `smoothedSteer *= 0.5`，持续按住 A/D 不会在墙角积累更大的转向量。

### 2. 彻底堵死棘轮（`GroundFootprint.escapeDepth`）

- 新增连续穿透度量：对每个被阻塞子盒，沿 12 个共享逃逸方向（世界四轴 + 四对角 + 车身前后左右）按 `0.03/0.06/0.10/0.16/0.25/0.40/0.60/0.85` 半径阶梯探测，取第一个完全自由的半径作为该子盒的穿透深度，再对所有阻塞子盒求和。
- 已重叠起点只允许：
  - 目标完全自由（`depth == 0`），或
  - 目标深度严格减少至少 `1.0E-3`（更接近自由空间）。
- 删除 `targetOverlap <= startOverlap` 与 `escapesOnItsOwn` 的“同数量倒车放行”；倒车离开前墙、前进离开后墙、侧向离开侧墙仍然可走，因为它们都严格减少穿透。
- 保留“可攀爬台阶过渡”例外：长车身前缘刚进入半砖/台阶侧面、轮子尚未到达顶面的几 tick 内，若目标足迹内存在 `stepHeight` 范围内的抬升且抬升带以上全部自由，则允许继续推进。否则 P6-11/P6-12 的半砖与 0.5→1.0 连续阶梯行为会回归。

### 3. 推离安全（`GroundMoveResolver.findPushOut`）

- 优先沿 last-known-safe 位姿方向探测，然后才是 12 个固定方向与半径阶梯。
- `pushPathClear` 以 0.08 格间距采样起点到候选的直线路径，拒绝“先离开障碍、又进入另一个障碍”的穿墙形候选。
- `hasPushSupport` 用 `surfaceProbe` 校验候选脚下存在不超过 0.5 格落差的地板；落入地下空腔/深坑的候选被拒绝。
- 找不到合法自由位姿时 `frozen = true`：本 tick 的位置、`yaw` 与 `y` 全部保持原位，水平速度归零但**不计碰撞伤害**（玩家是在已占据的夹角里推，不是撞车）；静止路径与移动路径都会同时置 `blockedX/blockedZ`，保证 runtime 一致地收敛速度。
- 低台阶 `lowTop` 二次爬阶尝试失败时，恢复尝试前的 `cursorY/boxMinY/boxMaxY`，避免后续 overlap/二分/逐轴滑墙在虚高 `+stepHeight` 的盒上误判穿过半砖。

### 4. 入水即损（`GroundWaterProbe` + `VehicleRuntime`）

- 新增纯 Java `GroundWaterProbe`：3（横向）× 3（纵向）底盘网格、边缘内缩 30%，要求水面达到脚下 `0.30` 格的浸水阈值；干燥岸边擦到相邻水格不会命中，开进水格/落水/潜入水下立即命中。
- `VehicleRuntime.sampleWaterSurface` 以 `level.getFluidState(pos).is(FluidTags.WATER)` 与 `FluidState#getHeight` 为唯一事实源；雨不是流体方块，永不触发。该路径不依赖 `noPhysics` 矿车的 `isInWater()` 更新时机。
- 入水探测放在 `resolveBlockCollision(...)` **之后**：高速撞河岸/护栏时，solver 的原始投射位置可能落在墙后水格，只有碰撞解析后的权威位姿才代表车辆真实到达的位置，避免岸边撞墙被误判入水。
- `applyWaterDamage`（仅 GROUND、`health > 0`）：
  - `solver.setHealth(0f)`，并 `resolveCollision(..., dampX=0, dampZ=0)` 立即切断水平速度；
  - `instance.setState(InstanceState.ACTIVE_DISABLED)`、`dirty = true`，同 tick 由 `VehicleRuntimeRegistry` 持久化到 `VehicleStore`/`SavedData`；
  - 仅触发一次：驾驶位玩家收到 `flymetothemcoo.hint.water_damage`（zh_cn/en_us + 纯原版中文回退 action-bar）；
  - 原版 `ParticleTypes.SPLASH` + `SMOKE` + `SoundEvents.FIRE_EXTINGUISH`；
  - 结构化日志 `event=physics.water_damage instance=... def=... pos=... healthBefore=...`。
- 管理员 `/fmtm restore` 或原地维修恢复血量后，只要仍在水中，下一 tick 会再次触发（`health > 0` 条件）；已在陆地则 `VehicleInstance.setHealth` 在血量转正时把 `ACTIVE_DISABLED` 自动恢复为 `ACTIVE`（GUI 维修、`/fmtm restore` 与 runtime `syncInstance` 三条路径统一生效，`STORED` 永远不会被自动召唤）；收纳后在陆地重新召唤并维修即可正常使用。
- `ACTIVE_DISABLED`/`health <= 0` 的载具由 `GroundPhysicsSolver.isPowered()` 切断动力；实测持续油门 100 tick 速度保持 0。

## 新增与更新的自动化测试

- `GroundWaterProbeTest`（core，8 个）：干燥陆地、雨天、1 格深水、浅水洼、干燥岸边、水格边缘、旋转长车身、AIR/已损坏触发门。
- `GroundMoveResolverTest`（core，3 个新增）：车身侧面贴墙反复 A/D 120 tick 不得把车头扫入；同一子盒“同数量加深”20 tick 不得推进；无地板候选必须冻结而不是掉入空腔。
- `GroundStepDriveSimulationTest`（core，2 个新增、4 种组合 × 160 tick）：倒车抵 90° 夹角后继续“倒车 + A/D 交替”或“松油门纯 A/D”，每 tick 断言足迹 free、`y` 不下降、不越过墙面；同场景叠加地下空腔，断言车辆始终停留在地上。
- `GroundPhysicsSolverTest`（core，3 个新增）：零耐久满油门 120 tick 速度 0；`inWater` 只减速、不自行扣血；被裁剪的 `yaw` 使下一 tick 转向角收敛。
- `GroundWaterDamageContractTest`（adapter，5 个）：入水即损门仅对活着的 GROUND 生效、AIR 不触发、损坏后无可驾驶动力、水阻本身不扣血、损坏状态为 `ACTIVE_DISABLED`；维修/restore 使血量转正后从 `ACTIVE_DISABLED` 恢复 `ACTIVE` 且 `STORED` 不被自动召唤。
- 既有 P6-11/P6-12 半砖、0.5→1.0 连续阶梯、1.0/2.0 墙、雪片/地毯、45° 滑墙、高速撞墙伤害、轻微嵌入推离测试全部保持通过。

## 性能

`GroundPhysicsBenchmarkTest`（100 个地面求解器 + 四轮地形 + 每 tick 越障/移动解析）：

```text
[p6-1-ground-bench] GroundPhysicsSolver x100 n=200 min=0.087 avg=0.133 p50=0.125 p95=0.191 p99=0.237 max=0.254 ms/tick
[p6-1-ground-bench] per-instance avg=0.0013 ms/tick
```

平均 **0.133 ms/tick**，满足铁律十一的 `< 1.0 ms/tick`。旋转护栏、`escapeDepth`、路径/支撑校验只在 sweep 非空或起点已重叠时执行；开阔平地仍走 Stage 0 sweep 快路径，`Context`/`Result`/`PushOut` 全部复用，无每 tick 分配。

## 构建验证

```text
> Task :docsCheck
docsCheck OK (version=26.48.98+26.2, active_docs=6)
> Task :flymetothemcoo-adapter-262:verifyReleaseJar
verifyReleaseJar OK: flymetothemcoo-26.48.98+26.2-standalone.jar (28 required entries, no HiOre/models/retired probes)
> Task :flymetothemcoo-api:verifyApiJar
verifyApiJar OK: flymetothemcoo-api-26.48.98+26.2.jar (42868 bytes, pure Java, licenses bundled)
BUILD SUCCESSFUL
```

全模块单元测试强制重跑（`gradlew test --rerun-tasks --offline`）：**757 tests / 0 failures / 0 errors / 0 skipped**。`gradlew test docsCheck build --offline` 完整通过。

## 备注：MC 26.2 的 `noPhysics` 代理

GROUND 代理为原生 `minecraft:minecart` + `noPhysics = true` + `noGravity = true`。这类实体的流体状态更新可能因跳过原版移动/流体步进而滞后，因此本批次以服务端 `ServerLevel#getFluidState` 的真实水方块为权威来源，`proxy.isInWater()` 仅保留为求解器水阻的辅助输入，不再承担“入水损坏”的判定。