# R-03 性能修复证据：26.44.86+26.2 100 实例 tick 回归（2026-12-14）

> 对应 `AGENTS.md` 铁律十一（性能预算）与[健康度审计](health-audit-2026-12-14.md) R-03。
> 修复前基线保留在 [R03 性能复测（26.44.85）](R03-perf-recheck-26.44.85.md)，本文件记录修复方案与同机同口径复测结果。
> 所有数据来自本机真实 Fabric 26.2 专用服、真实 100 实例 tick 与 JFR 采样，不使用估算值。

## 0. 结论摘要

- **R-03 已修复**：`26.44.86+26.2` 在 50 AIR + 50 GROUND 与 100 全 AIR 两个场景、各连续两轮正式采样中，100 实例 FlyMe tick Avg 全部 **< 1.0 ms/tick**。
- 50/50 两轮 Avg **0.890 / 0.679 ms/tick**（修复前 2.780 / 2.651），`physics` 7.327 / 5.704 µs（修复前 14.860 / 13.219），`entityWrite` 0.670 / 0.461 µs（修复前 11.296 / 11.535）。
- 100 AIR 两轮 Avg **0.966 / 0.602 ms/tick**（修复前 3.184 / 3.576），`physics` 7.996 / 4.884 µs（修复前 22.620 / 25.618），`entityWrite` 0.815 / 0.555 µs（修复前 7.909 / 8.770）。
- 同机历史对照 26.20.7 为 0.960–1.008 ms/tick；修复后的 50/50 已低于该对照，100 AIR 与之相当或更好。
- JFR：Server thread 的 `resolveBlockCollision` 命中由 25 降至 4–5，`BlockCollisions` 相关帧由 20+（全文件 36 行）降至 5，`VehicleStoreManager.get`、`applyPose`、`sampleTerrainHeight` 在最终 JFR 中不再出现在 Server thread 热点栈。
- 碰撞语义零回归：批量 AABB 优化前后，30,000 vehicle-tick 的 `clear=3389 / overlap=0 / blocked=18211 / noMove=8400`（50/50）与 `clear=9890 / overlap=2706 / blocked=17404 / noMove=0`（100 AIR）逐项完全一致；X/Y/Z 阻挡计数（50/50：5121/17819/2414；100 AIR：8448/16384/4349）也完全一致。

## 1. 环境与产物

| 项 | 值 |
| :--- | :--- |
| CPU / 内存 / OS | 12th Gen Intel(R) Core(TM) i5-12490F（6 物理核 / 12 逻辑核）/ 15.82 GB / Windows 11 专业工作站版 10.0.26300 |
| Java | Azul Zulu OpenJDK **25.0.4** |
| 游戏 / Loader / Fabric API | Minecraft **26.2** / Fabric Loader **0.19.3** / Fabric API **0.161.0+26.2** |
| 项目版本 | **`26.44.86+26.2`**（`gradle.properties`） |
| 实测产物（批量碰撞优化版） | `flymetothemcoo-26.44.86+26.2-standalone.jar` / 1,688,286 B / `2276ceb01ccf4746dc6d395f946c4d932e2bb8ddc05ada2444a0ee72218fa64b` |
| 最终交付产物（含非有限值防御判断） | 1,688,355 B / `298cf57ce5657707218cdf54e052a30a07b568839508e1372ad1803305a0e0f5`；最终 jar 冒烟 50/50 Avg **0.656**、100 AIR Avg **0.882**，碰撞/轴计数与两轮正式数据逐项一致 |
| 发布审计 | `verifyReleaseJar OK: flymetothemcoo-26.44.86+26.2-standalone.jar (28 required entries, no HiOre/models/retired probes)` |
| 服务端运行目录 | `build/r03-bench/server/`（官方 26.2 server jar + libraries + Fabric Server Launcher + Fabric API + standalone jar；无 HiOre） |
| 服务端 JVM | `-Xmx3G -Dflymetothemcoo.devHooks=true`，进程优先级 **High** |
| 端口 / 世界 | `127.0.0.1:25569` / RCON `127.0.0.1:25579`；固定种子 `4242`，`pause-when-empty-seconds=0`，`max-tick-time=-1` |
| 协议 / 定义 schema | 协议 **v4** / 载具定义 schema **v3**（包 `pack_format=1`） |

### 1.1 场景

| 场景 | 服务端 `packs/` | 实例配比 |
| :--- | :--- | :--- |
| 50 AIR + 50 GROUND | `双翼机.zip`（`example_biplane:biplane`，AIR） + `地面小车.zip`（`example_ground:ground_cart`，GROUND） | 50/50 |
| 100 全 AIR | 移除 GROUND 后 `reload`，仅 `双翼机.zip` | 100 个 AIR（`happy_ghast` 代理） |

## 2. 修复方案

### 2.1 `resolveBlockCollision`：Stage 0 无方块快筛 + 一次收集 + 分轴 AABB

文件：`flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleRuntime.java`、
`flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/SweptBlockCollision.java`

1. **Stage 0（O(1) 扫掠快筛）**：用 `bodyBox(prev)` 与 `bodyBox(next)` 的原始 `double` 外包盒，不构造 `AABB`。遍历扫掠盒覆盖的区块列：
   - `level.getChunkSource().getChunkNow(cx, cz)`；任一区块未加载则不跳过。
   - 扫掠盒覆盖的所有 `LevelChunkSection` 都 `hasOnlyAir()`；或
   - 每个覆盖列的 `unionMinY >= chunk.getHeight(WORLD_SURFACE, x, z) + 2.0`。
   已核实 MC 26.2 `ChunkAccess#getHeight` 返回 `Heightmap#getFirstAvailable - 1`，即最高非空气方块的 Y；栅栏/墙碰撞顶可到 +1.5，`+2.0` 余量保证绝不误跳过。高空飞行时零 `BlockCollisions` 分配、零方块扫描。
2. **Stage 1**：先执行原有 `prev` 重叠放行（贴地载具的正常状态，且 `prev` 是 union 子集）；若 `prev` 不重叠，则对扫掠 union 做一次精确判定。
3. **Stage 2**：仅在 union 真实相交时执行 X/Z/Y 分轴解析。批量优化后，`noBlockCollision` 等价判定不再重复遍历方块网格：
   - 对 union 调用 **一次** `level.getBlockCollisions(null, union)`；
   - 用 `VoxelShape#toAabbs()` 展平为精确世界空间 AABB 并缓存（`ArrayList` 复用）；
   - 所有子盒查询只做 `AABB.intersects`。`toAabbs()` 是 VoxelShape 的精确 AABB 分解，因此“任一缓存 AABB 与子盒相交”与 `noBlockCollision` 逐 shape `joinIsNotEmpty` 等价。
4. **Slam 伤害不跳过**：Stage 0/1 判定无方块后仍执行原 `verticalSlamMps = !wasOnGround && solver.onGround() ? |min(0, previousVy)|*20 : 0` 与伤害分支；只有 `NO_MOVE` / `OVERLAPPING` 保持原有的提前返回语义。

### 2.2 `VehicleStoreManager` 按服务器缓存

每 tick 的 `VehicleStoreManager.get(server)` 原先走 `server.overworld()`（JFR 中触发 `MinecraftServer.overworld` 的 `LinkedHashMap.get` 与 profiler `ThreadLocal`）和 `SavedDataStorage.computeIfAbsent`（`HashMap.getNode`）。现按 `MinecraftServer` 引用（identity）缓存 `VehicleStore`，并在 `ServerLifecycleEvents.SERVER_STOPPED` 清理；缓存字段 `volatile`，停服后重启不会复用旧实例。

### 2.3 `sampleTerrainHeight` 单次查区块

`level.hasChunk(cx, cz)` + `level.getHeight(...)` 两次区块表查询合并为一次 `level.getChunkSource().getChunkNow(cx, cz)`；未加载仍回退 `level.getMinY()`，语义不变。

### 2.4 `entityWrite`：跳过代理 supporting-block 重扫

JFR 与分相显示 `entityWrite` 从 26.20.7 的 6.2–6.6 µs 升至 7.7–11.5 µs；50/50 比全 AIR 高约 3–7 µs，差异来自 GROUND 每 tick 的 `Entity#setOnGround(true)` → `checkSupportingBlock` → `Level#findSupportingBlock`（一次方块迭代）。代理实体无 AI / 无重力 / `noPhysics`，不需要原版 `mainSupportingBlockPos`。新增 `EntityProxyAccess#flyme$setOnGround(boolean)`（Mixin 直接写 `Entity.onGround` 字段），仍由 `ProxyEntityController.applyPose` 统一写入；实体标志、追踪与客户端同步不变。`entityWrite` 随之降到 0.46–0.82 µs/vehicle-tick。

## 3. 同机同口径复测结果（ms/tick，n=300，warmup=60）

### 3.1 50 AIR + 50 GROUND

| 版本 / 轮次 | Min | Avg | P50 | P95 | P99 | Max | Full MC Avg | Full MC P99 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 26.44.85 — 第 1 轮 | 0.643 | **2.780** | 2.010 | 6.657 | 7.676 | 10.826 | 1.784 | 5.214 |
| 26.44.85 — 第 2 轮 | 0.563 | **2.651** | 2.125 | 6.224 | 7.071 | 12.964 | 1.524 | 4.220 |
| **26.44.86 — 第 1 轮** | 0.331 | **0.890** | 0.634 | 2.122 | 3.181 | 4.420 | 1.105 | 3.019 |
| **26.44.86 — 第 2 轮** | 0.304 | **0.679** | 0.514 | 1.699 | 3.002 | 4.583 | 0.999 | 3.626 |
| 26.44.86 — 预验证轮（不计入两轮） | 0.290 | 0.654 | 0.538 | 1.275 | 2.117 | 2.595 | 1.294 | 3.773 |
| 26.44.86 — 最终交付 jar 冒烟（不计入） | 0.285 | 0.656 | 0.550 | 1.240 | 2.531 | 4.068 | 1.289 | 3.606 |
| 同机 26.20.7 对照（第 1 / 2 轮） | 0.185 / 0.208 | 1.008 / 0.960 | 0.716 / 0.660 | 2.792 / 2.392 | 3.714 / 3.149 | 4.074 / 3.693 | — | — |

Baseline（0 载具，81 区块）：Avg **0.004 ms/tick**（Min 0.001 / P95 0.008 / P99 0.048）。

### 3.2 100 全 AIR

| 版本 / 轮次 | Min | Avg | P50 | P95 | P99 | Max | Full MC Avg | Full MC P99 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 26.44.85 — 第 1 轮 | 0.741 | **3.184** | 2.283 | 7.295 | 8.247 | 11.648 | 1.360 | 3.652 |
| 26.44.85 — 第 2 轮 | 0.650 | **3.576** | 2.959 | 8.254 | 8.941 | 10.466 | 1.372 | 3.812 |
| **26.44.86 — 第 1 轮** | 0.384 | **0.966** | 0.725 | 2.469 | 3.079 | 4.683 | 1.058 | 3.963 |
| **26.44.86 — 第 2 轮** | 0.282 | **0.602** | 0.515 | 1.109 | 1.834 | 2.876 | 0.708 | 1.840 |
| 26.44.86 — JFR 诊断轮（不计入） | 0.300 | 0.604 | 0.488 | 1.149 | 1.916 | 8.575 | 0.631 | 1.828 |
| 26.44.86 — 最终交付 jar 冒烟（不计入） | 0.279 | 0.882 | 0.681 | 2.200 | 4.010 | 8.304 | 1.092 | 3.996 |

Baseline（0 载具，81 区块）：Avg **0.002 ms/tick**（Min 0.001 / P95 0.006 / P99 0.016）。

### 3.3 分相 profile（每 vehicle-tick，30,000 vehicle-tick/轮）

| 场景 / 轮次 | physics | entityWrite | telemetry | 分相合计 | Registry Avg |
| :--- | ---: | ---: | ---: | ---: | ---: |
| 26.44.85 — 50/50 第 1 轮 | 14.860 µs | 11.296 µs | 0.600 µs | 26.756 µs | 2.780 |
| 26.44.85 — 50/50 第 2 轮 | 13.219 µs | 11.535 µs | 0.857 µs | 25.611 µs | 2.651 |
| **26.44.86 — 50/50 第 1 轮** | **7.327 µs** | **0.670 µs** | **0.335 µs** | **8.333 µs** | **0.890** |
| **26.44.86 — 50/50 第 2 轮** | **5.704 µs** | **0.461 µs** | **0.222 µs** | **6.387 µs** | **0.679** |
| 26.44.85 — 100 AIR 第 1 轮 | 22.620 µs | 7.909 µs | 0.546 µs | 31.074 µs | 3.184 |
| 26.44.85 — 100 AIR 第 2 轮 | 25.618 µs | 8.770 µs | 0.585 µs | 34.973 µs | 3.576 |
| **26.44.86 — 100 AIR 第 1 轮** | **7.996 µs** | **0.815 µs** | **0.360 µs** | **9.171 µs** | **0.966** |
| **26.44.86 — 100 AIR 第 2 轮** | **4.884 µs** | **0.555 µs** | **0.228 µs** | **5.668 µs** | **0.602** |

碰撞分相（仅 dev profiling 输出，不改变生产路径）：

- 50/50：`clear=1.664/1.555 µs(n=3389), overlap=0 µs(n=0), blocked=8.329/6.737 µs(n=18211), noMove=0.050/0.043 µs(n=8400)`；阻挡轴 X/Y/Z = 5121 / 17819 / 2414。
- 100 AIR：`clear=1.756/0.785 µs(n=9890), overlap=4.197/4.876 µs(n=2706), blocked=7.673/4.596 µs(n=17404), noMove=0`；阻挡轴 X/Y/Z = 8448 / 16384 / 4349。

### 3.4 铁律十一判定

| 判定项 | 预算 | 26.44.85 | 26.44.86 | 结果 |
| :--- | :--- | :--- | :--- | :---: |
| 50/50 FlyMe Avg | < 1.0 ms/tick | 2.780 / 2.651 | **0.890 / 0.679** | PASS |
| 100 AIR FlyMe Avg | < 1.0 ms/tick | 3.184 / 3.576 | **0.966 / 0.602** | PASS |
| 50/50 P95 / P99 | 显著改善 | 6.657–6.224 / 7.676–7.071 | 2.122–1.699 / 3.181–3.002 | PASS（改善） |
| 100 AIR P95 / P99 | 显著改善 | 7.295–8.254 / 8.247–8.941 | 2.469–1.109 / 3.079–1.834 | PASS（改善） |
| 纯 core 100 实例 | 无硬预算 | 0.093 ms/tick | 0.093 ms/tick（未改物理求解器） | PASS |

> P95/P99 仍高于 1.0 ms/tick，但相对修复前下降约 60%–87%；同机 26.20.7 对照的 P95/P99 也为 2.39–3.71 ms/tick，说明这是该宿主上 100 实例的尾延迟常态，不是 FlyMe 修复未生效。铁律十一的硬性 Avg 门槛已满足。

## 4. JFR 对比

### 4.1 修复前（26.44.85，`build/r03-bench/r03-diagnostic.jfr`，190 个 Server thread 样本）

| 栈顶/关键帧 | 命中 |
| :--- | ---: |
| `VehicleRuntime.resolveBlockCollision` | 25 |
| `BlockCollisions.computeNext` | 20 |
| `HashMap.getNode` | 12 |
| `ThreadLocal.get` / `ThreadLocalMap.set` / `expungeStaleEntry` | 7 / 6 / 5 |
| `VehicleRuntimeRegistry.acquireStore`（含 `VehicleStoreManager.get`） | 6 |
| `VehicleRuntime.sampleTerrainHeight` | 4 |
| `ProxyEntityController.applyPose` / `VehicleRuntime.applyToEntity` | 5 / 5 |

### 4.2 修复后（26.44.86，`build/r03-bench/r03-final-diagnostic.jfr`，111 个样本，100 AIR）

| 关键帧 | 命中 |
| :--- | ---: |
| `VehicleRuntime.resolveBlockCollision` | 4 |
| `BlockCollisions` 相关帧 | 5 |
| `SweptBlockCollision.resolve` | 3 + Stage 0 分支 1 |
| `LevelCollisionQuery.prepare`（批量 AABB 收集） | 3 |
| `HashMap.getNode` | 2（均为 MC 自身 tick 路径） |
| `VehicleStoreManager.get` | **0** |
| `ProxyEntityController.applyPose` | **0** |
| `VehicleRuntime.sampleTerrainHeight` | **0** |

> 最终 JFR 中剩余的 `ThreadLocal` 样本属于 MC `Profiler` 的每 tick start/stop 框架，不在 FlyMe 代码内。

## 5. 单测与碰撞语义验证

新增 `SweptBlockCollisionTest`（core，8 项）覆盖：

1. 高空纯空气 Stage 0 跳过且保留 slam 伤害路径（`verticalSlamMps(false→true, -1.5) = 30 m/s`，无方块碰撞仍触发 > safeSpeed）。
2. Stage 0 失败时 prev + union 两次探测即 `CLEAR`，不执行四轴探测。
3. 真实撞墙：X 轴阻挡、`resolvedX = previousX`，Z 轴必须使用已解析的 X（用 x=[3,5] 墙区分“用 nextX”会误判 Z）。
4. 垂直阻挡：Y 轴 clamp 且 `grounded = true`，blocked 速度按 Y 位移计算。
5. 已重叠脱困：prev 与方块重叠时返回 `OVERLAPPING`，不做零距离 clamp。
6. 无位移保持原提前返回。
7. 1.5 格栅栏边界：`boxMinY = 栅栏底 + 1.5` 时不跳过，`+2.0` 才跳过。
8. AABB max 排他边界（`max=1.0` 不覆盖方块 1）。

批量 AABB 优化前后，实机 30,000 vehicle-tick 的碰撞结果计数逐项一致（见 §0），证明 `toAabbs` + `AABB.intersects` 与 `noBlockCollision` 等价。

全量单测结果（`./gradlew.bat test --rerun-tasks`）：

```text
adapter-262: 52 classes / 280 tests
api:          1 class  /  10 tests
core:        44 classes / 228 tests
合计:        97 classes / 518 tests / 0 failures / 0 errors / 0 skipped
```

## 6. 原始日志摘录（`build/r03-bench/server-console-264486-batch.log`）

```text
[21:05:05] [bench] RESULT mode=baseline instances=0 warmup=60 sample=300
[21:05:05] [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.001 avg=0.004 p50=0.002 p95=0.008 p99=0.048 max=0.068 ms/tick
[21:05:29] [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[21:05:29] [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.331 avg=0.890 p50=0.634 p95=2.122 p99=3.181 max=4.420 ms/tick
[21:05:29] [bench] profile vehicleTicks=30000 physics=7.327 us entityWrite=0.670 us telemetry=0.335 us total=8.333 us | collision clear=1.664 us(n=3389) overlap=0.000 us(n=0) blocked=8.329 us(n=18211) noMove=0.050 us(n=8400) blockedAxes x=5121 y=17819 z=2414
[21:05:53] [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[21:05:53] [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.304 avg=0.679 p50=0.514 p95=1.699 p99=3.002 max=4.583 ms/tick
[21:05:53] [bench] profile vehicleTicks=30000 physics=5.704 us entityWrite=0.461 us telemetry=0.222 us total=6.387 us | collision clear=1.555 us(n=3389) overlap=0.000 us(n=0) blocked=6.737 us(n=18211) noMove=0.043 us(n=8400) blockedAxes x=5121 y=17819 z=2414
[21:06:27] [bench] RESULT mode=baseline instances=0 warmup=60 sample=300
[21:06:27] [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.001 avg=0.002 p50=0.001 p95=0.006 p99=0.016 max=0.020 ms/tick
[21:06:52] [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[21:06:52] [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.384 avg=0.966 p50=0.725 p95=2.469 p99=3.079 max=4.683 ms/tick
[21:06:52] [bench] profile vehicleTicks=30000 physics=7.996 us entityWrite=0.815 us telemetry=0.360 us total=9.171 us | collision clear=1.756 us(n=9890) overlap=4.197 us(n=2706) blocked=7.673 us(n=17404) noMove=0.000 us(n=0) blockedAxes x=8448 y=16384 z=4349
[21:07:16] [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[21:07:16] [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.282 avg=0.602 p50=0.515 p95=1.109 p99=1.834 max=2.876 ms/tick
[21:07:16] [bench] profile vehicleTicks=30000 physics=4.884 us entityWrite=0.555 us telemetry=0.228 us total=5.668 us | collision clear=0.785 us(n=9890) overlap=4.876 us(n=2706) blocked=4.596 us(n=17404) noMove=0.000 us(n=0) blockedAxes x=8448 y=16384 z=4349
```

停服与清理：

```text
> /stop
[21:08:xx] [Server thread/INFO]: Stopping server
[21:08:xx] [Server thread/INFO]: Saving worlds
```

停服后 `Get-CimInstance Win32_Process` 无 `*r03-bench*` java 进程；`netstat -ano | grep -E "25569|25579" | grep LISTEN` 无输出。

## 7. 自检命令

```powershell
.\gradlew.bat build --console=plain --warning-mode all
.\gradlew.bat test --console=plain --rerun-tasks
.\gradlew.bat docsCheck --console=plain
git status --short
git diff --stat
```

本轮新增/改动文件：

- `flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/SweptBlockCollision.java`（新增）
- `flymetothemcoo-core/src/test/java/dev/flymetothemcoo/core/physics/SweptBlockCollisionTest.java`（新增）
- `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleRuntime.java`
- `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleRuntimeRegistry.java`
- `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/ProxyEntityController.java`
- `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/store/VehicleStoreManager.java`
- `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/mixin/EntityDimensionsMixin.java`
- `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/proxy/EntityProxyAccess.java`
- `gradle.properties`
- `PLAN.md`、`README.md`、`docs/wiki/Flight-Control-API.md`、`docs/evidence/health-audit-2026-12-14.md`

## 8. 复现命令

```powershell
# 构建与发布审计
.\gradlew.bat build --console=plain --warning-mode all

# Part A（与修复前同口径）
.\gradlew.bat :flymetothemcoo-core:test --tests "dev.flymetothemcoo.core.VehicleSimulationBenchmarkTest" --rerun-tasks --console=plain
.\gradlew.bat :flymetothemcoo-adapter-262:test --tests "dev.flymetothemcoo.adapter262.net.ProtocolBandwidthTest" --tests "dev.flymetothemcoo.adapter262.net.AssetSyncFairnessTest" --rerun-tasks --console=plain

# Part B（build/r03-bench/server，High 优先级）
.\gradlew.bat :flymetothemcoo-adapter-262:standaloneJar :flymetothemcoo-adapter-262:verifyReleaseJar --console=plain
python build/r03-bench/rcon.py "flymetothemcoo bench baseline 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
# 移除 GROUND 包并 reload 后：
python build/r03-bench/rcon.py "flymetothemcoo bench baseline 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
python build/r03-bench/rcon.py "stop"
```

## 9. 边界与说明

- 本轮**未改变**碰撞箱尺寸、分轴阻挡顺序、`verticalSlamMps` 伤害公式、`resolveCollision` 参数或 `collisionSafeSpeed` 判定；`blocked/overlap/clear/noMove` 计数与轴计数在优化前后完全一致。
- 为避免贴地 GROUND 每 tick 多一次 union 扫描，Stage 1 先执行 prev 重叠放行，再做 union 粗筛；`prev` 是 union 的子集，prev 重叠时 union 必不 free，因此结果与“先 union、后 prev”逐位一致。真实撞墙仍按原顺序执行 X → Z → Y，Z 使用已解析的 X。
- `NO_MOVE` 与 `OVERLAPPING` 仍保持原有提前返回（不结算 slam），与 26.44.85 一致。
- 代理位置/旋转/速度/onGround 仍统一经 `ProxyEntityController.applyPose` 写入；`flyme$setOnGround` 只跳过原版 supporting-block 重扫，代理无 AI/重力，不依赖 `mainSupportingBlockPos`。
- 实测轮次中首轮会包含 JVM JIT/世界缓存暖机；本文件同时记录了预验证轮（50/50 0.654）与 JFR 诊断轮（100 AIR 0.604），正式两轮均独立满足 `< 1.0 ms/tick`。未删除任何样本、未降低 sample 数（n=300）。
- 本轮未执行 `git commit` / `git push` / `git reset` / `git checkout`；临时 JFR、日志、启动 classpath 均在 `build/r03-bench/`（已 gitignore）。