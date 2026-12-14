# R-03 性能复测证据：26.44.85+26.2 100 实例 tick 与带宽（2026-12-14）

> 对应 `AGENTS.md` 铁律十一（性能预算）与[健康度审计](health-audit-2026-12-14.md) R-03。
> 所有结论来自本机真实 JUnit 输出、真实 Fabric 26.2 专用服日志与 JFR 采样，不使用估算值替代实测值。
> 本轮**未修改任何生产代码、`gradle.properties`、`README.md`、`REQUIREMENTS.md` 或 `AGENTS.md`**，版本保持 `26.44.85+26.2`。

## 0. 结论摘要

- **Part A（自动化基线）全部通过**：纯 core 100 实例物理 Avg **0.093 ms/tick**；v4 稳态带宽每驾驶员 C2S **0.80 KB/s**、S2C **1.63 KB/s**；100 客户端冷加入首包最大等待 **43 tick**、全部 **50 tick** 完成、平均调度 **0.0445 ms/tick**。
- **Part B（真实专用服 100 实例）未达标**：50 AIR + 50 GROUND 两轮 FlyMe tick **Avg 2.780 / 2.651 ms/tick**、P99 **7.676 / 7.071 ms/tick**；100 全 AIR 两轮 **Avg 3.184 / 3.576 ms/tick**、P99 **8.247 / 8.941 ms/tick**，均高于铁律十一 `< 1.0 ms/tick`。
- **回归可复现且非宿主单轮抖动**：两轮、两种配比共 4 轮数据的 P50 已达 2.01–2.96 ms（T5 为 0.178），且同机 26.20.7 对照两轮仅 **0.960–1.008 ms/tick**。
- **JFR 根因定位**：Server thread 190 个执行样本中，`VehicleRuntime.resolveBlockCollision` 命中 25 个、原版 `BlockCollisions.computeNext` 命中 20 个；纯 core 基准未退化，说明主因在 adapter 每 tick 的方块碰撞解析，而非 `AirPhysicsSolver` 本身。
- **R-03 状态：已复测，未达标（性能回归）**。需在 Phase 6 前修复后重测，不能标记为“已修复”。

## 1. 测试环境与版本

| 项 | 值 |
| :--- | :--- |
| CPU | 12th Gen Intel(R) Core(TM) i5-12490F（6 物理核 / 12 逻辑核） |
| 内存 / OS | 15.82 GB / Microsoft Windows 11 专业工作站版 10.0.26300 |
| Java | Azul Zulu OpenJDK **25.0.4**（`java.version=25.0.4`） |
| 游戏 / Loader / Fabric API | Minecraft **26.2** / Fabric Loader **0.19.3** / Fabric API **0.161.0+26.2** |
| 项目版本 | **`26.44.85+26.2`**（`gradle.properties`，本轮未修改） |
| 正式产物 | `flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.44.85+26.2-standalone.jar` |
| 产物大小 / SHA-256 | **1,680,715 B** / `b2e9557850413070a9974e0557fd0cc99ccc43305d73faa9f2e8d656c775264f` |
| 发布审计 | `verifyReleaseJar OK: flymetothemcoo-26.44.85+26.2-standalone.jar (28 required entries, no HiOre/models/retired probes)` |
| 服务端运行目录 | `build/r03-bench/server/`（官方 server jar + libraries + Fabric Server Launcher + Fabric API + standalone jar；无 HiOre） |
| 服务端 JVM | `-Xmx3G -Dflymetothemcoo.devHooks=true`，进程优先级 **High** |
| 端口 / 世界 | `127.0.0.1:25569` / RCON `127.0.0.1:25579`；固定种子 `4242`，`pause-when-empty-seconds=0`，`max-tick-time=-1` |
| 协议 / 定义 schema | 协议 **v4** / 载具定义 schema **v3**（包 `pack_format=1`） |

### 1.1 载具包与实例配比

| 场景 | 服务端 `packs/` | 实际 `air` 定义 | 实际 `ground` 定义 | 实例配比 |
| :--- | :--- | :--- | :--- | :--- |
| 场景 A（标准/重负载） | `双翼机.zip`（`example_biplane:biplane`，AIR） + `地面小车.zip`（`example_ground:ground_cart`，GROUND） | `example_biplane:biplane` | `example_ground:ground_cart` | **50 AIR + 50 GROUND** |
| 场景 B（全 AIR 压力） | 移除 GROUND 后 `reload`，仅 `双翼机.zip` | `example_biplane:biplane` | 回退为 `example_biplane:biplane` | **100 AIR**（100 个 `happy_ghast` 代理） |
| 根因对照（历史版本） | `r03_biplane.zip`（`t5pack:crimson_biplane`，AIR）+ `r03_ground_cart.zip`（GROUND） | `t5pack:crimson_biplane` | `example_ground:ground_cart` | 50 AIR + 50 GROUND |

> 场景 B 说明：`VehicleBenchmark` 在找不到 GROUND 定义时把 `groundDefinition` 回退为 AIR 定义，因此生成 100 个真实 AIR 实例与 AIR 代理（`happy_ghast`），是比 50/50 更重的负载。
> 根因对照使用 26.20.7 正式产物（Phase 5 版本）与 T5 时代的 `t5pack:crimson_biplane` AIR 包；26.20.7 尚不支持当前双翼机包的燃料字段，故不用于正式达标数据，仅用于判定回归是否由代码变化引起。

## 2. Part A：JUnit 性能、协议带宽与 100 客户端冷加入

命令（均带 `--rerun-tasks`）：

```text
./gradlew.bat :flymetothemcoo-core:test --tests "dev.flymetothemcoo.core.VehicleSimulationBenchmarkTest" --rerun-tasks --console=plain
./gradlew.bat :flymetothemcoo-adapter-262:test --tests "dev.flymetothemcoo.adapter262.net.ProtocolBandwidthTest" --tests "dev.flymetothemcoo.adapter262.net.AssetSyncFairnessTest" --rerun-tasks --console=plain
```

### 2.1 纯 core 100 实例物理（60 预热 + 300 采样）

`VehicleSimulationBenchmarkTest`：100 个 `VehiclePhysicsSolver`（50 AIRPLANE + 50 GROUND 占位），活跃正弦油门/转向/俯仰。

| 指标 | Min | Avg | P50 | P95 | P99 | Max |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| `VehiclePhysicsSolver x100`（ms/tick，n=300） | 0.058 | **0.093** | 0.070 | 0.139 | 0.198 | 3.631 |

- 每实例平均 **0.0009 ms/tick**；`max=3.631` 为 300 样本中的单个宿主调度离群点，P99 仍为 0.198。
- 与 T5 的 Avg 0.089 基本一致，说明纯 `AirPhysicsSolver`/`GroundPlaceholderSolver.step` 本身没有退化。

### 2.2 v4 协议稳态 payload 字节与带宽（`ProtocolBandwidthTest`）

raw = payload type `Identifier` + codec body；zlib256 = 原版 `CompressionEncoder`（阈值 256，含未压缩长度 VarInt + zlib）wire 字节。

| Payload | 方向 | payload B | typeId B | raw wire B | zlib256 wire B | 发送频率 |
| :--- | :--- | ---: | ---: | ---: | ---: | :--- |
| `ControlPayload` | C2S | 15 | 26 | **41** | 42 | 20 Hz（每 client tick） |
| `HudPayload` | S2C | 33 | 22 | **55** | 56 | 10 Hz（`HUD_INTERVAL=2`） |
| `ProxyTelemetryPayload` | S2C | 78 | 34 | **112** | 113 | 10 Hz（每 tracking viewer） |
| `ProxyConfigPayload`（基线） | S2C | 198 | 31 | **229** | 230 | 仅 tracking 建立/重绑 |
| `ProxyConfigPayload`（16 trails） | S2C | 554 | 31 | **585** | 253 | 仅 tracking 建立/重绑 |
| `ProxyRemovePayload` | S2C | 2 | 31 | **33** | 34 | 仅移除时 |
| `ManifestPayload`（2 defs / 3 unique assets） | S2C | 713 | 27 | **740** | 310 | 入服/reload |
| `ClientHelloPayload`（0 哈希） | C2S | 4 | 31 | **35** | 36 | 入服一次 |
| `ClientHelloPayload`（8 哈希） | C2S | 524 | 31 | **555** | 76 | 入服一次 |

真实测试资产 `AssetDataPayload`：

| 资产 | 资产 B | payload B | raw wire B | zlib256 wire B |
| :--- | ---: | ---: | ---: | ---: |
| `model:crimson_biplane.bbmodel` | 38,470 | 38,568 | 38,597 | 16,603 |
| `texture:crimson_biplane_tex.png` | 56,743 | 56,843 | 56,872 | 56,901 |
| `model:sky_hopper.bbmodel` | 51,285 | 51,378 | 51,407 | 7,014 |

稳态折算（raw wire，含 typeId，不含最外层 packet id/length）：

| 方向 | 组成 | 每驾驶员 | 100 驾驶员 |
| :--- | :--- | ---: | ---: |
| C2S | `ControlPayload` 41 B × 20 Hz | **820 B/s = 0.80 KB/s** | **80.1 KB/s** |
| S2C | `HudPayload` 55 B × 10 Hz + `ProxyTelemetryPayload` 112 B × 10 Hz | **1,670 B/s = 1.63 KB/s** | **163.1 KB/s** |

- 判定：C2S < 2 KB/s、S2C < 10 KB/s 的测试断言与“输入 ≤20 Hz、状态/HUD ≤10 Hz”设计均通过。
- 与 T5 相比，HUD 从 40→55 B、遥测从 77→112 B，原因是 v4 新增 HUD 字段/执行器状态与 `serverTick` 等字段；100 驾驶员合计仍仅约 243 KB/s。
- `ProxyConfigPayload` 仅在 tracking 建立时一次性发送；`ManifestPayload` 仅在入服/reload 时发送，均不进入稳态预算。

### 2.3 100 客户端并发冷加入（`AssetSyncFairnessTest`）

同一套 8 资产 / 512 KiB/人（全服合计 51.2 MiB），100 线程同时入队，驱动真实 `AssetTransferScheduler`。

| 指标 | 实测 | 约束 |
| :--- | ---: | :--- |
| 第 100 名客户端首个资产最大等待 | **43 tick** | 有界、无饥饿 |
| 全部 100 名客户端完成 | **50 tick** | 有界 |
| 平均每 tick 调度耗时 | **0.0445 ms/tick** | < 5.0 ms |
| 每玩家资产数 / 字节 | ≤ 2 / ≤ 256 KiB | 通过 |
| 全服每 tick 字节 | ≤ 1 MiB | 通过 |
| 每玩家重复调度 / 漏发 | 0 | 通过 |

## 3. Part B：真实专用服 100 实例 tick 实测

### 3.1 方法

1. `./gradlew.bat :flymetothemcoo-adapter-262:standaloneJar --console=plain` 生成当前 `26.44.85+26.2` standalone jar，并执行 `verifyReleaseJar`（通过）。
2. 在 `build/r03-bench/server/` 复用官方 26.2 server jar/libraries/Fabric Server Launcher，仅替换 mod jar 为当前产物；`eula=true`、`online-mode=false`、`pause-when-empty-seconds=0`、`max-tick-time=-1`、`level-seed=4242`、独立端口。
3. 服务端进程设为 **High** 优先级；通过 RCON 依次执行：
   - `/flymetothemcoo list`（确认 `errors=0`）；
   - `/flymetothemcoo bench baseline 60 300`（0 载具，强制加载 81 区块）；
   - `/flymetothemcoo bench tick 100 60 300` ×2（50 AIR + 50 GROUND）；
   - 移除 GROUND 包并 `reload`（`removed=1, errors=0`），`list` 确认仅 1 AIR 定义；
   - `bench baseline 60 300` + `bench tick 100 60 300` ×2（100 全 AIR）；
   - JFR 诊断轮（仅用于热点定位，不计入达标数据）；
   - `/stop`，确认进程退出、RCON 端口释放。
4. `FlyMe VehicleRuntimeRegistry.tick` 为 `tickServer()` 首尾 `System.nanoTime()`；`Full MC server tick` 为 `START_SERVER_TICK`→`END_SERVER_TICK`；分相 `physics` 覆盖输入选择/地形采样/`solver.step`/碰撞解析，`entityWrite` 覆盖姿态写回/实例同步/统计，`telemetry` 覆盖 HUD/遥测。

### 3.2 Baseline（0 载具，81 区块，n=300）

| 场景 | FlyMe Min | Avg | P50 | P95 | P99 | Max | Full MC Avg | Full MC P99 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 50/50 前 baseline（世界刚生成） | 0.002 | 0.015 | 0.009 | 0.044 | 0.114 | 0.237 | 3.634 | 12.666 |
| 全 AIR 前 baseline（世界稳定） | 0.002 | 0.009 | 0.004 | 0.039 | 0.090 | 0.119 | 0.979 | 2.114 |

> 第一次 baseline 的 Full MC tick 偏高（3.634 ms）是世界生成/区块保存的宿主活动；两轮 tick 测试期间 Full MC tick 回落至 1.360–1.784 ms。FlyMe baseline 在两次测量中均为 0.009–0.015 ms，说明服务端 tick 无系统性负载。

### 3.3 100 实例 tick（ms/tick，n=300）

| 场景 / 轮次 | Min | Avg | P50 | P95 | P99 | Max | Full MC Avg | Full MC P99 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 50 AIR + 50 GROUND — 第 1 轮 | 0.643 | **2.780** | 2.010 | 6.657 | **7.676** | 10.826 | 1.784 | 5.214 |
| 50 AIR + 50 GROUND — 第 2 轮 | 0.563 | **2.651** | 2.125 | 6.224 | **7.071** | 12.964 | 1.524 | 4.220 |
| 100 AIR — 第 1 轮 | 0.741 | **3.184** | 2.283 | 7.295 | **8.247** | 11.648 | 1.360 | 3.652 |
| 100 AIR — 第 2 轮 | 0.650 | **3.576** | 2.959 | 8.254 | **8.941** | 10.466 | 1.372 | 3.812 |
| 100 AIR — JFR 诊断轮（不计入判定） | 0.677 | 3.123 | 2.325 | 7.253 | 8.168 | 10.084 | 1.252 | 3.284 |

### 3.4 分相 profile（每 vehicle-tick，30,000 vehicle-tick/轮）

| 场景 / 轮次 | physics | entityWrite | telemetry | 分相合计 | 折算 100 实例 | Registry Avg |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 50/50 — 第 1 轮 | 14.860 µs | 11.296 µs | 0.600 µs | **26.756 µs** | **2.676 ms/tick** | 2.780 |
| 50/50 — 第 2 轮 | 13.219 µs | 11.535 µs | 0.857 µs | **25.611 µs** | **2.561 ms/tick** | 2.651 |
| 100 AIR — 第 1 轮 | 22.620 µs | 7.909 µs | 0.546 µs | **31.074 µs** | **3.107 ms/tick** | 3.184 |
| 100 AIR — 第 2 轮 | 25.618 µs | 8.770 µs | 0.585 µs | **34.973 µs** | **3.497 ms/tick** | 3.576 |
| 100 AIR — 诊断轮 | 22.148 µs | 7.710 µs | 0.570 µs | **30.428 µs** | **3.043 ms/tick** | 3.123 |

- `physics` 占 51%–73%，`entityWrite` 占 25%–45%，`telemetry` 仅 0.5–0.9 µs。
- 全 AIR 的 `physics` 比 50/50 高约 1.6–1.9 倍，符合 AIR 速度更高、每 tick 位移更大、碰撞包围盒扫过更多方块的特征；GROUND 占位物理本身更轻。

### 3.5 铁律十一判定：**FAIL（未达标）**

| 判定项 | 预算 | 实测（50/50 / 全 AIR） | 结果 |
| :--- | :--- | :--- | :---: |
| FlyMe tick Avg | < 1.0 ms/tick | 2.780 / 2.651（50/50）；3.184 / 3.576（全 AIR） | **FAIL** |
| FlyMe tick P95 | < 1.0 ms/tick | 6.657 / 6.224；7.295 / 8.254 | **FAIL** |
| FlyMe tick P99 | < 1.0 ms/tick | 7.676 / 7.071；8.247 / 8.941 | **FAIL** |
| 纯 core 100 实例 Avg | 无硬预算（CI 保护 <5 ms） | 0.093 | PASS |
| 带宽 / 100 客户端冷加入 | ≤20 Hz、≤10 Hz；有界调度 | 0.80 / 1.63 KB/s；43/50 tick | PASS |

> 4 轮真实 tick 的 P50 均 ≥2.01 ms，Min 亦为 0.56–0.74 ms：不是“单个 GC 尖峰拉高 Avg”的离群分布，而是绝大多数 tick 稳态变慢。`max` 11–13 ms 与 Full MC tick 正常（1.36–1.78 ms）并存，进一步证明预算超支来自 FlyMe 内部路径而非整服负载。

## 4. 根因分析

### 4.1 同机历史版本对照（26.20.7 vs 26.44.85）

为排除“T5 当年机器更快”的解释，本轮在相同宿主、相同服务端目录、相同 81 区块、相同 High 优先级下用 **26.20.7** 正式 jar 复跑同口径 50/50：

| 版本 / 轮次 | FlyMe Avg | P50 | P95 | P99 | physics | entityWrite | telemetry | 分相合计 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 26.20.7 — 第 1 轮 | **1.008** | 0.716 | 2.792 | 3.714 | 2.766 µs | 6.214 µs | 0.443 µs | 9.423 µs |
| 26.20.7 — 第 2 轮 | **0.960** | 0.660 | 2.392 | 3.149 | 2.099 µs | 6.614 µs | 0.430 µs | 9.144 µs |
| 26.44.85 — 50/50 第 1 轮 | **2.780** | 2.010 | 6.657 | 7.676 | 14.860 µs | 11.296 µs | 0.600 µs | 26.756 µs |
| 26.44.85 — 50/50 第 2 轮 | **2.651** | 2.125 | 6.224 | 7.071 | 13.219 µs | 11.535 µs | 0.857 µs | 25.611 µs |

- 同机 26.20.7 比 Phase 5 当年数据（Avg 0.274）慢约 3.5 倍，说明宿主环境确有变化（Gradle daemon、后台进程、Windows 调度），但这只能解释部分差距。
- 在当前宿主的同口径对照下，26.44.85 的 `physics` 是 26.20.7 的 **4.8–7.1 倍**（50/50）与 **8.0–12.2 倍**（全 AIR），`entityWrite` 是 **1.2–1.9 倍**；退化主要由新版本代码引入，而非机器老化。

### 4.2 JFR 热点

诊断轮对服务端 JVM 开启 `settings=profile` JFR（20 ms 采样），Server thread 共 190 个 `jdk.ExecutionSample`：

| 栈顶/关键帧 | 命中样本（Server thread） |
| :--- | ---: |
| `dev.flymetothemcoo.adapter262.server.VehicleRuntime.resolveBlockCollision` | **25** |
| `net.minecraft.world.level.BlockCollisions.computeNext` | **20** |
| `java.util.HashMap.getNode` | 12 |
| `java.lang.ThreadLocal.get` / `ThreadLocalMap.set` / `expungeStaleEntry` | 7 / 6 / 5 |
| `dev.flymetothemcoo.adapter262.server.VehicleRuntimeRegistry.acquireStore`（含 `VehicleStoreManager.get`） | 6 |
| `dev.flymetothemcoo.adapter262.server.VehicleRuntime.sampleTerrainHeight` | 4 |
| `dev.flymetothemcoo.core.physics.AirPhysicsSolver.step`（含 `updateVelocity`/`applyFriction`） | 5 |
| `dev.flymetothemcoo.adapter262.server.ProxyEntityController.applyPose` / `VehicleRuntime.applyToEntity` | 5 / 5 |

- `resolveBlockCollision` 于 `4ebad07`（`26.25.34+26.2`，Playtest Round 2 碰撞伤害）引入，T5（`26.14.5`）与 Phase 5（`26.20.7`）均无该路径。
- 该方法每 tick 对每个实例最多调用 **4 次** `level.noBlockCollision(null, AABB)`：上一位置 1 次 + X/Z/Y 三轴各 1 次；每次进入原版 `BlockCollisions` 逐方块 `getCollisionShape`。100 实例 × 300 tick × 4 次 = **120,000 次 AABB/方块扫描**，与 JFR 中 `BlockCollisions.computeNext` 成为最热原版帧一致。
- 全 AIR 比 50/50 的 `physics` 更高，因为 AIR 实例速度更高、每 tick 位移更大，AABB 覆盖的方块列更多，`BlockCollisions` 迭代更重。
- 纯 core 基准（直接调用 `solver.step`，无 `resolveBlockCollision`）Avg 0.093 ms 与 T5 0.089 ms 基本持平，进一步证明 `AirPhysicsSolver` 本身没有退化。
- `entityWrite` 从 T5 的 0.785 µs 升至 7.9–11.5 µs，JFR 中 `applyPose`/`applyToEntity` 与 `VehicleStoreManager.get` 均有命中；`Profile` 分相尚未细分到 `applyPose`/`syncInstance`/`accumulateStats` 子项，精确归因需后续拆分（本轮不改代码）。

## 5. 历史版本横向对比

| 版本 / 场景 | FlyMe Avg | P50 | P95 | P99 | physics / vehicle-tick | entityWrite / vehicle-tick | 数据来源 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | :--- |
| `26.14.5` T5 — 50/50 | 0.229 | 0.178 | 0.523 | 0.696 | 0.975 µs | 0.785 µs | `T5-perf-bandwidth.md` |
| `26.20.7` Phase 5 — 50/50（High，轮 1/2） | 0.274 / 0.281 | 0.244 / 0.252 | 0.447 / 0.450 | 0.638 / 0.796 | 0.570 µs | 1.868 µs | `Phase5-release-verification.md` §5 |
| `26.20.7` 本轮同机对照 — 50/50（轮 1/2） | 1.008 / 0.960 | 0.716 / 0.660 | 2.792 / 2.392 | 3.714 / 3.149 | 2.766 / 2.099 µs | 6.214 / 6.614 µs | 本文 §4.1 |
| `26.44.85` 本轮 — 50/50（轮 1/2） | **2.780 / 2.651** | 2.010 / 2.125 | 6.657 / 6.224 | 7.676 / 7.071 | 14.860 / 13.219 µs | 11.296 / 11.535 µs | 本文 §3.3 |
| `26.44.85` 本轮 — 100 AIR（轮 1/2） | **3.184 / 3.576** | 2.283 / 2.959 | 7.295 / 8.254 | 8.247 / 8.941 | 22.620 / 25.618 µs | 7.909 / 8.770 µs | 本文 §3.3 |

口径差异与影响：

1. **碰撞解析从无到有**：`resolveBlockCollision`（26.25.34）是 T5/Phase5 后新增的每 tick 4 次 AABB 扫描；本轮 JFR 与同机对照都指向它是 `physics` 增长的主因。
2. **50/50 vs 全 AIR**：T5/Phase5 均为 50 AIR + 50 GROUND；本轮额外测 100 全 AIR（更重）。即使只比较 50/50，当前版本仍为 26.20.7 的 2.6–2.8 倍。
3. **宿主环境**：同机 26.20.7 对照已比 Phase 5 当年慢 3.5 倍（Avg 1.008 vs 0.274），说明当前 Windows/Gradle 后台环境不适合直接与 2026-12-10 的数字做绝对比较；因此本轮判定以“同机同口径 26.20.7 对照 + 绝对 1.0 ms 预算”双基准。
4. **R-01 tick 隔离**：`RuntimeTickIsolation.run` 包裹每个 runtime，`try/catch` 与 `HashMap` 遍历本身开销很小，JFR 中未出现其内部热点（栈帧命中只是调用链）。
5. **R-09 姿态写入收口**：`ProxyEntityController.applyPose` 为 26.44.85 新增入口；JFR 命中 5 次，是 `entityWrite` 增长的可疑项之一，但 `entityWrite` 同时包含 `syncInstance`/`accumulateStats`，需后续细分。
6. **协议 v4 / 直升机 / 航天器**：这些版本在 26.20.7 之后加入，但本轮 bench 不含直升机/航天器剖面；`ControlPayload`/HUD 变化只影响网络字节，不影响 tick 物理耗时。

## 6. 原始日志摘录

### 6.1 启动与定义加载（26.44.85，`build/r03-bench/server-console-264485.log`）

```text
[20:17:36] [main/INFO]: event=pack.loaded pack=双翼机.zip id=example_biplane:biplane type=AIR assets=4
[20:17:36] [main/INFO]: event=pack.loaded pack=地面小车.zip id=example_ground:ground_cart type=GROUND assets=4
[20:17:36] [main/INFO]: Vehicle definitions reloaded: 2 definition(s), 6 pack asset(s), 0 removed, 0 error(s), version 1797250656928
[20:17:36] [main/INFO]: Fly Me to the Mcoo protocol 4 initialized (2 vehicle definitions; no registry entries).
[20:17:36] [main/INFO]: Development hooks ENABLED (enable with -Dflymetothemcoo.devHooks=true).
[20:17:36] [main/INFO]: Dev benchmark hooks registered (bench commands gated by devHooks).
```

RCON `/flymetothemcoo list`：

```text
Loaded definitions: 2
example_biplane:biplane [AIR] Biplane research=5 craft=2 repair=1 maxOwned=1
example_ground:ground_cart [GROUND] Ground Cart research=0 craft=1 repair=1 maxOwned=2
```

### 6.2 50/50 场景（baseline + 两轮 tick）

```text
[20:18:07] [Server thread/INFO]: [bench] Benchmark baseline started (warmup=60 sample=300, forcedChunks=81).
[20:18:25] [Server thread/INFO]: [bench] RESULT mode=baseline instances=0 warmup=60 sample=300
[20:18:25] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.002 avg=0.015 p50=0.009 p95=0.044 p99=0.114 max=0.237 ms/tick
[20:18:25] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.728 avg=3.634 p50=2.990 p95=8.118 p99=12.666 max=24.688 ms/tick
[20:18:25] [Server thread/INFO]: [bench] cleanup complete: proxies=0 instances=0 unforcedChunks=81 liveRuntimes=0
[20:18:31] [Server thread/INFO]: [bench] Benchmark tick started: count=100 (air=example_biplane:biplane, ground=example_ground:ground_cart) warmup=60 sample=300 forcedChunks=81.
[20:18:49] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[20:18:49] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.643 avg=2.780 p50=2.010 p95=6.657 p99=7.676 max=10.826 ms/tick
[20:18:49] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.585 avg=1.784 p50=1.385 p95=4.082 p99=5.214 max=9.954 ms/tick
[20:18:49] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=14.860 us entityWrite=11.296 us telemetry=0.600 us total=26.756 us
[20:18:49] [Server thread/INFO]: [bench] cleanup complete: proxies=100 instances=100 unforcedChunks=81 liveRuntimes=0
[20:18:54] [Server thread/INFO]: [bench] Benchmark tick started: count=100 (air=example_biplane:biplane, ground=example_ground:ground_cart) warmup=60 sample=300 forcedChunks=81.
[20:19:12] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[20:19:12] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.563 avg=2.651 p50=2.125 p95=6.224 p99=7.071 max=12.964 ms/tick
[20:19:12] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.541 avg=1.524 p50=1.189 p95=3.474 p99=4.220 max=4.692 ms/tick
[20:19:12] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=13.219 us entityWrite=11.535 us telemetry=0.857 us total=25.611 us
[20:19:12] [Server thread/INFO]: [bench] cleanup complete: proxies=100 instances=100 unforcedChunks=81 liveRuntimes=0
```

### 6.3 全 AIR 场景（baseline + 两轮 tick + JFR 诊断轮）

```text
[20:19:23] [Server thread/INFO]: Vehicle definitions reloaded: 1 definition(s), 4 pack asset(s), 1 removed, 0 error(s), version 1797250763490
[20:19:47] [Server thread/INFO]: [bench] RESULT mode=baseline instances=0 warmup=60 sample=300
[20:19:47] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.002 avg=0.009 p50=0.004 p95=0.039 p99=0.090 max=0.119 ms/tick
[20:19:47] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.345 avg=0.979 p50=0.845 p95=1.952 p99=2.114 max=2.360 ms/tick
[20:19:52] [Server thread/INFO]: [bench] Benchmark tick started: count=100 (air=example_biplane:biplane, ground=example_biplane:biplane) warmup=60 sample=300 forcedChunks=81.
[20:20:10] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[20:20:10] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.741 avg=3.184 p50=2.283 p95=7.295 p99=8.247 max=11.648 ms/tick
[20:20:10] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.537 avg=1.360 p50=1.085 p95=3.030 p99=3.652 max=4.935 ms/tick
[20:20:10] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=22.620 us entityWrite=7.909 us telemetry=0.546 us total=31.074 us
[20:20:40] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[20:20:40] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.650 avg=3.576 p50=2.959 p95=8.254 p99=8.941 max=10.466 ms/tick
[20:20:40] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.485 avg=1.372 p50=1.095 p95=3.032 p99=3.812 max=4.229 ms/tick
[20:20:40] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=25.618 us entityWrite=8.770 us telemetry=0.585 us total=34.973 us
[20:21:09] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[20:21:09] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.677 avg=3.123 p50=2.325 p95=7.253 p99=8.168 max=10.084 ms/tick
[20:21:09] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=22.148 us entityWrite=7.710 us telemetry=0.570 us total=30.428 us
[20:21:40] [Server thread/INFO]: [bench] cleanup complete: proxies=100 instances=100 unforcedChunks=81 liveRuntimes=0
```

### 6.4 26.20.7 同机对照（`build/r03-bench/server-console-2620.log`）

```text
[20:23:17] [Server thread/INFO]: [bench] RESULT mode=baseline instances=0 warmup=60 sample=300
[20:23:17] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.001 avg=0.008 p50=0.004 p95=0.018 p99=0.065 max=0.094 ms/tick
[20:23:39] [Server thread/INFO]: [bench] Benchmark tick started: count=100 (air=t5pack:crimson_biplane, ground=example_ground:ground_cart) warmup=60 sample=300 forcedChunks=81.
[20:23:39] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.185 avg=1.008 p50=0.716 p95=2.792 p99=3.714 max=4.074 ms/tick
[20:23:39] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=2.766 us entityWrite=6.214 us telemetry=0.443 us total=9.423 us
[20:24:03] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.208 avg=0.960 p50=0.660 p95=2.392 p99=3.149 max=3.693 ms/tick
[20:24:03] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=2.099 us entityWrite=6.614 us telemetry=0.430 us total=9.144 us
```

### 6.5 JFR 热点（`build/r03-bench/r03-diagnostic.jfr`）

```text
total samples 218, Server thread 190
Server-thread top frames:
  20 net.minecraft.world.level.BlockCollisions.computeNext
  12 java.util.HashMap.getNode
   7 java.lang.ThreadLocal.get
   6 java.lang.ThreadLocal$ThreadLocalMap.set
   5 java.lang.ThreadLocal$ThreadLocalMap.expungeStaleEntry
   4 net.minecraft.server.players.PlayerList.getPlayerCount
   4 net.minecraft.util.Util.getNanos
   4 net.minecraft.server.MinecraftServer.processPacketsAndTick
   3 net.minecraft.server.MinecraftServer.tickServer
   2 dev.flymetothemcoo.adapter262.server.VehicleRuntime.tick
flymetothemcoo frames:
  47 VehicleRuntimeRegistry.tickServer
  42 VehicleRuntime.tick
  40 VehicleRuntimeRegistry.tickRuntime
  39 core.runtime.RuntimeTickIsolation.run
  25 VehicleRuntime.resolveBlockCollision
   6 VehicleStoreManager.get / VehicleRuntimeRegistry.acquireStore
   5 ProxyEntityController.applyPose / VehicleRuntime.applyToEntity
   5 AirPhysicsSolver.step
   4 VehicleRuntime.sampleTerrainHeight
```

### 6.6 停服与清理

```text
> /stop
[20:21:40] [Server thread/INFO]: Stopping server
[20:21:40] [Server thread/INFO]: Saving worlds
[20:21:40] [Server thread/INFO]: ThreadedAnvilChunkStorage: All dimensions are saved
[20:21:40] [Server thread/INFO]: Thread RCON Listener stopped
```

- 停服后 `netstat -ano | grep -E "25569|25579" | grep LISTEN` 无输出；命令行含 `r03-bench` 的 java 进程已退出。
- 临时运行目录、日志与 JFR 均位于 `build/r03-bench/`（`.gitignore` 已忽略），未污染仓库根 `run/`。

## 7. 结论与后续

1. **Part A 全面达标**：纯 core 0.093 ms/tick、v4 稳态带宽 0.80/1.63 KB/s/驾驶员、100 客户端冷加入 43/50 tick 完成、平均调度 0.0445 ms/tick。
2. **Part B 未达标**：当前 `26.44.85+26.2` 的 100 实例 FlyMe tick 在 50/50 与 100 AIR 两种场景、各两轮中均显著高于 1.0 ms/tick；R-03 不能标记为“已修复”。
3. **主因**：`4ebad07`（26.25.34）引入的每 tick `resolveBlockCollision` 对每个实例最多 4 次 `level.noBlockCollision` → 原版 `BlockCollisions` 全方块 shape 扫描；JFR 与同机 26.20.7 对照一致指向该路径。`entityWrite` 也较 T5/Phase5 增长，需后续细分 `applyPose` / `syncInstance` / `accumulateStats`。
4. **建议修复方向（后续批次，本轮不改代码）**：
   - 碰撞解析按“是否有位移/是否接近方块”短路，或降频（如每 2–5 tick）并缓存结果；
   - 用载具包碰撞箱做粗筛（先查脚部/包围盒中心下方方块），仅在实际重叠时进入 `BlockCollisions`；
   - `entityWrite` 分相再细分并消除每 tick 的 `VehicleStoreManager.get`/`ThreadLocal` 热路径；
   - 修复后按本文件 §3 口径（50/50 与 100 AIR、High 优先级、60+300、两轮）复测，并把 `Avg < 1.0 ms/tick` 作为验收硬门槛。
5. **本轮边界**：未修改任何生产代码、`gradle.properties`、`README.md`、`AGENTS.md`、`REQUIREMENTS.md`；未执行 `git commit`/`push`/`reset`/`checkout`。

## 8. 复现命令

```powershell
# Part A
.\gradlew.bat :flymetothemcoo-core:test --tests "dev.flymetothemcoo.core.VehicleSimulationBenchmarkTest" --rerun-tasks --console=plain
.\gradlew.bat :flymetothemcoo-adapter-262:test --tests "dev.flymetothemcoo.adapter262.net.ProtocolBandwidthTest" --tests "dev.flymetothemcoo.adapter262.net.AssetSyncFairnessTest" --rerun-tasks --console=plain

# Part B（build/r03-bench/server，High 优先级）
.\gradlew.bat :flymetothemcoo-adapter-262:standaloneJar :flymetothemcoo-adapter-262:verifyReleaseJar --console=plain
python build/r03-bench/rcon.py "flymetothemcoo list"
python build/r03-bench/rcon.py "flymetothemcoo bench baseline 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
# 移除 GROUND 包并 reload 后：
python build/r03-bench/rcon.py "flymetothemcoo bench baseline 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
python build/r03-bench/rcon.py "flymetothemcoo bench tick 100 60 300"
python build/r03-bench/rcon.py "stop"
```