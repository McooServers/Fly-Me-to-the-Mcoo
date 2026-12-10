# T5 验证证据：100 实例服务端 tick 与资产分发带宽基线实测（2026-12-10）

> 任务：Stage 0.2 — T5。对应 `AGENTS.md` 铁律十一（性能预算）与 `PLAN.md` §3.2 T5。
> 所有结论均来自本机真实运行日志与 JUnit 输出，不使用估算值替代实测值。

## 1. 测试环境与版本

| 项 | 值 |
| :--- | :--- |
| CPU | 12th Gen Intel(R) Core(TM) i5-12490F（6 物理核 / 12 逻辑核） |
| 内存 | 15.82 GB |
| 操作系统 | Microsoft Windows 11 专业工作站版 10.0.26300 |
| Java | Azul Zulu OpenJDK **25.0.4**（`java.home=C:\Program Files\Zulu\zulu-25`） |
| 游戏版本 | Minecraft Java Edition **26.2** |
| Fabric Loader | **0.19.3** |
| Fabric API | **0.161.0+26.2** |
| 项目版本 | `26.14.5+26.2`（`gradle.properties`，任务期间未修改） |
| 服务端 / 客户端 JVM | `-Xmx3G` / `-Xmx2G` |
| 服务端运行目录 | `build/t5-verify/server/`（官方 server jar + 官方 libraries + Fabric Loader + Fabric API + standalone jar，无 HiOre） |
| 客户端运行目录 | `build/t5-verify/client/`（Fabric API + standalone jar，无 HiOre） |
| 服务端端口 / RCON | `127.0.0.1:25567` / `127.0.0.1:25577` |
| 世界 | 固定种子 `4242`，`pause-when-empty-seconds=0`，`max-tick-time=-1`（避免空服暂停与看门狗干扰） |

## 2. 代码与测量工具改动

1. **实时服务端基准（仅 devHooks）**
   - 新增 `VehicleBenchmark`（`adapter-262/server`）：`/flymetothemcoo bench baseline <warmup> <sample>`、`bench tick <count> <warmup> <sample>`、`bench clear`、`bench status`。
   - 命令只在 `-Dflymetothemcoo.devHooks=true` 时注册；生产启动不暴露任何 `bench` 子命令（§5.2 实测）。
   - `bench tick` 在世界出生点附近强制加载 81 个 chunk，生成 100 个**真实代理实体**（50 AIR `happy_ghast` + 50 GROUND `minecart`），全部写入 `VehicleStore` 并绑定 `VehicleRuntime`；每个 tick 对所有实例注入 `throttle=0.75~0.95`、`steer=0.20~0.50` 正弦摆动、`pitch=-0.32~0.08` 正弦摆动，走完整的 `VehicleSimulation.step`（推力/升力/阻力/旋转/油耗/地形高度/绝对 Y 限高）与代理位置/姿态写回。跑完 60 tick 预热 + 300 tick 连续采样后自动销毁全部代理、移除实例并解除强制加载。
   - `VehicleRuntimeRegistry.tickServer` 增加 `System.nanoTime()` 首尾计时（`lastTickNanos()`），`VehicleRuntime.tick` 增加 dev 专用三阶段计时（物理 / 代理写入 / 遥测同步），汇总为 `profileSummary()`。
2. **纯 core 基准**：新增 `VehicleSimulationBenchmarkTest`（`flymetothemcoo-core`），100 个 `VehicleSimulation`（50 AIR + 50 GROUND）跑 60+300 tick，输出 min/avg/P50/P95/P99/max 并断言 avg < 5.0 ms/tick（防 CI 抖动）；新增纯 Java `LatencyStats` 统一分位数算法。
3. **精确字节测量**：新增 `PayloadWireMetrics`，用真实 `StreamCodec` 编码到 `RegistryFriendlyByteBuf`，以 payload type `Identifier` + codec body 计 raw 字节；zlib 按原版 `CompressionEncoder`（threshold 256，VarInt 未压缩长度 + zlib）计 wire 字节。`ProtocolBandwidthTest` 覆盖稳态 payload、真实 `.bbmodel`/`.png` 的 `ManifestPayload`/`ModelDataPayload`、冷/热 `ClientHelloPayload`，并用 `EmbeddedChannel + CompressionEncoder` 逐字节校验压缩实现一致。
4. **实时同步日志**：`PackSyncManager` 在 devHooks 下额外打印 `hello/manifest/model` 的 payload/typeId/raw/zlib256 大小与每 tick 发送汇总（`[packsync] tick ... assets=... bytes=...`）。
5. **客户端速率探针**：新增 `T5TrafficProbe`（仅 `-Dflymetothemcoo.devHooks=true -Dflymetothemcoo.t5probe=true` 启用），按 200 client tick 滑动窗口统计 `VehicleInputSender` 实际发送数与 HUD/ProxyTelemetry 实际接收数。
6. **热路径优化（零行为回归）**
   - `VehicleRuntime.tickTelemetryAndHud`：无 pilot 且无 tracking viewer 时不再构建 `ProxyTelemetryPayload` 与 `LinkedHashSet`，直接返回；
   - `VehicleRuntimeRegistry.tickServer`：用 `Iterator` 原地遍历 `RUNTIMES`，去掉每 tick 的 `new ArrayList<>(RUNTIMES.values())` 快照分配；
   - 优化后 100 实例 avg 从 **0.326 → 0.229 ms/tick**、P99 从 **1.947 → 0.696 ms/tick**（同机同场景）。

## 3. 构建与单元测试

命令：

```text
./gradlew :flymetothemcoo-adapter-262:standaloneJar check --console=plain
```

结果（最终）：

```text
> Task :docsCheck
docsCheck OK (version=26.14.5+26.2, active_docs=6)
> Task :flymetothemcoo-adapter-262:test
> Task :flymetothemcoo-adapter-262:check
> Task :flymetothemcoo-core:test
> Task :flymetothemcoo-core:check
BUILD SUCCESSFUL
```

- `-Xlint:all,-classfile -Werror` 编译零警告。
- 新增 `ProtocolBandwidthTest` 全部通过（含 zlib 与 MC `CompressionEncoder` 一致性测试）。
- 新增 `VehicleSimulationBenchmarkTest` 全部通过（含 `LatencyStats` 分位数确定性测试）。
- 既有 `DevHooksTest`、`PackZipLoaderTest`、`VehicleSimulationTest` 等全部通过。

## 4. Part A：100 实例服务端 tick 基准

### 4.1 测量方法

- **纯 core 物理**：JUnit `VehicleSimulationBenchmarkTest`，100 个 `VehicleSimulation`（50 AIR + 50 GROUND），活跃输入，60 tick 预热后连续采样 300 tick；样本为每次 100 实例步进的 `System.nanoTime()` 总耗时。
- **实时服务端**：
  - `bench baseline 60 300`：0 个载具，但强制加载与 100 实例时相同的 81 个 chunk，采样 300 tick；
  - `bench tick 100 60 300`：100 个真实代理实体 + 活跃输入，预热 60 tick 后连续采样 300 tick；
  - `VehicleRuntimeRegistry.tick` 由 `tickServer()` 内部首尾 `System.nanoTime()` 测量（含每 20 tick 的 scan 与 dirty store 分摊）；
  - **Full MC server tick** 由 `ServerTickEvents.START_SERVER_TICK` 到 `END_SERVER_TICK` 测量，覆盖整个服务端 tick（含世界随机 tick 与所有实体）。
- 两轮均在同一 JVM 会话内运行；服务端线程独占单核逻辑，客户端/其他进程未占用 CPU 峰值。

### 4.2 结果表（单位：ms/tick，n=300）

| 场景 | Min | Avg | P50 | P95 | P99 | Max |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 纯 core 物理（100 实例，JUnit） | 0.069 | **0.089** | 0.077 | 0.141 | 0.221 | 0.266 |
| 实时 0 载具 baseline — FlyMe `VehicleRuntimeRegistry.tick` | 0.002 | 0.005 | 0.003 | 0.014 | 0.027 | 0.069 |
| 实时 0 载具 baseline — Full MC server tick | 0.818 | 1.599 | 1.384 | 2.993 | 4.144 | 7.587 |
| **实时 100 实例 — FlyMe `VehicleRuntimeRegistry.tick`** | 0.100 | **0.229** | 0.178 | 0.523 | 0.696 | 1.127 |
| 实时 100 实例 — Full MC server tick | 1.063 | 1.834 | 1.626 | 3.288 | 5.956 | 7.686 |

### 4.3 达标判定与分相解析

- **铁律十一判定：PASS**。100 实例 FlyMe 总 tick **Avg 0.229 ms/tick < 1.0 ms/tick**；P95 0.523、P99 0.696 均低于 1.0。单次 `max=1.127 ms` 为 300 个样本中的 1 个离群点（GC/操作系统调度），不代表稳态。
- 100 实例相对 0 载具 baseline，Full MC server tick 平均仅 **+0.235 ms/tick**（1.599 → 1.834），说明 100 个真实代理实体与活跃物理对整体服务端 tick 的增量远低于 1 ms。
- **分相 profile（100 实例 × 300 tick = 30,000 vehicle-tick，最终运行）**：

| 阶段 | 每 vehicle-tick | 折算 100 实例 |
| :--- | ---: | ---: |
| `VehicleSimulation.step`（物理/地形采样/输入） | 0.975 µs | 0.0975 ms/tick |
| 代理实体写入 + 实例同步（`applyToEntity` + `syncInstance`） | 0.785 µs | 0.0785 ms/tick |
| HUD/遥测同步（`tickTelemetryAndHud`） | 0.220 µs | 0.0220 ms/tick |
| 分相合计 | **1.979 µs** | **0.198 ms/tick** |
| `VehicleRuntimeRegistry.tick` 全量（含 map 遍历、dirty store、scan 分摊） | — | **0.229 ms/tick** |

- **优化前后对比（同机、同 100 实例场景）**：

| 指标 | 优化前（13:13） | 优化后（13:24，最终） |
| :--- | ---: | ---: |
| FlyMe avg ms/tick | 0.326 | **0.229** |
| FlyMe P95 ms/tick | 0.917 | 0.523 |
| FlyMe P99 ms/tick | 1.947 | 0.696 |
| FlyMe Max ms/tick | 2.255 | 1.127 |

- **hot-path 修复内容**：
  1. 无 pilot 且无 tracking viewer 时跳过 `ProxyTelemetryPayload` 构建与 `LinkedHashSet` 构造（benchmark 中 100 个实例均无 viewer，原先每 2 tick 每实例产生一次对象分配）；
  2. `RUNTIMES` 改为 `Iterator` 原地遍历，去掉每 tick 的 `new ArrayList<>(...)` 快照数组。
- 最终运行开启了 dev-only 分相计时（每 vehicle-tick 额外 2 次 `System.nanoTime()`），上述 0.229 ms/tick 已包含该开销；测量结果仍低于 1 ms。

### 4.4 真实服务端日志摘录（最终运行，`build/t5-verify/t5-server-bench-final.log`）

```text
[13:24:17] [Server thread/INFO]: [bench] RESULT mode=baseline instances=0 warmup=60 sample=300
[13:24:17] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.002 avg=0.005 p50=0.003 p95=0.014 p99=0.027 max=0.069 ms/tick
[13:24:17] [Server thread/INFO]: [bench] Full MC server tick n=300 min=0.818 avg=1.599 p50=1.384 p95=2.993 p99=4.144 max=7.587 ms/tick
[13:24:17] [Server thread/INFO]: [bench] cleanup complete: proxies=0 instances=0 unforcedChunks=81 liveRuntimes=0
[13:24:25] [Server thread/INFO]: [bench] warmup complete, sampling 300 consecutive ticks (instances=100)
[13:24:40] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[13:24:40] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.100 avg=0.229 p50=0.178 p95=0.523 p99=0.696 max=1.127 ms/tick
[13:24:40] [Server thread/INFO]: [bench] Full MC server tick n=300 min=1.063 avg=1.834 p50=1.626 p95=3.288 p99=5.956 max=7.686 ms/tick
[13:24:40] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=0.975 us entityWrite=0.785 us telemetry=0.220 us total=1.979 us
[13:24:40] [Server thread/INFO]: [bench] cleanup complete: proxies=100 instances=100 unforcedChunks=81 liveRuntimes=0
```

### 4.5 devHooks 生产门控验证

同一 standalone jar，**不带** `-Dflymetothemcoo.devHooks=true` 启动（`build/t5-verify/server/t5-server-prod.log`）：

```text
[13:21:34] [Server thread/INFO]: Development hooks disabled (enable with -Dflymetothemcoo.devHooks=true).
[13:21:36] [Server thread/INFO]: Done (0.299s)! For help, type "help"

> /flymetothemcoo bench tick 1 60 300
Incorrect argument for command...tothemcoo bench tick 1 60 300<--[HERE]

> /flymetothemcoo bench baseline 60 300
Incorrect argument for command...tothemcoo bench baseline 60 300<--[HERE]

> /flymetothemcoo reload
Reloaded 4 vehicle definitions (errors=0, removed=0, proxiesRemoved=0, instancesRemoved=0).
```

证明生产构建中 `/flymetothemcoo bench ...` 完全不存在，正式 `reload` 正常。开发启动日志包含 `Dev benchmark hooks registered (bench commands gated by devHooks).`。

## 5. Part B1：真实 T2 磁盘 `.zip` 包资产分发

### 5.1 服务端资产清册（`serverAssets=8`）

服务端 `config/flymetothemcoo/packs/` 放置 2 个仅存在于磁盘的 zip 包，另含启动时生成的 2 个 legacy 定义（`bamboo_hopper`/`biplane`）；Manifest 共 8 个资产：

| 定义 ID | kind | 文件名 | 原始字节 |
| :--- | :--- | :--- | ---: |
| `t5pack:crimson_biplane` | model | `t5_crimson_biplane.bbmodel` | 38,515 |
| `t5pack:crimson_biplane` | texture | `t5_crimson_biplane_tex.png` | 12,080 |
| `t5pack:sky_hopper` | model | `t5_sky_hopper.bbmodel` | 51,297 |
| `t5pack:sky_hopper` | texture | `t5_sky_hopper_tex.png` | 56,743 |
| `flymetothemcoo:bamboo_hopper` | model | `bamboo_hopper.bbmodel` | 51,285 |
| `flymetothemcoo:bamboo_hopper` | texture | `bamboo_hopper.png` | 56,743 |
| `flymetothemcoo:biplane` | model | `biplane.bbmodel` | 38,470 |
| `flymetothemcoo:biplane` | texture | `biplane.png` | 12,080 |
| **合计** | | | **317,213** |

> 说明：`t5pack:sky_hopper` 纹理与 `bamboo_hopper.png` 字节相同，`t5pack:crimson_biplane` 纹理与 `biplane.png` 字节相同，因此客户端磁盘缓存按 SHA-256 去重后实际只有 7 个 `.bin` 文件（7 个唯一哈希覆盖 8 个 Manifest 资产条目）。

### 5.2 三场景总表（真实 Fabric 客户端连接）

| 场景 | ClientHello raw / zlib256 | Manifest raw / zlib256 | deltaAssets | deltaBytes（资产原始字节） | PackSync tick 数 | 峰值 bytes/tick | 峰值 KB/s（×20） |
| :--- | :--- | :--- | ---: | ---: | ---: | ---: | ---: |
| 冷首次加入（`knownHashes=0`） | 31 / 32 | 1,077 / 473 | 8 | 317,213 | **4** | **108,040** | **2,110.2** |
| 单包纹理编辑 + `reload` | — | 1,076 / 516 | 1 | 159 | **1** | 159 | 3.1 |
| 热重连（`knownHashes=7`，缓存覆盖全部 8 条） | 486 / 311 | 1,076 / 516 | 0 | 0 | 0 | 0 | 0 |

- 冷加入每 tick 发送 2 个资产（受 `MAX_ASSETS_PER_TICK=2` 限制），4 tick 内完成：50,595 / 108,040 / 108,028 / 50,550 字节；峰值 108,040 B/tick。
- 冷加入 4 tick 平均吞吐：317,213 B / 200 ms ≈ **1,548.9 KB/s**；峰值（单 tick 折算）**2,110.2 KB/s**。
- 单纹理编辑只发送变更的 1 个 PNG（159 字节），1 tick 完成；Manifest 重新下发 1,076 字节（zlib 516）。
- 热重连 `deltaAssets=0 deltaBytes=0`，无任何 `ModelDataPayload`；控制开销仅 ClientHello（486 raw / 311 zlib）+ Manifest（1,076 raw / 516 zlib）。

### 5.3 冷加入每个 `ModelDataPayload` 精确字节（真实磁盘资产）

| 定义 / 文件 | 资产字节 | payload 字节 | typeId 字节 | raw wire 字节 | zlib256 wire 字节 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `t5pack:crimson_biplane` / `t5_crimson_biplane.bbmodel` | 38,515 | 38,639 | 26 | 38,665 | 16,614 |
| `t5pack:crimson_biplane` / `t5_crimson_biplane_tex.png` | 12,080 | 12,205 | 26 | 12,231 | 12,214 |
| `t5pack:sky_hopper` / `t5_sky_hopper.bbmodel` | 51,297 | 51,411 | 26 | 51,437 | 7,028 |
| `t5pack:sky_hopper` / `t5_sky_hopper_tex.png` | 56,743 | 56,859 | 26 | 56,885 | 56,914 |
| `flymetothemcoo:bamboo_hopper` / `bamboo_hopper.bbmodel` | 51,285 | 51,410 | 26 | 51,436 | 7,013 |
| `flymetothemcoo:bamboo_hopper` / `bamboo_hopper.png` | 56,743 | 56,866 | 26 | 56,892 | 56,921 |
| `flymetothemcoo:biplane` / `biplane.bbmodel` | 38,470 | 38,583 | 26 | 38,609 | 16,597 |
| `flymetothemcoo:biplane` / `biplane.png` | 12,080 | 12,190 | 26 | 12,216 | 12,193 |
| **合计** | **317,213** | **318,163** | **208** | **318,371** | **185,494** |

- `.bbmodel` JSON 可压缩性高（约 13%～14% zlib 比）；`.png` 已压缩，zlib 后基本不变或略增（如 56,743 → 56,914）。
- raw/zlib 均不含最外层 packet id VarInt（约 1 字节）与长度前缀；对 KB/s 结论影响可忽略。

### 5.4 单纹理编辑 `ModelDataPayload`

| 定义 / 文件 | 资产字节 | payload 字节 | typeId 字节 | raw wire 字节 | zlib256 wire 字节 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `t5pack:sky_hopper` / `t5_sky_hopper_tex.png`（金色 64×64） | 159 | 274 | 26 | 300 | 236 |

### 5.5 客户端侧验证日志（最终运行）

```text
# 冷首次加入（空缓存）
[13:26:20] [Render thread/INFO]: [modelcache] sent ClientHello serverKey=724b1ccd18617152 knownHashes=0
[13:26:20] [Render thread/INFO]: [modelcache] manifest version=1796880342190 defs=4 assets=8 cacheHits=0 pendingDownload=8
... 8 个资产依次 applied ...
# 单包纹理修改 + reload
[13:27:03] [Render thread/INFO]: [modelcache] manifest version=1796880423484 defs=4 assets=8 cacheHits=7 pendingDownload=1
[13:27:03] [Render thread/INFO]: [modelcache] applied kind=texture def=t5pack:sky_hopper file=t5_sky_hopper_tex.png sha256=6e7abd24... bytes=159
# 热重连（缓存保留）
[13:27:31] [Render thread/INFO]: [modelcache] sent ClientHello serverKey=724b1ccd18617152 knownHashes=7
[13:27:31] [Render thread/INFO]: [modelcache] manifest version=1796880423484 defs=4 assets=8 cacheHits=8 pendingDownload=0
```

服务端对应日志：

```text
[13:26:20] [packsync] hello player=T5Pilot protocol=2 knownHashes=0 serverAssets=8 deltaAssets=8 deltaBytes=317213
[13:26:20] [packsync] tick player=T5Pilot assets=2 bytes=50595 queueRemaining=6
[13:26:20] [packsync] tick player=T5Pilot assets=2 bytes=108040 queueRemaining=4
[13:26:20] [packsync] tick player=T5Pilot assets=2 bytes=108028 queueRemaining=2
[13:26:20] [packsync] tick player=T5Pilot assets=2 bytes=50550 queueRemaining=0
[13:27:03] [packsync] reload player=T5Pilot removedDefs=0 deltaAssets=1 deltaBytes=159
[13:27:03] [packsync] tick player=T5Pilot assets=1 bytes=159 queueRemaining=0
[13:27:31] [packsync] hello player=T5Pilot protocol=2 knownHashes=7 serverAssets=8 deltaAssets=0 deltaBytes=0
```

## 6. Part B2：稳态运行网络带宽

### 6.1 周期性 payload 精确尺寸（`ProtocolBandwidthTest`）

| Payload | 方向 | payload 字节 | typeId 字节 | raw wire 字节 | zlib256 wire 字节 | 发送频率 |
| :--- | :--- | ---: | ---: | ---: | ---: | :--- |
| `ControlPayload`（驾驶输入） | C2S | 15 | 23 | 38 | 39 | 20 Hz（每 client tick 一次） |
| `HudPayload` | S2C | 21 | 19 | 40 | 41 | 10 Hz（`HUD_INTERVAL=2`） |
| `ProxyTelemetryPayload` | S2C | 46 | 31 | 77 | 78 | 10 Hz（每 tracking viewer） |
| `ProxyConfigPayload` | S2C | 97 | 28 | 125 | 126 | 仅 tracking 建立/重绑时 |
| `ProxyRemovePayload` | S2C | 1 | 28 | 29 | 30 | 仅移除时 |
| `GuiRequestPayload` | C2S | 视字符串而定（短 ID 约 20~60） | — | — | — | 仅 GUI 交互时 |
| `ManifestPayload`（2 定义/4 资产） | S2C | 518 | 24 | 542 | 323 | 入服/reload 时 |
| `ClientHelloPayload`（0 哈希） | C2S | 3 | 28 | 31 | 32 | 入服一次 |
| `ClientHelloPayload`（8 哈希） | C2S | 523 | 28 | 551 | 72 | 入服一次 |

### 6.2 实际发送/接收频率（实时探针）

`T5TrafficProbe` 在真实 Fabric 客户端骑乘 `t5pack:crimson_biplane` 时，200 client tick 窗口（9.95 s）实测：

```text
[t5probe] windowTicks=200 seconds=9.95 inputSent=200 inputHz=20.10 hudReceived=100 hudHz=10.05 telemetryReceived=100 telemetryHz=10.05 riding=true
```

- `VehicleInputSender` 每个 client tick 发送 1 个 `ControlPayload`，实测 20.10 次/s（窗口 9.95 s 略短于 10.00 s，代码层面为每 tick 一次、即 20 Hz 名义频率）。
- `VehicleRuntimeRegistry`/`VehicleRuntime` 的 HUD 与 ProxyTelemetry 均为每 2 tick 一次，实测 10.05 次/s，符合 ≤10 Hz 设计。

### 6.3 每驾驶员带宽与 100 驾驶员投影

按 raw wire 字节（含 typeId）计算，不含外层 packet id/VarInt 的 1~2 字节：

| 方向 | 组成 | 每驾驶员 |
| :--- | :--- | ---: |
| C2S | `ControlPayload` 38 B × 20 Hz | **760 B/s = 0.74 KB/s** |
| S2C | `HudPayload` 40 B × 10 Hz + `ProxyTelemetryPayload` 77 B × 10 Hz | **1,170 B/s = 1.14 KB/s** |
| 100 驾驶员合计 | C2S | **74.2 KB/s** |
| 100 驾驶员合计 | S2C | **114.3 KB/s** |

> 说明：S2C 的 1.14 KB/s 为“每驾驶员仅被自己追踪”的基线；若 100 台车各自周围另有 N 个观察者，`ProxyTelemetryPayload` 按观察者数量线性增加（每观察者 770 B/s）。`ProxyConfigPayload` 只在 tracking 建立时一次性发送（125 B），不进入稳态预算。
>
> 若把 `ControlPayload` 的 zlib256 39 B 计入（压缩后仍小于 256 时仅加 1 字节 framing），C2S 为 780 B/s；S2C 按 zlib 41+78=119 B×10=1,190 B/s；差异 <2%，不影响结论。

## 7. 瓶颈与 Phase 3/5 建议

1. **服务端物理与代理写入均不是瓶颈**：100 实例分相合计仅 1.979 µs/vehicle-tick（约 0.198 ms/tick），`VehicleRuntimeRegistry.tick` avg 0.229 ms/tick，距离 1 ms 预算有约 4.3 倍余量。Phase 3 移植正式 IA `AircraftEntity` 后可沿用同一基准命令复测。
2. **偶发 max 离群点**：最终 100 实例 FlyMe max 1.127 ms（300 样本中 1 次），与 GC/OS 调度有关；P99 0.696 ms 已证明稳态。Phase 5 若要求更严格的 tail latency，可再拆分 `scan()` 分摊（当前每 20 tick 一次、遍历服务器全部实体）并考虑用实例 ID 索引替代实体遍历。
3. **代理实体本身的原版 tick 成本**：Full MC server tick 100 实例比 0 载具高约 0.235 ms/tick（含实体 tick、区块强制加载、世界 tick），仍远低于 1 ms；Phase 5 的 100 实例最终验收应使用同样口径（0 载具 baseline 与 100 实例同 chunk 加载条件）。
4. **资产分发峰值是短时突发**：冷加入 4 tick 内平均约 1.55 MB/s、峰值约 2.11 MB/s（单客户端），受 `256 KiB/tick` 与 `2 assets/tick` 双重限速；Phase 5 若引入 100 客户端同时冷加入，需按“每客户端队列 + 服务器总带宽”做排队/错峰，单个 5 Mbps 客户端在峰值 2.11 MB/s 下会短暂受限，但 4 tick 后回到稳态。
5. **纹理资产压缩收益低**：`.png` 已压缩，zlib 后几乎不缩小（甚至 +171 B），资产分发预算应以原始 PNG 字节为主；`.bbmodel` 可压缩到约 13%～14%，是冷加入原始字节的主要部分（两个磁盘包模型 raw 89,812 B、zlib 后约 23,642 B）。
6. **稳态网络预算充足**：每驾驶员 C2S 0.74 KB/s、S2C 1.14 KB/s，100 驾驶员合计约 188.5 KB/s，远低于常规服务器带宽；主要增长项是观察者数量触发的 ProxyTelemetry 扇出，Phase 3 可在实体追踪范围内按距离/可见性做 LOD 降级（HUD/遥测降频）以进一步压缩。

## 8. 复现命令

### 8.1 JUnit 纯 core 与协议带宽

```text
./gradlew :flymetothemcoo-core:test --tests "dev.flymetothemcoo.core.VehicleSimulationBenchmarkTest" --console=plain
./gradlew :flymetothemcoo-adapter-262:test --tests "dev.flymetothemcoo.adapter262.net.ProtocolBandwidthTest" --console=plain
```

测试 stdout 会写入 `flymetothemcoo-core/build/test-results/test/TEST-*.xml` 与
`flymetothemcoo-adapter-262/build/test-results/test/TEST-*.xml` 的 `<system-out>`。

### 8.2 实时服务端 100 实例基准（devHooks）

```text
cd build/t5-verify/server
java -Xmx3G -Dflymetothemcoo.devHooks=true -cp "$(cat ../loader-classpath.txt);$(cat ../server-libraries-classpath.txt)" \
  net.fabricmc.loader.impl.launch.server.FabricServerLauncher nogui

python ../rcon.py "flymetothemcoo bench baseline 60 300"
python ../rcon.py "flymetothemcoo bench tick 100 60 300"
python ../rcon.py "stop"
```

生产门控复验：去掉 `-Dflymetothemcoo.devHooks=true` 重启后执行
`python ../rcon.py "flymetothemcoo bench tick 1 60 300"`，应返回 `Incorrect argument for command...`。

### 8.3 真实磁盘 zip 资产同步（冷/热/重载）

```text
cd build/t5-verify/client
java -Xmx2G -Dfabric.gameJarPath.client=C:/Users/Aliot/.gradle/caches/fabric-loom/26.2/minecraft-client.jar \
  -Dflymetothemcoo.devHooks=true -Dflymetothemcoo.t5probe=true \
  -cp "$(cat ../fabric-client-classpath.txt)" net.fabricmc.loader.impl.launch.knot.KnotClient \
  --username T5Pilot --version 26.2 --gameDir . --assetsDir "$(cat ../assets-dir.txt)" \
  --assetIndex 26.2-32 --accessToken 0 --quickPlayMultiplayer 127.0.0.1:25567
```

- 冷加入：启动前删除 `client/config/flymetothemcoo/cache`；
- 单包修改：替换 `server/config/flymetothemcoo/packs/t5_sky_hopper.zip` 内
  `textures/t5_sky_hopper_tex.png` 为 64×64 金色 PNG（159 B），执行
  `python ../rcon.py "flymetothemcoo reload"`；
- 热重连：保留 `client/config/flymetothemcoo/cache/724b1ccd18617152/*.bin` 后重启客户端。

### 8.4 清理

- 通过 RCON `/stop` 关闭全部服务端；`kill_shell` 关闭全部客户端 JVM；
- 最终 `netstat -ano | grep -E "25567|25577" | grep LISTEN` 无输出；
- 所有临时运行目录、日志、zip 包均在 `build/t5-verify/`（`.gitignore` 已忽略），仓库工作区仅保留本证据文档与代码/测试改动。

## 9. 结论摘要

- **100 实例 FlyMe 服务端 tick：Avg 0.229 / P95 0.523 / P99 0.696 ms/tick，满足 < 1.0 ms/tick**；分相物理 0.975 µs + 代理写入 0.785 µs + 遥测 0.220 µs / vehicle-tick。
- **纯 core 100 实例物理：Avg 0.089 ms/tick**（远低于 CI 保护阈值 5 ms）。
- **冷加入 8 资产：317,213 raw 资产字节 / 4 tick；每 tick 50,595–108,040 B，峰值约 2,110 KB/s；Manifest raw 1,077 B（zlib 473 B）**。
- **单包纹理编辑 reload：1 资产 / 159 B / 1 tick**；**热重连：deltaAssets=0、deltaBytes=0**，仅 486 B ClientHello（zlib 311）+ 1,076 B Manifest（zlib 516）。
- **每驾驶员稳态：C2S 0.74 KB/s、S2C 1.14 KB/s；100 驾驶员合计约 C2S 74.2 KB/s / S2C 114.3 KB/s**。
- 热路径修复使 100 实例 avg 从 0.326 降至 0.229 ms/tick、P99 从 1.947 降至 0.696 ms/tick；无行为回归，全部单测通过。
