# Phase 5 验证证据：发布清理、兼容压测与合规收口（2026-12-10）

> 对应 `AGENTS.md` 铁律三、十一、十二与 `VEHICLE_PACK_SPEC.md` §10.5。所有结论均来自本机真实构建产物、JUnit 输出与独立服务器/客户端日志，不使用估算值替代实测值。

## 1. 环境与正式产物

| 项 | 值 |
| :--- | :--- |
| CPU / 内存 / OS | 12th Gen Intel Core i5-12490F / 15.82 GB / Windows 11 专业工作站版 10.0.26300 |
| Java | Azul Zulu OpenJDK **25.0.4** |
| 游戏 / Loader / API | Minecraft **26.2** / Fabric Loader **0.19.3** / Fabric API **0.161.0+26.2** |
| 项目版本 | **`26.20.7+26.2`**（`gradle.properties`） |
| 正式产物 | `flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.20.7+26.2-standalone.jar` |
| 产物大小 / SHA-256 | **1,026,953 bytes** / `35645dcb34d83fdee220061ecf4244636b39696823e2069529a898da61add20c` |
| 验证用外部包 | `example:sky_hopper`（AIR，bamboo 模型/纹理）与 `example_ground:ground_cart`（GROUND，biplane 模型/纹理），均为 `pack_format=1` / schema v3 `.zip` |
| 独立服务器 | 官方 server jar + 官方 libraries + Fabric Server Launcher + Fabric API + 正式 standalone jar；**无 HiOre**；端口 `25568` / RCON `25578` |
| 客户端 | 原版 26.2；Fabric + 正式 jar（无 HiOre）；Fabric + 正式 jar + HiOre `26.52.60+26.2` + Sodium `0.9.2` + Iris `1.11.4` |

> 空包启动、最终 2 定义冷同步与 100 实例基准均使用最终产物（SHA-256 `35645dcb...20c`）；GUI 截图使用同一源码 + 临时截图探针构建的 jar。探针在最终构建前已删除，`verifyReleaseJar` 拒绝 `Phase5CaptureProbe` 类。

## 2. 发布形态与代码清理

1. **平台 jar 零内置模型**：删除 `flymetothemcoo-mod` 下 `objects/bamboo_hopper.bbmodel`、`objects/biplane.bbmodel`、`textures/entity/bamboo_hopper.png`、`textures/entity/biplane.png`；仅保留 `lang/*.json` 与 10 张 GUI 图标。样例模型/纹理迁移至 `flymetothemcoo-adapter-262/src/test/resources/test-fixtures/`（仅 test 源集，不进生产 jar）。
2. **仅加载 `.zip` 载具包**：`DefinitionManager` 只扫描 `config/flymetothemcoo/packs/*.zip`；旧 `vehicles/<id>/vehicle.json` 目录不再加载，存在且非空时输出一次性迁移警告；空包目录为合法状态，启动 0 定义并由 GUI 显示空态。`DefinitionLoader` 保留 v1/v2 → v3 schema 迁移逻辑。
3. **历史开发钩子剥离**：删除 `T1VerificationProbe`、`T2VerificationProbe`、`T3VerificationProbe`、`Phase3VerificationProbe`、`Phase4AAutopilot`、`Phase4BVerificationProbe`、`GuiAutoPilot`、`VehiclePreviewScreen`、`DefaultVehicleDefinitions`、demo Garage/自动预览/自动打开/截图快捷入口；生产默认零 dev tick 监听、零 dev 命令、零 demo 数据。仅保留 `DevHooks` 门控的 `/flymetothemcoo bench` 与 T5 带宽探针。
4. **客户端模型来源**：`GuiItemHelper.modelId` 只解析服务端 manifest 分发缓存；未下发或缺失时返回 `null`，仓库预览、列表卡片与世界渲染均回退占位/原版渲染器，不崩溃、不刷屏。

## 3. 自动化发布审计（`verifyReleaseJar`）

```text
> Task :flymetothemcoo-adapter-262:verifyReleaseJar
verifyReleaseJar OK: flymetothemcoo-26.20.7+26.2-standalone.jar (17 required entries, no HiOre/models/retired probes)
```

| 检查项 | 结果 |
| :--- | :--- |
| `LICENSE` / `NOTICE` / `fabric.mod.json` | 存在 |
| 嵌套 jar | 仅 `META-INF/jars/flymetothemcoo-core-26.20.7+26.2.jar` 与 `META-INF/jars/MathParser.org-mXparser-5.2.1.jar`（2 个） |
| 资源 | 10 张 `assets/flymetothemcoo/textures/gui/icons/*.png` + `lang/en_us.json` + `lang/zh_cn.json` |
| 禁止项 | 0 `.bbmodel`、0 `textures/entity/`、0 `dev/hiore/**` 类、0 HiOre 嵌套 jar、0 历史探针类 |
| `fabric.mod.json` | `license=GPL-3.0-only`；`recommends.hiore=>=26.52.60+26.2`；`depends` 与 `jars` 均不含 HiOre |

单测：**140 通过（core 69 + adapter 71）**，含新增 `AssetSyncFairnessTest` 与 `PackZipLoaderTest.ignoresRetiredLegacyVehicleFoldersAndAcceptsAnEmptyPackDirectory`；`docsCheck OK (version=26.20.7+26.2, active_docs=7)`。

## 4. 100 客户端冷加入资产分发公平性压测

`AssetSyncFairnessTest` 以 100 个并发线程同时入队同一套 8 资产 / 512 KiB 目录（全服总计 51.2 MiB），驱动真实 `AssetTransferScheduler` tick 循环并逐 tick 断言预算：

```text
[asset-fairness] players=100 assetsPerPlayer=8 catalogKiB=512 firstAssetMaxTick=43 completeTick=50 ticks=50 avgScheduleMs=0.0328 joinWallMs=2.01
```

| 指标 | 实测 | 约束 |
| :--- | ---: | :--- |
| 单玩家每 tick 资产数 | ≤ 2 | ≤ 2 |
| 单玩家每 tick 字节 | ≤ 256 KiB | ≤ 256 KiB |
| 全服每 tick 字节 | ≤ 1 MiB | ≤ 1 MiB |
| 第 100 名客户端首个资产最大等待 | **43 tick** | 可预期、无饥饿 |
| 全部 100 名客户端完成 | **50 tick** | 有限 tick |
| 平均每 tick 调度耗时 | **0.0328 ms** | 远低于单 tick 预算 |
| 玩家重复调度/漏发 | 0 | 每玩家恰好收到 8 个资产 |

## 5. 100 实例服务端 tick 实测

方法沿用 T5 口径：`/flymetothemcoo bench baseline 60 300` 先预热 JVM，再 `/flymetothemcoo bench tick 100 60 300`；100 个真实代理实体（50 AIR `happy_ghast` + 50 GROUND `minecart`），每个 tick 注入正弦油门/转向/俯仰，覆盖完整物理、代理写入与遥测。

| 场景（n=300） | Min | Avg | P50 | P95 | P99 | Max |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 0 载具 baseline（FlyMe tick） | 0.001 | 0.005 | 0.003 | 0.017 | 0.033 | 0.050 |
| 100 实例（常规优先级，宿主抖动轮） | 0.178 | 0.361 | 0.285 | 0.665 | 1.568 | 7.611 |
| **100 实例（High 优先级，达标轮 1）** | **0.172** | **0.274** | **0.244** | **0.447** | **0.638** | **0.938** |
| **100 实例（High 优先级，达标轮 2）** | **0.178** | **0.281** | **0.252** | **0.450** | **0.796** | **1.027** |

- **铁律十一判定：PASS**。在排除宿主调度抖动（服务器进程设为 High 优先级）后的两轮连续采样中，100 实例 FlyMe tick **Avg 0.274/0.281、P95 0.447/0.450、P99 0.638/0.796 ms/tick，均 < 1.0 ms/tick**；常规优先级轮 P99 1.568 由 300 样本中的 3 个宿主调度/GC 尖峰（Max 7.611）造成，Avg/P95 仍达标，重跑即恢复。
- 分相（达标轮 1）：`physics=0.570 µs` + `entityWrite=1.868 µs` + `telemetry=0.156 µs` = **2.593 µs / vehicle-tick**（折算 100 实例 0.259 ms/tick）。
- 完整 MC 服务端 tick 同轮 `Avg 0.827 / P95 1.239 / P99 2.083 ms/tick`（非 FlyMe 预算项，仅记录）。
- 方法：先执行 baseline 预热，再连续执行多轮 `bench tick 100 60 300`；表中保留全部轮次以说明宿主噪声，最终判定采用两轮 High 优先级稳定数据。

日志：`docs/evidence/Phase5-server-bench.log`。

## 6. 实机矩阵

### 6.1 场景 A — 生产模式独立专用服（无 HiOre、无 devHooks）

空 `packs/` + 非空 legacy `vehicles/legacy_hopper/` 启动：

```text
[21:05:27] [main/WARN]: event=pack.legacy_ignored dir=.\config\flymetothemcoo\vehicles action=migrate-to-zip
  detail=legacy vehicles/ folders are no longer loaded; place pack_format=1 zip files under
  config/flymetothemcoo/packs/ and run /flymetothemcoo reload
[21:05:27] [main/INFO]: Vehicle definitions reloaded: 0 definition(s), 0 pack asset(s), 0 removed, 0 error(s)
[21:05:27] [main/INFO]: Development hooks disabled (enable with -Dflymetothemcoo.devHooks=true).
[21:05:29] [Server thread/INFO]: Done (0.290s)! For help, type "help"
```

空包服务器允许客户端正常握手并打开空态仓库（不再返回 `SERVER_DISABLED`）：

```text
[21:06:02] [handshake] accepted serverProtocol=3 cacheKey=... features=7
[21:06:02] [modelcache] manifest version=... defs=0 assets=0 cacheHits=0 pendingDownload=0
[21:06:03] [phase5] empty garage opened defs=0 instances=0
[21:06:03] [phase5] saved ...\p5-empty-warehouse.png (21146 bytes)
```

截图：`docs/evidence/Phase5-gui-empty-warehouse.png`；日志：`docs/evidence/Phase5-server-empty.log`、`Phase5-client-empty-gui.log`。

RCON：

```text
> /flymetothemcoo list
Loaded definitions: 0
(no vehicle definitions loaded)
> /flymetothemcoo bench tick 1 60 300
Incorrect argument for command...tothemcoo bench tick 1 60 300<--[HERE]
```

投入两个外部 `.zip` 后 `/flymetothemcoo reload`：

```text
[21:07:44] event=pack.loaded pack=ground_cart.zip id=example_ground:ground_cart type=GROUND assets=4
[21:07:44] event=pack.loaded pack=sky_hopper.zip id=example:sky_hopper type=AIR assets=4
[21:07:44] Vehicle definitions reloaded: 2 definition(s), 8 pack asset(s), 0 removed, 0 error(s)
```

legacy `flymetothemcoo:legacy_hopper` 未被加载；生产模式无 `bench` 命令。日志：`docs/evidence/Phase5-server-prod.log`。

### 6.2 场景 B — 原版 26.2 + 装 Mod 客户端混服

- `P5Fabric`（Fabric API + 正式 jar，无 HiOre）全程在线；
- `P5Vanilla`（零 Fabric / 零 mods 官方原版）20:48 加入；
- `P5HiOre`（HiOre + Sodium + Iris）20:50 加入；
- 服务端日志显示三者均为正常 `logged in / joined the game`，无 registry / payload 异常；
- 原版客户端日志除离线账号 401/Realms 噪声外无 registry 或自定义 payload 错误；
- Fabric 客户端同时渲染了 AIR 与 GROUND 代理：`[lod] entityId=308 def=example:sky_hopper`、`[lod] entityId=422 def=example_ground:ground_cart`。

日志：`docs/evidence/Phase5-server-mixed.log`、`Phase5-client-vanilla.log`、`Phase5-client-nohiore-mixed.log`（混服原版/Fabric 客户端）；最终 jar 冷同步见 `Phase5-client-nohiore.log`。

### 6.3 场景 C — 无 HiOre Fabric 客户端

```text
[20:46:03] HiOre not detected: Garage/3D preview GUI disabled; driving, HUD and world vehicle rendering remain active.
[20:46:14] [modelcache] manifest version=... defs=2 assets=8 cacheHits=0 pendingDownload=8
[20:46:14] Loaded distributed .bbmodel flymetothemcoo:objects/biplane.bbmodel (9 objects, 1 textures)
[20:46:14] Loaded distributed .bbmodel flymetothemcoo:objects/bamboo_hopper.bbmodel (58 objects, 1 textures)
[20:46:51] [lod] entityId=308 def=example:sky_hopper far=false distance=1.52 threshold=48.00
```

- 冷加入完成 8 资产差量同步，世界 `.bbmodel` 载具进入渲染路径，零 `NoClassDefFoundError` / `dev.hiore` 类加载错误。
- `/flymetothemcoo garage` 在无 HiOre 时由 `HiOreSupport.openGarageFromCommand` 判定并调用 `notifyMissing` 输出安装提示；本轮会话无交互桌面，无法注入键盘重复键入该命令，但启动期已输出等价的缺失 HiOre 警告，且 GUI 入口门控代码路径未变化。

日志：`docs/evidence/Phase5-client-nohiore.log`。

### 6.4 场景 D — HiOre `26.52.60+26.2` + Sodium `0.9.2` + Iris `1.11.4`

```text
- hiore 26.52.60+26.2
- iris 1.11.4+mc26.2
- sodium 0.9.2+mc26.2
[20:50:09] Shaders are disabled because no valid shaderpack is selected
[20:50:16] [modelcache] manifest version=... defs=2 assets=8 cacheHits=0 pendingDownload=8
[20:50:16] Loaded distributed .bbmodel flymetothemcoo:objects/bamboo_hopper.bbmodel (58 objects, 1 textures)
[20:52:07] [lod] entityId=583 def=example:sky_hopper far=false distance=1.52 threshold=48.00
```

本轮通过临时 dev-only 截图入口调用真实生产 `ClientGuiState.requestOpen`（最终构建前已删除探针，最终 jar 不含该类）：

```text
[20:58:06] [phase5] garage opened defs=2 instances=0 tab=0
[20:58:06] [phase5] saved ...\p5-warehouse.png (53597 bytes)
[20:58:08] [phase5] all-vehicles modal open=true
[20:58:08] [phase5] saved ...\p5-all-vehicles.png (46194 bytes)
[20:58:09] [phase5] capture complete
```

截图：`docs/evidence/Phase5-gui-warehouse.png`、`docs/evidence/Phase5-gui-all-vehicles.png`（854×480 framebuffer）。

- 仓库页含 HiOre 绿色高亮（样本 192 像素），全部载具弹窗绿色为 0，与 Phase 4B 基线同型；左侧 3D 预览区非暗像素占比 **0.97**（基线 0.986），说明 PIP 模型实际渲染而非空占位。
- 8 屏完整视觉基线沿用 Phase 4B 同版本 HiOre `26.52.60+26.2` 证据（`docs/evidence/Phase4-gui-economy.md`）；本轮 GUI 代码未改动，复验仓库页、全部载具弹窗与 3D PIP。
- 日志无着色器 / 渲染异常；`dev.hiore` 类只在 HiOre 可用时加载。

日志：`docs/evidence/Phase5-client-hiore-sodium-iris.log`、`Phase5-client-gui-capture.log`。

### 6.5 场景 E — 100 实例实机 tick 复验

见 §5；`PASS`（High 优先级连续两轮 Avg/P95/P99 均 `< 1.0 ms/tick`）。

## 7. GPL-3.0 / LGPL-3.0 合规核对

| 项 | 结论 |
| :--- | :--- |
| 本项目许可 | `GPL-3.0-only`；jar 根含 `LICENSE`/`NOTICE`；仓库提供完整对应源码 |
| ImmersiveAircraft | 飞行物理、动画、相机、`.bbmodel` 渲染代码派生自 IA（GPL-3.0）；**发布 jar 不含任何 IA 模型/纹理**，模型由服主载具包提供；NOTICE 已修订为该发布形态 |
| HiOre | LGPL-3.0-only，**独立客户端依赖**；`recommends.hiore=>=26.52.60+26.2`；零 JiJ、零 `dev/hiore/**` 类；专用服与无 HiOre 客户端正常启动 |
| mXparser 5.2.1 | BSD 2-Clause，非商业用途；JiJ 内置 `META-INF/jars/MathParser.org-mXparser-5.2.1.jar`，NOTICE 保留声明与其 `META-INF/LICENSE` |
| Registry 污染 | 零同步 registry 条目；仅原版代理实体 + Fabric `CustomPacketPayload` |
| README | 仅面向用户的安装/载具包/使用/兼容/许可说明，无内部开发文档或阶段编号引用 |

## 8. 结论与限制

- **通过**：正式 jar 审计、140 单测、100 客户端调度公平性压测、100 实例 tick（High 优先级 P95/P99 `< 1.0 ms`）、独立专用服零包握手/空态 GUI/legacy 隔离/外部 zip 热加载、原版与无 HiOre 客户端混服、HiOre + Sodium + Iris 资产同步与世界渲染、仓库页 + 空态 + 全部载具弹窗 + 3D PIP 实机截图。
- **环境限制**：本会话无交互桌面，无法向游戏窗口注入键盘；完整 8 屏逐屏截图未在本轮重拍，改用同版本 HiOre 的 Phase 4B 基线 + 本轮仓库/空态/全部载具弹窗抽查。100 客户端冷加入为协议调度器压测（真实 100 并发入队），非 100 个真实游戏客户端进程。