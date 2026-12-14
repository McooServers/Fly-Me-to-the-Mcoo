# PLAN.md — Fly Me to the Mcoo 进度与路线图

> 维护规则：
> 1. 本文件是**唯一活态进度事实源**，原地覆写；完成项只保留单行摘要，不写流水账。
> 2. 任意时刻仅展开 1 个 Active 阶段；其余阶段保持单行概览。
> 3. 不重复粘贴 D1–D17 决策表与历史调研（见 `REQUIREMENTS.md` §9 与 `docs/archive/FEASIBILITY.md`）。
> 4. 任何验证结论均须附 `docs/evidence/` 可复核证据。

---

## 1. 当前状态

- **日期**：2026-12-14
- **当前版本**：`26.44.86+26.2`（唯一事实源 `gradle.properties`。HiOre 依赖 **`26.53.62+26.2`**）
- **健康度整改**：`26.44.85+26.2` 完成批次 A：R-06 HiOre 最低版本安全降级、R-07 客户端渲染异常兜底、R-08 协议字符串上限、R-09 代理姿态写入收口、R-11 ImmersiveAircraft 共存检测、R-12 ClientHello 限频、R-16 `fabric-api` 最低版本；同版本批次 B 完成 R-05 核心生命周期测试护栏，并将 R-10 `DefinitionLoader` 按段拆为 5 个包级 Reader（`AirPhysicsSolver` 保持不动，R-10 记为部分完成）；`26.44.84+26.2` 已完成 R-01 服务端 tick 单载具故障隔离、Gradle 10 弃用警告修复与 `AGENTS.md`/`REQUIREMENTS.md` 事实源同步。审计与验证见[健康度审计报告](docs/evidence/health-audit-2026-12-14.md)。**R-03 已在 `26.44.86+26.2` 修复并达标**：50/50 两轮 Avg **0.890 / 0.679**、100 全 AIR 两轮 **0.966 / 0.602 ms/tick**；`physics` 降至 4.884–7.996 µs、`entityWrite` 降至 0.461–0.815 µs，碰撞/轴计数与修复前逐项一致。同机 26.20.7 对照为 0.960–1.008 ms/tick，修复后已恢复并优于其 50/50 水平。方案、JFR 与原始日志见 [R03 性能修复证据](docs/evidence/R03-perf-fix-26.44.86.md)；修复前基线保留在 [R03 性能复测](docs/evidence/R03-perf-recheck-26.44.85.md)。
- **载具包命名**支持中文 ZIP 文件名。现有英文包仍可加载，本地同步要求见 `AGENTS.md` §6.4，验证见[中文包名实测](docs/evidence/chinese-pack-names.md)。
- **航天器**支持悬停、正反推、横移、制动、特技机身轴、中轴涡流、速度灯及模型第一人称隐藏。已修正原生飞控许可、独立速度目标和附属仲裁。见[航天器验证](docs/evidence/spaceship-local.md)。
- **当前阶段**：**Phase 5 — 发布清理、兼容压测与合规收口（已完成）**；Wave 4 民用航空适配与 Playtest Round 7–8 修复已完成，下一阶段 Phase 6 待启动
- **定位策略**：Stage 0、Phase 1–4 与 **Phase 5**（平台 jar 零内置第三方模型、仅加载 `packs/*.zip`、剥离历史开发探针、100 实例 tick 与 100 客户端冷加入压测、四端发布矩阵与 GPL/LGPL 合规审计）均已通过单测与实机验收，证据见 `docs/evidence/Phase5-release-verification.md`。
- **双线并行边界**：
  - **FlyMe 侧（当前主线）**：Phase 5 已收口。发行附件包括安装 JAR、独立 API JAR 及其源码和 Javadoc、完整对应源码和三个独立示例载具包。附属接入见 [API 1.2 指南](docs/wiki/Flight-Control-API.md)。下一步进入 **Phase 6**（`GROUND` 地面载具解析器与独立示例载具包）。
  - **HiOre 侧（已完成发版）**：HiOre `26.53.62+26.2` 已发版并接入，在 E1–E6（`OreBox`/`FitPolicy.CONTAIN`/`OreModal` 多层自定义弹窗/`OreItemSlot` 单数与 ARGB 着色/`OreIconButton`+外部纹理/`HiOreScreenRegistry`+`OreModSwitcherDrawer`）基础上修复被动 `POINTER_MOVE` 悬停同步、`OreInteractive` 首帧禁用闪烁并新增每场景 `preferredGuiScale(int)`。
- **发行范围**：`26.44.83+26.2` 新增中文 ZIP 文件名支持，公开示例包提供中文落地文件名。安装包、开发构件、对应源码和示例载具见 [GitHub Releases](https://github.com/McooServers/Fly-Me-to-the-Mcoo/releases)。
- **固定翼起降**：`26.41.78+26.2` 支持载具包分别设置起飞滑跑与落地刹车距离。日蚀标称全刹 45 格，五架固定翼螺旋桨机以接地速度和轮刹减速度重新调校。七包装载、跑道测量与垂直起飞回归见[固定翼跑道测试](docs/evidence/fixed-wing-runway.md)。
- **翼尖尾迹**：在装 mod 客户端按历史飞行轨迹生成翼尖凝结雾。`26.42.79+26.2` 增强白度与厚度，卷绕并入下游扩散的雾迹。低高速实机截图、旧版服务端和 Sodium/Iris 回归见[翼尖尾迹验证](docs/evidence/wingtip-wake.md)。

---

## 2. 总体路线图

### 前期技术验证（PoC）
- [x] **Stage 0.1 — 前期调研与需求冻结**：IA 1.21.1/26.2 分支、HiOre、MC 26.2/Fabric API 核对，D1–D17 确认（2026-11-30 ~ 2026-12-02）。
- [x] **Stage 0.2 — 技术验证收尾**：G1–G5 与 T1–T5 全部通过并在 `docs/evidence/` 留存可复核实机证据（2026-12-09 ~ 2026-12-10），PoC 正式收口退出。

### 通用载具平台化开发（PoC 退出后全面启动）
- [x] **Phase 1 — 平台规格冻结**：落档 `VEHICLE_PACK_SPEC.md` v1.0（五版本独立矩阵、1 包 1 载具 `pack_format=1`、JSONC + IA `VehicleData` 26 键 schema v3、协议 v3、SavedData v3、IA 26.2 类映射表、第三方载具包许可边界与 `elytra_flight_simulator` 软兼容契约，2026-12-10）并纳入 `docsCheck`；`GUI_DESIGN_MAPPING.md` 与 `HIORE_GUI_EXTENSION_REQUIREMENTS.md` 已先行落档。
- [x] **Phase 2 — 载具包引擎与资产分发层**：按 `VEHICLE_PACK_SPEC.md` §2–§6 落地 `pack_format=1` + `vehicle.jsonc` schema v3（含 26 键 IA `VehicleStat`、`lang/*.json` 与 v1/v2 迁移）、`PackSecurity` 全部上限、D13 收藏清理、版本化协议 `flymetothemcoo:v3/*`、全服 SHA-256 去重 `AssetDataPayload`、单人 256 KiB + 全服 1 MiB/tick 轮转双限速与 `serverCacheKey` 隔离缓存；通过 72 单测、6 场景双端/原版/v2 兼容实机与六类负面包隔离验收（`docs/evidence/Phase2-pack-engine.md`，2026-12-10）。
- [x] **Phase 3 — 完整移植 IA 核心（替换自造物理）与多模型渲染**：落地纯 Java `VehiclePhysicsSolver`（`AIRPLANE`/`AIRSHIP`/`ROTORCRAFT`/`QUADCOPTER` 四类 `flight_profile` + 26 键 `VehicleStat` + 加力 + `altitude.max_y` + `GROUND` 占位）、SavedData v3 实例 `toggles`/`stats` 持久化与自愈、`McooFlightSimCompat`（`elytra_flight_simulator`）软兼容 API、17 变量 `BBAnimationVariables` + `ModelPartRenderHandler`、`model.lod_distance` 驱动 `lod0`/`lod1` 与数据驱动相机/`MouseFlight`；通过 98 单测、Sodium 0.9.2 + Iris 1.11.4、跨重启持久化、统一碰撞箱回归与官方原版 26.2 实机验收（`docs/evidence/Phase3-ia-core.md`，2026-12-10）。
- [x] **Phase 4 — 平台级 8 屏机库 GUI、经济与安全收口**：**Wave 4A**（背包 `#tag`/多物品红绿校验与原子扣料、`fuel_value` 多燃料、GUI 令牌桶/`requestId` 30 s 去重/`Control` 25/s 限频、20 项 `ResultCode` 与正式 OP level 2 命令，`docs/evidence/Phase4A-economy-security-op.md`）；**Wave 4B**（HiOre `26.52.60+26.2`、仓库/设置/关于 3 页 + 全部载具/收藏/解锁/维护/统计 5 弹窗、8 屏 1:1 布局、二层 `OreModal` 堆叠、红绿物品槽、搜索/类型过滤、跨 Mod 切换抽屉、ClientSettings 与原地刷新，`docs/evidence/Phase4-gui-economy.md`）。
- [x] **Phase 5 — 兼容压测与正式发布**：平台 jar 零内置模型、仅 `packs/*.zip` 加载、历史探针剥离、100 实例 tick 与 100 客户端冷加入公平性压测、`standaloneJar` 四端实机矩阵与 GPL/LGPL 发布审计（`docs/evidence/Phase5-release-verification.md`，2026-12-10）。
- [ ] **Phase 6 — 生态扩展**：`GROUND` 地面载具解析器与操控物理、独立示例载具包与 `vehicle.example.jsonc` / `schema/vehicle.schema.json`。

---

## 3. 已完成的前期技术验证（Stage 0）与最新阶段（Phase 5）

### 3.1 Stage 0 技术验证收口总览（G1–G5 + T1–T5 全部通过）

| ID | 验证项 | 状态 | 可复核证据与真实结论 |
| :--- | :--- | :--- | :--- |
| G1 | 空 mod 服务端 + 原版 26.2 客户端进服 | done | `docs/evidence/G1-server-start.log`、`G1-build.txt`；零同步 registry 污染，原版客户端正常登录游玩 |
| G2 | 代理实体 + 单驾驶员 + owner-only + 红/黄发光 | done | `docs/evidence/G2-proxy.md`；幼年快乐恶魂（红）/矿车（黄）隔离、NBT 锁定与服务端 `UseEntityCallback` 校验通过 |
| G3 | `.bbmodel` 世界渲染 + HiOre `OreModelPreview` PIP + Sodium/Iris | done | `docs/evidence/G3-render.md`；HiOre `26.45.52+26.2` 落地 `OreModelPreview` + `setChromeVisible(false)`；Sodium 0.9.2 + Iris 1.11.4、mXparser 动画与 48 格 LOD 实机通过 |
| G4 | 服务端权威物理原型 + 燃料/耐久 + 四角 HUD + SavedData 持久化/自愈 | done | `docs/evidence/G4-G5-phase4.md`；20 Hz 输入、燃料滑行、HUD 四角像素/OCR 量化、`vehicles.dat` 重启自愈与单测通过 |
| G5-PoC | 配置迁移 + 服务端裁决 GUI 网络链路 + 模型字节下发原型 | done | `docs/evidence/G4-G5-phase4.md`；v1→v2 迁移、研发/制造/维修/召唤服务端裁决网络链路与 `ModelDataPayload` 落盘原型通过 |
| T1 | 单代理类型多模型动态渲染绑定 | done | `docs/evidence/T1-dynamic-model.md`；移除双模型硬编码，`ProxyModelRegistry` 同步两具 `happy_ghast` 并排渲染双机型及收纳移除，原版端零报错 |
| T2 | 1 包 1 载具 `.zip` 真差量分发 + 单包隔离热加载 + D13 清理 | done | `docs/evidence/T2-pack-sync-reload.md`；JSONC 剥离/安全校验/单包损坏保留旧快照、冷入服同步 + 重连 `0` 字节 + 单纹理热更新 + D13 清理实机通过 |
| T3 | IA 26.2 核心移植（统一碰撞箱 + 侧挂物理/动画 + `MouseFlight`/相机） | done | `docs/evidence/T3-ia-port-hitbox-camera.md`；统一代理碰撞箱拦截方块放置、`VehicleSimulation` + `BBAnimationVariables` 实机飞行/限高/滑翔、第一/三人称相机与 `MouseFlight` 通过 |
| T4（G6） | 双端打包、HiOre 服务端隔离与 GPL/LGPL 合规 | done | `docs/evidence/T4-G6-packaging.md`；定案 HiOre 独立客户端依赖、`recommends` + `HiOreSupport` 缺失安全降级、`DevHooks` 统一门控、`standaloneJar` 四端实机与合规审计通过 |
| T5 | 100 实例服务端 tick 与资产分发带宽基线实测 | done | `docs/evidence/T5-perf-bandwidth.md`；100 实例实机 FlyMe tick Avg `0.229` / P95 `0.523` / P99 `0.696 ms/tick`（远低于 `1.0 ms/tick`），纯 core `0.089 ms/tick`；冷入服 8 资产 4 tick / 热重连 `0` 资产字节 / 每驾驶员 C2S `0.74` + S2C `1.14 KB/s` |

### 3.2 最新阶段：Phase 5 — 发布清理、兼容压测与合规收口（已完成，2026-12-10）

1. **发布形态收口**：`flymetothemcoo-mod` 删除内置 `bamboo_hopper` / `biplane` 的 `.bbmodel` 与 `.png`，平台 jar 只保留语言文件与 10 张 GUI 图标；`DefinitionManager` 仅扫描 `config/flymetothemcoo/packs/*.zip`，旧 `vehicles/<id>/vehicle.json` 目录不再加载（存在且非空时一次性 warn 引导迁移，空包状态正常启动且客户端可完成握手并打开空态 GUI）；客户端模型完全来自服务端分发缓存，缺失时回退占位。
2. **历史开发钩子剥离**：删除 T1/T2/T3/Phase3/Phase4A/Phase4B 探针、`GuiAutoPilot`、`Phase4AAutopilot`、`VehiclePreviewScreen`、demo Garage 与自动预览/自动打开钩子；生产默认零 dev tick 监听、零 dev 命令与零 demo 数据，仅保留 `DevHooks` 门控的 `/flymetothemcoo bench` 服务端压测与 T5 带宽探针。
3. **压测与审计**：新增 `AssetSyncFairnessTest`（100 客户端并发冷加入，单玩家 2 资产/256 KiB、全服 1 MiB/tick，首包最大等待 43 tick、全部 50 tick 完成、平均调度 0.037 ms/tick）与 Gradle `verifyReleaseJar` 自动审计（LICENSE/NOTICE/双嵌套 jar/10 图标/语言文件必含；零 `dev.hiore`、零 `.bbmodel`、零 `textures/entity/`、零历史探针类，`fabric.mod.json` 许可与 `recommends.hiore` 强校验）。
4. **实机矩阵**：正式 `standaloneJar` 在独立专用服（无 HiOre/无 devHooks、外部 `.zip` 包与 legacy 目录隔离）、原版 26.2 客户端、无 HiOre Fabric 客户端、HiOre `26.52.60+26.2` + Sodium `0.9.2` + Iris `1.11.4` 客户端完成复验；High 优先级连续两轮 100 实例 tick Avg/P95/P99 仍 `< 1.0 ms/tick`。证据见 `docs/evidence/Phase5-release-verification.md`。

---

## 4. 关键里程碑记录

| 日期 | 里程碑 |
| :--- | :--- |
| 2026-11-30 | 完成 IA / HiOre / MC 26.2 / Fabric API 调研与 D1–D14 冻结；纠错发现 IA 官方 26.2 分支已适配 `SubmitNodeCollector`，改为复用而非重写 |
| 2026-11-30 | 通过 G1（原版 26.2 客户端进服零 registry 污染）与 G2（幼年快乐恶魂/矿车代理、发光、owner-only） |
| 2026-11-30 | 完成 HiOre 跨仓 3D 预览扩展（`26.44.52` → `26.45.52` 含 `setChromeVisible`），通过 G3（`.bbmodel` 世界/PIP 渲染、Sodium/Iris、动画与 LOD） |
| 2026-11-30 | 修订 D7（取消 CD/队列/离线等待，所见即所得即时完成），确定浏览器式三页 GUI 与 schema v2 |
| 2026-12-01 | 完成 G4（物理原型/燃料/HUD 四角/SavedData 持久化自愈）、G5 原型（配置迁移/模型分发缓存）与 GUI 服务端裁决管线验证（版本 `26.10.5+26.2`） |
| 2026-12-01 | 作废 D12（改为单一生存服，取消跨服与 G7）；确立通用载具平台（1 包 1 载具 `.zip`、能搬尽搬 IA、JSONC + IA `VehicleData` 骨架、设计稿驱动自适应 GUI） |
| 2026-12-02 | 文档精简与规划收口：归档 `FEASIBILITY.md` 与 `HIORE_3D_PREVIEW_REQUIREMENTS.md`；冻结 D15–D17（`REQUIREMENTS.md` v0.10）；展开 Stage 0.2 **T1–T5** 换对话可直接执行任务卡，接入 Alioth（`#620`） |
| 2026-12-09 | 接入 `jsdesign` MCP 全量读取 8 屏设计稿，核对 HiOre `26.45.52` 源码；修订 D7/D9（弃用销毁、背包红绿全量扣料、实例快捷开关/加力/Mcoo-Flight-Simulator 软兼容、统计弹窗、HiOre 跨 Mod 切换抽屉）；落档 `GUI_DESIGN_MAPPING.md` 与 `HIORE_GUI_EXTENSION_REQUIREMENTS.md` |
| 2026-12-09 | 完成 Stage 0.2 **T3**（版本 `26.11.5+26.2`）：废弃 `VehicleMotion`/`VehicleProfile`，移植 IA 26.2 `VehicleSimulation`/`VehicleStat`/`VehicleProperties`/`BoundingBoxDescriptor`/`MouseFlight`/`VehicleCameraTransform` 及统一代理碰撞箱 Mixin，通过装 mod + 纯原版 26.2 客户端双端实机与单测验证（`docs/evidence/T3-ia-port-hitbox-camera.md`） |
| 2026-12-09 | 完成 Stage 0.2 **T1**（版本 `26.12.5+26.2`）：移除 `HAPPY_GHAST`/`MINECART` 双模型硬编码，落地 `ProxyModelRegistry`、`ProxyConfigPayload` + `ProxyRemovePayload` 实体模型同步/移除与 `ProxyModelRenderer` 动态解析回退；通过双端同屏双机型渲染、收纳移除及纯净原版 26.2 客户端零报错实机验证与单测（`docs/evidence/T1-dynamic-model.md`） |
| 2026-12-09 | 完成 Stage 0.2 **T2**（版本 `26.13.5+26.2`）：落地 `core/pack/`、`PackZipLoader`（1 包 1 载具 JSONC `.zip` 安全加载）、单包隔离原子热加载、`ClientHelloPayload` + `PackSyncManager` SHA-256 限速差量下发、客户端 `DynamicTexture` 缓存与 D13 删除清理；通过 5 场景双端实机与单测验证（`docs/evidence/T2-pack-sync-reload.md`） |
| 2026-12-10 | 完成 Stage 0.2 **T4（G6）**（版本 `26.14.5+26.2`）：定案 HiOre 独立客户端依赖（移除 5 个 HiOre JiJ、`fabric.mod.json` 改 `recommends`）、`include project(':flymetothemcoo-core')` 合规嵌套、`HiOreSupport`/`HiOreScreens` 缺失安全降级、`DevHooks` 统一门控与 `NOTICE`/`README.md` 合规收口；通过真实 `standaloneJar` 四端实机（独立专用服无 HiOre、原版 26.2 端、Fabric 端无/含 HiOre）与单测验证（`docs/evidence/T4-G6-packaging.md`） |
| 2026-12-10 | 完成 Stage 0.2 **T5** 并正式收口退出 Stage 0（版本 `26.15.5+26.2`）：落地 `LatencyStats`、`VehicleBenchmark`（devHooks 门控）、`PayloadWireMetrics`、`T5TrafficProbe` 及热路径零分配优化；实机 100 实例 FlyMe tick Avg `0.229` / P95 `0.523` / P99 `0.696 ms/tick`（满足 `< 1.0 ms/tick`），纯 core `0.089 ms/tick`，T2 冷同步/单纹理热更/热重连与稳态 20 Hz / 10 Hz 带宽全部留证（`docs/evidence/T5-perf-bandwidth.md`），进入 Phase 1 平台规格冻结 |
| 2026-12-10 | 完成 **Phase 1 — 平台规格冻结**：对照本地 IA 26.2 源码与 Stage 0 证据落档 `VEHICLE_PACK_SPEC.md` v1.0（五版本独立矩阵、1 包 1 载具 `pack_format=1`、26 键 IA `VehicleStat` + schema v3、版本化协议 `flymetothemcoo:v3/*`、SavedData v3、IA 26.2 类映射表、第三方载具包许可边界与 `elytra_flight_simulator` 软兼容契约），纳入 `docsCheck` 并转入 **Phase 2** |
| 2026-12-10 | 完成 **Phase 2 — 载具包引擎与资产分发层**（版本 `26.16.5+26.2`）：落地 `pack_format=1` / `schema_version=3`（26 键 IA `VehicleStat`、`lang/*.json`、`#tag` 材料/多燃料、v1/v2 迁移）、`PackSecurity` 全部硬上限、版本化协议 `flymetothemcoo:v3/*`、全服 SHA-256 去重 `AssetDataPayload`、单人 256 KiB + 全服 1 MiB/tick 轮转双限速、`serverCacheKey` 隔离缓存与 D13 清理；通过 72 单测及 6 场景双端/原版/v2 降级/六类负面包实机验收（`docs/evidence/Phase2-pack-engine.md`），转入 **Phase 3** |
| 2026-12-10 | 完成 **Phase 3 — IA 核心完整移植与多模型渲染**（版本 `26.17.5+26.2`）：落地纯 Java `VehiclePhysicsSolver`（`AIRPLANE`/`AIRSHIP`/`ROTORCRAFT`/`QUADCOPTER` 四类 `flight_profile`、26 键、加力、`altitude.max_y`、`GROUND` 占位）、SavedData v3 实例 `toggles`/`stats` 持久化与重启自愈、`McooFlightSimCompat`（`elytra_flight_simulator`）软兼容 API、17 变量 `BBAnimationVariables` + `ModelPartRenderHandler`、`model.lod_distance` 驱动 `lod0`/`lod1` 与数据驱动相机/`MouseFlight`；通过 98 单测、Sodium 0.9.2 + Iris 1.11.4、跨重启持久化、统一碰撞箱与官方原版 26.2 实机验收（`docs/evidence/Phase3-ia-core.md`），转入 **Phase 4** |
| 2026-12-10 | 完成 **Phase 4A — 服务端经济闭环、安全限频与 OP 管理命令**（版本 `26.18.5+26.2`）：落地 20 项 `ResultCode`、`TokenBucketRateLimiter`（8/5 Hz）、`RequestDeduplicator`（256/30 s）、`ControlRateLimiter`（25/s）、`InventoryEconomy`（`#tag`+精确物品全量红绿校验与原子扣料、多燃料加注）与正式 OP level 2 命令（`reload`/`list`/`give`/`remove`/`summon`/`store`）；修复 `max_owned` 按定义计数与燃料同步；通过 128 单测与生产模式专用服/原版/Fabric 实机验收（`docs/evidence/Phase4A-economy-security-op.md`）；核实 HiOre `26.52.60+26.2` E1–E6 全部就绪，准备进入 **Wave 4B** |
| 2026-12-10 | 完成 **Phase 4B — 8 屏机库 GUI 与跨 Mod 切换抽屉**（版本 `26.19.7+26.2`）：升级 HiOre `26.52.60+26.2`，落地 `GarageTabBar`/`GarageChrome`/仓库状态面板/5 个 `OreModal`（含二层解锁叠层）/设置与关于页、`ClientSettings`（HUD/告警/第一人称模型/MouseFlight/第三人称距离/LOD/预览旋转/反馈）、`DefView` 展示与性能字段、原地状态刷新与手动模型同步；修复 HiOre `popClip` 回退导致嵌套裁剪泄漏、TitleScreen 物品组件未绑定与探针截图时序问题；通过 138 单测与 9 张 1600×900 实机截图验收，并完成逐屏视觉复修（标题层级、对齐、禁用对比度、高清采集）与第三轮收尾微调（卡片模型留白/搜索占位/维护分隔线/设置分组间距/去重复模型资产）；`docs/evidence/Phase4-gui-economy.md`，Phase 4 收口 |
| 2026-12-10 | 完成 **Phase 5 — 发布清理、兼容压测与合规收口**（版本 `26.20.7+26.2`）：平台 jar 移除全部内置第三方载具模型/纹理并仅加载 `packs/*.zip`（legacy `vehicles/` 仅一次性迁移警告）；剥离 T1–T3、Phase3/4A/4B 探针、自动机、demo Garage 与预览屏，生产默认零开发监听器/命令；新增 100 客户端冷加入公平性压测（首包最大 43 tick、全量 50 tick、平均调度 0.037 ms/tick）与 `verifyReleaseJar` 自动审计；正式 `standaloneJar` 通过独立专用服、原版 26.2、无 HiOre Fabric、HiOre `26.52.60+26.2` + Sodium `0.9.2` + Iris `1.11.4` 四端矩阵及 High 优先级连续两轮 100 实例 tick 复验（Avg/P95/P99 `< 1.0 ms/tick`），`docs/evidence/Phase5-release-verification.md` |
| 2026-12-10 | 完成 **Playtest Round 1 修复**（版本 `26.20.8+26.2`）：修复多包 `lang/*.json` 按文件名互相覆盖（改为按 SHA-256 合并）与 `name_key` 本地化丢失；全屏 3D 预览 Y 轴翻转与 3/4 视角；补齐 6 个 FlyMe 键位/双语翻译与纯原版 Shift 下车兼容、专属 R 键地面/空中二次确认下车；MouseFlight 默认关闭并接入设置页；遥测 2-tick 定速插值、`START_SERVER_TICK` 时序与 IA 乘客姿态同步；召唤水平前向探测消除俯视误报空间不足；HUD 五指标固定三列防跳变；GUI 边距/弹窗空态/分隔线/滚动条/空提示居中/标签残影等排版修复；新增多包 lang、插值恒速、召唤高度与协议回归单测 |
| 2026-12-10 | 完成 **Playtest Round 1/2 修复与 HiOre `26.53.62+26.2` 接入**（版本 `26.22.27+26.2`）：HiOre #3 每屏 `preferredGuiScale(2)` 与 3D PIP 物理像素缩放、#7 首帧禁用按钮闪烁原生修复、#19 被动悬停同步；新增载具包 `limits.allowed_dimensions` 服务端召唤维度裁决与 `DIMENSION_NOT_ALLOWED`；燃料重整为 1 物品 = +1 燃料（`fuel_value` 可覆盖）、`fuel_system.blocks_per_fuel` 按实际飞行距离消耗、维护弹窗展示真实配置容量；补齐维度解析/距离燃料/协议回归单测 |
| 2026-12-11 | 完成 **Playtest Round 5 平滑性与日志修复**（版本 `26.27.44+26.2`）：代理实体与乘客同时恢复 `xo/yo/zo` 与 `xOld/yOld/zOld`（MC 26.2 `Camera` 读前者、`EntityRenderer` 读后者），并在 `ProxyModelRenderer` 显式钉住回放采样，消除模型/相机 20 Hz 前后撕扯；新增纯 Java `VehiclePoseBuffer`（服务端 tick 快照环、3.0 tick 目标延迟、0.5–5.5 死区全匀速、死区外温和 PLL、有界外推、6 格传送 snap、乱序/重复/重置处理），`ProxyTelemetryPayload` 携带 `serverTick` 且带宽仍 ≤112 B，消除 10 Hz 到达抖动造成的转向/位移停顿与突进；`LocalPlayerMixin` 跨 ±180° 使用 `wrapDegrees`；持续加注的客户端 `GUI INFO` 与服务端 `economy.refuel` 降为 debug 消除双端刷屏；新增 `VehiclePoseBufferTest` 并重写状态/协议回归测试 |
| 2026-12-11 | 完成 **Playtest Round 6 告警与提示汉化**（版本 `26.27.46+26.2`）：`VehicleHud` 新增顶部居中脉冲告警横幅（低燃料琥珀、低耐久赤红，双触发垂直堆叠，关闭角落 HUD 仍显示），燃料/耐久行同步脉冲亮色；新增 `hud.flymetothemcoo.alert.low_fuel` / `low_health` 与 `flymetothemcoo.hint.not_owner` 双语键，右键他人载具改用 `Component.translatableWithFallback` 保证纯原版客户端回退中文；新增 `VehicleHudAlertTest`（告警条目/百分比边界/脉冲范围/双语键 JSON 校验） |
| 2026-12-11 | 完成 **Wave 4 — Civilian Aviation 适配收口与渲染暗坑修复**（版本 `26.30.48+26.2`）：协议升级 v4（`ActuatorActionPayload`、`ProxyTelemetryPayload.actuatorFlags`、`ProxyConfigPayload` 执行器/渲染/循环音效、`AssetKind.SOUND/LIGHTS`、`MAX_HELLO_HASHES=2048`、v2/v3 丢弃接收器）；新增 `HELICOPTER` 物理与 `physics.engine_reaction_speed`、舱门/灯光/起落架执行器及 `L`/`G` 快捷键、包内动态 OGG 循环音效；修复 BlockBench animator UUID 漂移时按 `animator.name` 回退匹配、`BBMesh` 三角面退化四边形与 >4 面扇形三角化、`physics.engine_reaction_speed` 误报 `deprecated_field`；通过全量单测、`verifyReleaseJar`、`docsCheck` 与专用服 7 包 0 WARN 启动（`docs/evidence/civilian-aviation-adaptation.md`） |
| 2026-12-11 | 完成 **Playtest Round 7 — 9 项实机反馈与 UI 阻塞修复**（版本 `26.31.54+26.2`）：新增 `physics.ground_taxi_speed`（m/s，7 包 3.0/4.5/0.0 精确稳态）、代理实体 12 区块（192 格）服务端追踪与客户端渲染、`MouseSteering` 默认 0.005 死区线性微调、长矛 `stabAttack` 强制下马拦截、材料单行 10 格与 `MAX_CRAFT/REPAIR_MATERIALS=10`、卡片 `PressGate` + 弹窗关闭 2 tick 防穿透、设置页左列操作+模型/右列 12 键位、7 包去括号涂装与加力 2×/油耗 ≥2×；通过 139+151 单测、`verifyReleaseJar`、`docsCheck` 与专用服 7 包 0 error/0 deprecated_field 短跑（`docs/evidence/civilian-aviation-adaptation.md` §7） |
| 2026-12-11 | 完成 **动态 OGG 音频实例初始化热修**（版本 `26.31.55+26.2`）：修复 `DynamicOggSoundInstance` 覆写 `resolve()`/`getSound()` 但未给父类 `AbstractSoundInstance.sound` 赋值导致召唤带循环音效载具时 `AbstractSoundInstance.getVolume()` 触发 NPE 崩溃，同时修复空字幕 `""` → `null`、消除同名 `looping` 遮蔽，并在 `DynamicOggSoundEngine.play` 增加故障隔离 `try/catch` |
| 2026-12-11 | 完成 **Playtest Round 8 — 17 项实机反馈修复**（版本 `26.31.62+26.2`）：门动画只对骨骼做 UUID 名称回退（禁止同名 mesh 二次旋转）；灯光改为骨骼内钩子 + `ADDITIVE` 发光管线，解析 `beamDiameter/beamLength` 并按 CA 语义只给真实探照灯发射光锥，QUADS 严格 4 顶点/面；音效按 CA Pw610f/Skyhawk/Allison 的权重与 pitch 曲线重建 band，新增内外混音因子并在无人/熄火时停止循环层；Eclipse/Skyhawk/Vulcanair 第一人称相机分别下移 0.25/0.35/0.20；直升机新增配置驱动自动油门 0→100% 爬升、无人归零、姿态倾角与侧移；仓库页状态刷新原地更新不重建预览，解锁/维护材料格悬停显示 26.2 原生 ItemStack Tooltip；通过全量单测、`verifyReleaseJar`、`docsCheck` 与专用服 7 包短跑（`docs/evidence/civilian-aviation-adaptation.md` §8） |
| 2026-12-11 | 完成 **Playtest Round 8 补丁 — Comanche 舱门 mesh 二次旋转根治**（版本 `26.31.63+26.2`）：BlockBench 残留的 `type="bone"` 废弃 animator `door_r` 在骨骼 `DoorR` 已按 UUID 旋转后，又被同名子 mesh 通过名称回退套用一次，导致门绕 `origin=0` 额外旋转 50° 扭到机头；将名称回退严格限制为 `BBBone`，移除 `BBModel.hasBoneNamed` 公共判断，`BBAnimator` 记录 `type`（缺省 `bone`），并新增 Comanche 门图与 Eclipse 骨骼回退回归单测 |
| 2026-12-11 | 完成 **下游模组开发者 API 构件与第一人称 Camera 真实姿态同步基建**（版本 `26.33.63+26.2`）：新增纯 Java GPL-3.0-only 子模块 `flymetothemcoo-api`（24.8 KiB，零 MC/Fabric/HiOre/SLF4J/Gson 依赖，`verifyApiJar` 审计并 JiJ 打包），提供 `FlyMeApi`（`api 1.0`）、`ProviderMetadata`、`VehicleAttitude`、`VehicleFlightParams` 并冻结 `FlightSimControlProvider`/`FlightSimContext`/`VehicleInputSink` ABI；`McooFlightSimCompat.isAvailable()` 解除单一 `elytra_flight_simulator` 硬编码限制；新增 `canSend` 门控的 `v4/proxy_flight_params` S2C 同步与客户端 256 格地形 `groundY`/`agl` 探测；新增 `CameraAttitudeMath` 与 `ClientSettings.cameraAttitudeSync`（默认开启），第一人称非 MouseFlight 时将载具真实 Roll/Pitch 写入 `Camera.rotation` 及方向向量（`Camera.getViewRotationMatrix` 可直接供 Flight Assistant 读取）并消除 `VehicleCameraTransform`/`cullFrustum` 重复旋转；通过 329 项单测（含 Mojang `Axis` / `Camera#setRotation` 矩阵对照）、`verifyApiJar`、`verifyReleaseJar` 与 `docsCheck` |
| 2026-12-11 | 完成 **三轴自由视角与全视角 FA 兼容适配（v3.0 收敛版）**（版本 `26.34.63+26.2`）：不改动飞行物理与服务端协议；`ClientSettings` 新增 7 项摄像机偏好（总开关 `threeAxisFreeCamera` 默认关、第一/第三人称跟随、Yaw/Pitch/Roll 分轴开关、第三人称 FA Roll 同步 `thirdPersonRollSync` 默认关）；新增 `K` 快捷键（`TOGGLE_FREE_CAMERA_KEY`）与 `CameraSettingsModal`（320×280 `OreModal`，8 开关+键位+动态 FA 提示，保持设置页三栏与 12 键网格不溢出）；`CameraMixin` 通过 `@Redirect` 接管第三人称唯一 `move` 实现机体局部坐标后置/上下偏移与原版 `getMaxZoom` 碰撞检测，第一人称按启用轴无重复旋转同步；`VehiclePoseBuffer` 与 `ClientProxyState.roll` 升级跨 ±180° 最短弧 Roll 插值；全量单测、`verifyApiJar`、`verifyReleaseJar`、`docsCheck` 通过 |
| 2026-12-12 | 完成 **直升机手感升级、55 m/s 极速硬上限、召唤朝向与下机防弹起优化**（版本 `26.35.65+26.2`）：`AirPhysicsSolver` 的 `HELICOPTER` 剖面改为速度绑定动态俯仰（24°→45°）与大坡度侧摆（最高 48°）、跳过 `STABILIZER` 低角度压制、松杆滑行保持 `0.968` 水平惯性；全 AIR 剖面新增平台级 `55.0 m/s` 极速硬上限与推力渐近收敛（重调 5 款私有 CA 包加力倍率，Eclipse 从 84.29 m/s 降至 52.68 m/s，7 包全部 `< 55 m/s`）；`ProxyEntityController.spawnForInstance` 同步写入 `wrapDegrees(player.getYRot())` 使机头召唤即朝玩家视线；新增 `LivingEntityDismountMixin` + `ProxyDismountLocator`，拦截受管代理原版顶部下马，仅在机身外侧 `[-2.0, +0.5]` 高度平稳落地/侧落并清零向上残留速度；全量单测、`verifyApiJar`、`verifyReleaseJar`、`docsCheck` 与本地服冒烟通过 |
| 2026-12-12 | 完成 **上机动态脱离键提示与原版音符盒告警音统一修复**（版本 `26.35.67+26.2`）：新增 `HudOverlayMessageMixin`（注入 MC 26.2 `Hud#setOverlayMessage`）与 `DismountOnboardHint`，受管代理上车时将原版「按 Shift 脱离」替换为 `按 [自定义键] 脱离载具`，并修复 `VehicleDismountController` 空中/地面提示改用 `DISMOUNT_KEY.getTranslatedKeyMessage()`；移除 `VehicleEngineSoundController` 低燃料刺耳 `sputter` 循环音，在 `VehicleHudState` 统一采用两个原版音符盒音效（低燃料 `NOTE_BLOCK_BELL` 音高 `1.0`、低耐久 `NOTE_BLOCK_PLING` 音高 `0.85` 独立触发）；全量单测、`verifyApiJar`、`verifyReleaseJar`、`docsCheck` 与 `runClient` 启动冒烟通过 |
| 2026-12-12 | 完成 **客户端命令根与服务端管理命令遮蔽修复**（版本 `26.35.68+26.2`）：客户端本地命令根由 `flymetothemcoo` 改为独立 `/fmtm`（`garage`/`mouseflight`/`hud`），消除 Fabric 客户端命令在本地拦截 `/flymetothemcoo give`、`list`、`reload`、`summon`、`store`、`remove` 的问题；服务端 `give`/`remove`/`summon`/`store` 末位 ID 参数改为 greedy string 并在 `core.CommandInput` 统一 `trim`/成对引号剥离，`give` 增加定义 ID 补全，`example_biplane:biplane` 与带引号形式均可用；新增 `ClientCommandRootTest`、`AdminCommandArgumentsTest`、`CommandInputTest` 回归 |
| 2026-12-12 | 飞行附属 **API 1.1**（`26.36.68+26.2`）开放自主 Provider、可协商三轴输入与会话镜头覆盖，保留 1.0 接口和协议 v4 旧帧。单测、实机和新旧双向兼容结果见 `docs/evidence/flight-control-api-1.1.md` |
| 2026-12-12 | 飞行附属 **API 1.2**（`26.37.68+26.2`）增加驾驶状态、HUD 数值面板控制、包线查询和免开关采样。测试与双向兼容见 `docs/evidence/flight-status-api-1.2.md` |
| 2026-12-12 | 机库旋翼动画（`26.37.69+26.2`）改用本地单调时钟，主舞台和卡片按帧推进。验证见 `docs/evidence/preview-animation-clock.md` |
| 2026-12-12 | 普通直升机操控（`26.37.70+26.2`）加入松杆反倾制动、低速侧移与分离的升降速度，校正旋翼升力方向。验证见 `docs/evidence/helicopter-handling.md` |
| 2026-12-12 | `26.38.71+26.2` 放缓俯仰收势并新增管理员试飞命令 `/fmtm unlockall`、`/fmtm restore`。验证见 `docs/evidence/admin-and-helicopter-tuning.md` |
| 2026-12-12 | 普通直升机（`26.38.72+26.2`）的俯仰和侧倾在按键、反打与松键时共享角速度和角加速度限制。松杆时随余速建立反倾制动并收平。验证见 `docs/evidence/helicopter-attitude-response.md` |
| 2026-12-12 | 合入 Aerobatics 机身轴旋转、直升机独立横移与机身俯仰镜头（`26.40.73+26.2`）。联调证据见 `docs/evidence/aerobatics-body-controls.md`、`docs/evidence/helicopter-aerobatics.md` 与 `docs/evidence/fixed-wing-camera-baseline.md`。 |
| 2026-12-12 | 鼠标飞行（`26.40.74+26.2`）在停止拖动后逐帧将准星向机头回中。验证见 `docs/evidence/mouse-flight-recenter.md`。 |
| 2026-12-12 | 鼠标回中（`26.40.75+26.2`）从零平滑起步，最大力度减半。验证见 `docs/evidence/mouse-flight-recenter.md`。 |
| 2026-12-12 | 鼠标回中（`26.40.76+26.2`）的速度上限降至 60°/s。验证见 `docs/evidence/mouse-flight-recenter.md`。 |
| 2026-12-12 | 鼠标回中（`26.40.77+26.2`）按日蚀普通飞控满舵稳态偏航调至 32°/s。计算与验证见 `docs/evidence/mouse-flight-recenter.md`。 |
| 2026-12-12 | 鼠标回中（`26.40.78+26.2`）峰值降至 24°/s，从零渐增到峰值延长至 1 秒。验证见 `docs/evidence/mouse-flight-recenter.md`。 |
| 2026-12-14 | 完成 **26.44.84+26.2 健康度整改**：R-01 服务端 tick 单载具故障隔离（失败实例安全收纳为 `STORED`，不返还材料、不丢实例）、Gradle 10 `Task.project` 弃用修复、`AGENTS.md`/`REQUIREMENTS.md` 事实源同步；审计与验证见 `docs/evidence/health-audit-2026-12-14.md`。 |
| 2026-12-14 | 完成 **26.44.85+26.2 健康度整改批次 A**：R-06 HiOre 版本校验与缺失/过期分流、R-07 客户端渲染单载具异常兜底与日志去重、R-08 协议字符串硬上限、R-09 `ProxyEntityController.applyPose` 统一代理姿态写入、R-11 ImmersiveAircraft 共存一次性 WARN、R-12 ClientHello 每连接 5 s 限频、R-16 `fabric-api >=0.161.0+26.2`；验证见 `docs/evidence/health-audit-2026-12-14.md` 整改记录。 |
| 2026-12-14 | 完成 **26.44.85+26.2 健康度整改批次 B（Phase 6 前置）**：R-05 补齐 `DefinitionManager`/`VehicleCleanup`/`VehicleService`/`PackSyncManager`/`GroundPlaceholderSolver` 共 5 类 31 项单测；R-10 将 1,727 行 `DefinitionLoader` 按段拆为 5 个包级 Reader + `DefinitionJsonSupport`，公开签名与解析行为不变，`AirPhysicsSolver` 保持不动（R-10 部分完成）；验证见 `docs/evidence/health-audit-2026-12-14.md` 批次 B 记录。 |
| 2026-12-14 | 完成 **R-03 当前版本性能与带宽复测（26.44.85+26.2）**：Part A 达标（纯 core 100 实例 Avg 0.093 ms/tick；v4 每驾驶员 C2S 0.80 / S2C 1.63 KB/s；100 客户端冷加入首包 43 tick、全部 50 tick、平均调度 0.0445 ms/tick）。Part B **未达标**：50 AIR + 50 GROUND 两轮 Avg **2.780 / 2.651**、P99 **7.676 / 7.071**；100 全 AIR 两轮 Avg **3.184 / 3.576**、P99 **8.247 / 8.941 ms/tick**，超过铁律十一 1.0 ms/tick。JFR 与同机 26.20.7 对照（0.960–1.008 ms/tick）定位主因为每 tick `resolveBlockCollision` 最多 4 次 `level.noBlockCollision` → `BlockCollisions` 方块扫描，`physics` 由 2.1–2.8 µs 升至 13.2–25.6 µs/vehicle-tick；修复前不进入 Phase 6。证据见 `docs/evidence/R03-perf-recheck-26.44.85.md`。 |
| 2026-12-14 | 完成 **26.44.86+26.2 R-03 性能修复**：`resolveBlockCollision` 三段式快筛（Stage 0 区块 section/高度图纯空气跳过、Stage 1 一次扫掠 union、Stage 2 一次 `getBlockCollisions` + `VoxelShape#toAabbs` 精确 AABB 分轴）、`VehicleStoreManager` 按 server 缓存并在 `SERVER_STOPPED` 清理、`sampleTerrainHeight` 单次查区块、代理 `onGround` 直写跳过 supporting-block 重扫。50/50 两轮 Avg **0.890 / 0.679**、100 全 AIR **0.966 / 0.602 ms/tick**，均 <1.0；碰撞与 X/Y/Z 轴计数和修复前逐项一致。证据见 `docs/evidence/R03-perf-fix-26.44.86.md`。 |
