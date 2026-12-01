# PLAN.md — Fly Me to the Mcoo 阶段状态

> 维护规则：
> 1. 本文件是唯一进度事实源，原地覆写；完成项只保留单行摘要。
> 2. 任意时刻只允许 1 个 Active Phase 展开；其他 Phase 只保留一行。
> 3. 需求/架构变更先改 `REQUIREMENTS.md` / `FEASIBILITY.md`，再改本文件。
> 4. 未通过 Phase 0 Gate 不得宣称“可行”或进入完整开发。
> 5. 所有结论必须附可复核证据（日志、截图、测试结果、带宽记录）。

---

## 1. 当前状态

- 日期：2026-12-01
- 阶段：**Phase 0 — 可行性 Gate（Active）**；G4 持久化、G5 配置/分发、Phase 4 浏览器式 GUI 代码完成
- 代码：**G1/G2/G3 通过**；**G4 done**（`VehicleStore` SavedData 持久化 fuel/health/位置、代理 UUID↔实例关联、重启/重连自愈、玩家进度与制造槽持久化、HUD 四角）；**G5 done**（config 加载、schema v1→v2 迁移、`reload` 原子切换、`Manifest`+SHA-256、默认配置首启写入、制造槽）；**Phase 4 浏览器式 GUI 代码完成**（仓库/研发/设置、无边框 `setChromeVisible(false)` 预览、服务端裁决）
- 当前版本：`26.10.5+26.2`（HiOre 升级 26.45.52；G4 持久化 + G5 配置/分发 + Phase4 GUI；功能累计 10、修复累计 5）
- 已完成：ImmersiveAircraft 1.21.1 + 官方 26.2 分支调研、HiOre/26.2/Fabric API 调研、需求与可行性文档；HiOre `feature/model-preview` 已提交并发布 26.44.52
- 调研纠错：IA 官方 26.2 分支已适配 `DeferredRenderBuffer` + `SubmitNodeCollector`，G3 改为复用而非重写
- G1 证据：`docs/evidence/G1-server-start.log`、`docs/evidence/G1-build.txt`；服务端加载 44 mods，本 mod 入口初始化，`Done (2.808s)`，无未知 registry ID
- GitHub 同步：`74bdcf5`、`bacac66` 已推送；代理/纹理修复 `39a6ab8`/`1fb3e28` 已推送；G3 收尾 `2309d4b` 已提交，push 因 GitHub 连接重置（`Recv failure: Connection was reset`）未完成，待网络恢复重试
- 已确认：**D1–D14 全部确认**（GPL-3.0；未装客户端仅观察；单驾驶员/幼年恶魂+矿车；原版燃料 + GUI；血量归零失去动力；HiOre `OreModelPreview`；**D7 已修订：即时完成、无 CD/队列、不返还**；无召唤冷却/自动收纳；owner-only/销毁确认；HUD 四角；config 目录；单一生存服（D12 作废、不做跨服）；删除定义立即清理；原版粒子）
- G3 收尾：`OreModelPreview` + `FlyMeModelPreviewRenderer` PIP 已接入，`OreEntityPreview`/fake entity 已删除；原版客户端看到幼年恶魂/矿车 + 红/黄发光，装 mod 客户端只看到模型；Sodium 0.9.2 + Iris 1.11.4 实机不崩；动画（mXparser 表达式）与 48 格 LOD 回退已生效
- GUI 设计已确认（2026-11-30）：浏览器式单窗口（标题栏 `×` + `OreTabs` 仓库/研发/设置）；左侧载具卡片网格 + 搜索/飞行地面过滤；右侧无边框 `OreModelPreview`（虚线仅标注）；研发即时扣经验解锁，制造逐项提交材料、全部到齐即时制造并自动入库；维修即时；快捷键与 `×` 均可关闭
- 下一步：平台化（载具包）规格落文档 → G6 许可/打包；G7 取消（不做跨服）。当前 `26.10.5+26.2` 已实现并推送

---

## 2. 里程碑

- [x] **Phase -1：前期调研** — ImmersiveAircraft 模型/配置/控制/许可；HiOre 能力；26.2 与 Fabric API 关键签名；2026-11-30 完成。
- [x] **Phase 0.1：需求与可行性文档** — D1–D14 全部确认；`REQUIREMENTS.md` / `FEASIBILITY.md` 冻结；2026-11-30 完成。
- [ ] **Phase 0：可行性 Gate（G1–G6）** — 空 mod 进服、代理实体/owner-only、模型渲染、物理/燃料/HUD、分发/缓存、许可打包；G7（跨服）已取消。
- [ ] Phase 1：定义与热加载完整化（config 目录、模型分发、reload、错误隔离、删除清理）
- [ ] Phase 2：物理、控制与网络同步（服务端权威、输入、燃料、状态、HUD、重连）
- [ ] Phase 3：代理实体与跨客户端可见性（原版客户端视觉、装 mod 渲染替换、owner-only 拦截）
- [ ] Phase 4：浏览器式 HiOre GUI（标题栏 × / OreTabs 仓库/研发/设置；载具网格 + 搜索过滤；无边框模型预览；研发即时解锁 + 制造逐项提交/自动入库；维修/燃料/召唤/收纳/销毁；设置页）
- [ ] Phase 5：持久化、权限、经济与平衡（SavedData、owner-only；无队列/跨服）
- [ ] Phase 6：兼容、性能、安全与发布（Sodium/Iris、带宽、许可；跨服 G7 已取消）
- [ ] Phase 7：地面载具

---

## 3. Active Phase：Phase 0 — 可行性 Gate

### 3.1 进入条件

- D1–D14 已全部确认，需求冻结。
- 许可已确认：GPL-3.0-only。
- HiOre 扩展已确认：新增 `OreModelPreview`。
- 目标部署已确认：单一生存服（D12 作废，不做跨服）。

### 3.2 任务

| ID | 任务 | 状态 | 证据/备注 |
| :--- | :--- | :--- | :--- |
| P0-1 | 需求冻结与工程骨架 | done | 三模块 `core/adapter-262/mod`；Gradle 9.8.2、Loom 1.19.4、Java 25、Loader 0.19.3、Fabric API 0.161.0+26.2；`./gradlew build` 通过 |
| P0-2 | G1：空 mod 服务端 + 原版 26.2 客户端进服 | done | 服务端 `Done (2.808s)`、无 registry 错误；用户确认开发客户端与原版客户端正常 |
| P0-3 | G2：代理实体 + 单驾驶员 + owner-only + 红/黄发光 + 装 mod 隐藏 | done | 服务端 air/ground 代理、红/黄发光、NBT 属性与大范围 `UseEntity` owner 校验已实现；原版客户端实机看到幼年恶魂/矿车，装 mod 客户端只看到模型 |
| P0-4 | G3：`.bbmodel` 世界渲染 + GUI 预览 | done | IA 26.2 完整 cube/mesh/bone/texture/动画图、世界模型、vanilla fallback、HiOre `OreModelPreview` PIP、48 格 LOD、Sodium/Iris 实机通过 |
| P0-5 | G4：服务端权威物理 + 输入 + 燃料/失控 + HUD + 重连 | done | 20 Hz `ControlPayload`、`VehicleRuntime`、燃料耗尽滑行、HUD 三值实机通过；新增 `VehicleStore`(SavedData) 持久化实例 fuel/health/位置/状态、代理 UUID↔实例关联、重启/重连自愈、玩家进度与制造槽持久化；`reload` 运行时验证 `Reloaded 2 vehicle definitions`。HUD 四角实机截图待补 |
| P0-6 | G5：reload + `Manifest`/hash 缓存差量 + GUI 刷新 + 删除定义清理 | done | `DefinitionLoader`/`DefinitionManager`（原子 reload）、schema v1→v2 迁移、`DefaultVehicleDefinitions` 首启写入、`ManifestPayload`+SHA-256 通告 + 客户端 `ClientModelCache`；制造槽（`PlayerProfile`）持久化。模型二进制按需分发保留后续 |
| P0-7 | G6：LICENSE/NOTICE/署名/打包 | pending | GPL-3.0-only；源码/署名齐全 |
| P0-8 | G7：跨服（已取消） | cancelled | D12 作废：单一生存服，不做跨服 |
| P0-9 | HiOre 通用层：`OreModelPreview` + `IModelPreviewHandle` + `submitModel` 默认方法 + 测试 | done | HiOre `517e533` 已提交并发布 `26.44.52+26.2`（mavenLocal）；LGPL |
| P0-10 | FlyMetotheMcoo 模型层：`.bbmodel` 解析/PIP 渲染 + `submitModel` 实现 | done | `BbModelPreviewHandle` + `FlyMeModelPreviewRenderer` + 自定义 PIP；反射仅限 `GuiGraphicsExtractor` 私有渲染状态；GPL |
| P0-11 | 跨仓合并与发版：HiOre 发布 → 本项目升级依赖 | done | 五个 `dev.hiore` 坐标升级 26.44.52；`standaloneJar` 内含 HiOre 与 mXparser |

G1 证据：`docs/evidence/G1-server-start.log`；构建/单测证据：`docs/evidence/G1-build.txt`；用户已确认开发客户端与原版 26.2 客户端登录、移动、交互正常。
G2 证据：`docs/evidence/G2-proxy.md`；air/ground 代理、RCON 生成、PrintWindow 截图、NBT 属性已验证。
G3 证据：`docs/evidence/G3-render.md`；`g3-model-preview-bamboo.png`、`g3-model-preview-biplane.png`、`g3-vanilla-proxy-air.png`、`g3-vanilla-proxy-ground.png`、`g3-flyme-proxy-model.png`、`g3-sodium-iris-preview.png`、`g3-sodium-iris-world.png`、`g3-lod-near.png`、`g3-lod-far.png`、`g3-animation-frame1.png`、`g3-animation-frame2.png`。

### 3.2.1 G3 收尾清单（进入 G4 前）

1. [x] HiOre：提交 `517e533`，版本 `26.44.52+26.2`，发布 `OreModelPreview` / `IModelPreviewHandle` / `IModelPreviewRenderer`。
2. [x] FlyMe：五个 `dev.hiore` 坐标升级 26.44.52；`OreEntityPreview` + fake entity 已删除；`FlyMeModelPreviewRenderer` 自定义 PIP 接入。
3. [x] 双端矩阵：装 FlyMe 客户端只看到 bamboo/biplane 模型；原版客户端看到幼年快乐恶魂 + 红色发光、矿车 + 黄色发光，不能驾驶。
4. [x] Sodium 0.9.2 + Iris 1.11.4 实机预览与世界渲染不崩；动画（mXparser）与 48 格 LOD 回退生效。非 owner 实机右键受“窗口未聚焦”限制，`PostMessage` 无法触发原版交互；owner-only 由服务端 `UseEntityCallback` 与 `ProxyTags` 单测覆盖，保留一次手动复验。
5. [x] `G3-render.md`、版本号、PLAN 已更新，G3 标记 done。

### 3.3 Gate 通过标准

- G1：原版客户端登录、移动、交互正常，无 registry/未知 ID 错误。
- G2：原版客户端看到幼年快乐恶魂（小号）/矿车 + 红/黄发光；装 mod 客户端看到模型且原版实体不重复；非 owner 不能乘坐；驾驶员位置可接受。
- G3：复用 IA 26.2 `DeferredRenderBuffer`/`BBModelRenderer`，在代理实体世界与 GUI 预览中渲染两份模型；Sodium/Iris 至少一次不崩。
- G4：客户端输入可驾驶；伪造位置/血量/owner 无效；燃料加注/耗尽/失控滑行；HUD 四角/三值；断线重连/重启位置一致。
- G5：reload 后定义/模型/GUI 同步；只同步变更；删除定义立即从 GUI/世界清理；失败保留旧快照。
- G6：jar 可在专用服务器/客户端加载；LICENSE/NOTICE/署名齐全；未装客户端可进服。
- G7：已取消（D12 作废，单一生存服，不做跨服）。

### 3.4 停止条件（Stop-if）

- 原版客户端无法稳定进服（registry 污染无法消除）。
- 幼年快乐恶魂/矿车代理的单驾驶员视觉不可接受，且无替代原版实体方案。
- 26.2 自定义模型渲染在合理范围内无法实现（例如 `SubmitNodeCollector` 不可用）。
- HiOre 无法扩展 3D 预览且用户不接受 2D 降级。
- Velocity 下 owner-only/payload/跨服无法可靠实现。
- 许可策略无法达成（必须闭源但不愿 clean-room/替换模型）。

---

## 4. 决策状态

> 详见 `REQUIREMENTS.md` §9 / `FEASIBILITY.md` §1.2。

- D1 许可：**已确认 GPL-3.0**
- D2 未装客户端交互：**已确认仅观察，不交互**
- D3 代理实体与乘员：**已确认单驾驶员；幼年快乐恶魂/矿车**
- D4 燃料：**已确认保留；原版熔炉燃料；GUI 加注**
- D5 HiOre 3D 预览：**已确认扩展 `OreModelPreview`**
- D6 血量归零：**已确认最低耐久 + 失去动力 + 滑行 + 必须维修**
- D7 节奏：**已修订：即时完成，无 CD/队列/离线等待；研发扣经验、制造逐项提交材料；不可取消、不返还**
- D8 召唤：**已确认无冷却；每玩家 1 个 ACTIVE；自动收纳旧载具**
- D9 归属：**已确认 owner-only；不可共享/乘坐/转让；销毁不返还 + 10s/二步确认**
- D10 HUD：**已确认四角任选；仅速度/燃料/耐久；可关闭**
- D11 目录：**已确认 `config/flymetothemcoo/`；服务端分发，客户端缓存**
- D12 部署：**已作废（2026-12-01）：改为单一生存服，不做跨服（G7 取消）**
- D13 删除定义：**已确认立即从 GUI/世界删除，不返还**
- D14 粒子：**已确认只用原版粒子**

---

## 5. 风险摘要

- R1 许可（已确认/高）：GPL-3.0-only。
- R2 registry 污染（中/极高）：任何自定义同步 registry 内容都可能破坏未装客户端进服。
- R3 幼年快乐恶魂单驾驶员位置/体型（中/中）。
- R4 矿车单人限制（已接受/低）。
- R5 IA 26.2 渲染宿主适配/复用（中低/中高）；已有 `DeferredRenderBuffer` 路径。
- R6 HiOre 3D 预览缺口（中/中）。
- R7 服务端权威手感（中/中）。
- R8 热加载/模型缓存同步（中/中高）。
- R9 代理实体被其他 mod 干扰（中/中）。
- R10 持久化复制/丢失/跨服（中/高）。
- R11 安全（中/高）。
- R12 Sodium/Iris 兼容（中/中）。
- R13 版本升级（中/中）。
- R14 HUD 与 GUI scale/原版 HUD 冲突（中/低中）。
- R15 误销毁/自动收纳损失（中/高）。
- R16 ~~Velocity 跨服~~（已取消，D12 作废）。
- R17 非 owner 原版右键骑乘（中/中）。

详见 `FEASIBILITY.md` §5。

---

## 6. 变更记录

| 日期 | 变更 |
| :--- | :--- |
| 2026-11-30 | 建立 PLAN；完成调研与需求/可行性草案；Phase 0 进入 Active |
| 2026-11-30 | 确认 D1–D6：GPL-3.0、未装客户端仅观察、单驾驶员、幼年快乐恶魂/矿车、原版燃料 + GUI、血量归零失去动力、HiOre 扩展 |
| 2026-11-30 | 确认 D7–D14：离线 3s/队列 1/不返还、无冷却/自动收纳、owner-only/销毁确认、HUD 四角、config 目录、Velocity、删除定义立即清理、原版粒子；补充服务端分发/缓存与 G7 |
| 2026-11-30 | 建立 `HIORE_MODEL_PREVIEW.md` 契约与跨仓方案；Phase 0 增加 P0-9/P0-10/P0-11 |
| 2026-11-30 | G1 骨架：三模块工程、standalone jar、core 单测 1/1；服务端启动 2.808s，mod 入口加载，无 registry 错误；原版客户端登录待验证 |
| 2026-11-30 | 初始提交 `53bd041` 已推送到 GitHub `origin/main` |
| 2026-11-30 | G1 通过（用户确认开发/原版客户端正常）；版本号规则落地，当前 `26.1.0+26.2`；G2 进入 Active |
| 2026-11-30 | G2 服务端部分：HappyGhast/Minecart 代理、owner 标签、红/黄发光、NoAI/NoGravity/Silent/Invulnerable 已验证；RCON + PrintWindow 证据；非 owner/隐藏待 G3 |
| 2026-11-30 | 调研纠错：ImmersiveAircraft 官方 26.2 分支已存在并完成 `SubmitNodeCollector` 适配；G3 改为复用 `DeferredRenderBuffer`/`BBModelRenderer`，仅适配代理宿主 |
| 2026-11-30 | G3 首个切片：代理 renderer 替换 + `DeferredRenderBuffer` 占位立方体；发现 scoreboard tags 不同步到客户端，改用隐藏 custom name 标记；截图与日志入证据 |
| 2026-11-30 | G3 .bbmodel 静态渲染：bamboo_hopper 51 cubes；未代理实体走 vanilla fallback；修复缺失 `super.extractRenderState` 的 NPE；详见 `G3-render.md` |
| 2026-11-30 | G3 完整模型+GUI：IA 26.2 cube/mesh/bone/texture；HiOre `OreEntityPreview` + `Fabric26EntityHandle`；客户端 `/flymetothemcoo preview`；版本 `26.3.1+26.2` |
| 2026-11-30 | 本地提交 `74bdcf5` 完成；GitHub 443 连接失败，待网络恢复补推 |
| 2026-11-30 | 修复代理成年（age lock）、旧代理叠加（same-owner cleanup）、双翼机 banner 纹理；版本 `26.3.3+26.2`；新增 HiOre 预览需求 md |
| 2026-11-30 | HiOre 侧 `OreModelPreview` 已实现（未提交/未发版）；G3 进入收尾，随后 G4 |
| 2026-11-30 | G3 收尾：HiOre `517e533` 发布 26.44.52；本项目依赖升级并接入 `OreModelPreview` + 自定义 PIP；删除 fake entity；双端矩阵、Sodium/Iris、动画/LOD 通过；版本 `26.5.4+26.2`；G3 done |
| 2026-11-30 | 本地提交 `2309d4b`；GitHub push 连接重置，待网络恢复补推 |
| 2026-11-30 | 需求 v0.5：研发/制造整合，取消全部 CD/队列/离线等待；研发即时扣经验、制造逐项提交材料并自动入库；维修即时；D7 修订；schema v2 |
| 2026-11-30 | GUI 设计确认：浏览器式单窗口（标题栏 × + OreTabs）、网格 + 搜索过滤、无边框 `OreModelPreview`（HiOre 新增 `setChromeVisible(false)`）、设置页；G4 物理/HUD 核心实机通过，持久化待收尾 |
| 2026-12-01 | HiOre 升级 26.45.52（含 `setChromeVisible`）；G4 持久化收尾：`VehicleStore`(SavedData) 实例/进度/制造槽、代理 UUID 关联、重启自愈；G5：`DefinitionLoader`/`DefinitionManager` 原子 reload、schema v1→v2 迁移、默认配置首启写入、Manifest+SHA-256+客户端缓存；Phase 4 浏览器式 GUI（仓库/研发/设置、无边框预览、服务端裁决 research/submit/craft/repair/summon/store/destroy/refuel）；协议 v2；版本 `26.10.5+26.2`；`./gradlew build` 通过、core 5 测试类通过、服务端 runServer `Done (1.333s)`、RCON `reload` 返回 `Reloaded 2 vehicle definitions` |
| 2026-12-01 | 待办：玩家实机复验（召唤/制造/维修/重连持久化、HUD 四角截图、GUI 截图）；模型二进制按需分发（registerLarge 分片落盘缓存）保留后续 |
| 2026-12-01 | 模型二进制按需分发完成：`ModelDataPayload`（`registerLarge` 8MB）+ 客户端 `ClientModelCache` 解析进 `BBModelLoader` 并落盘 `config/flymetothemcoo/cache/`，渲染/预览优先用分发字节；新增 `-Dflymetothemcoo.garage=true` 客户端自动打开 GUI（便于实机截图）。证据见 `docs/evidence/G4-G5-phase4.md` |
| 2026-12-01 | Phase 4 GUI 实机截图核验（客户端 26.2 + Sodium + RTX3060）：仓库页/研发页正常渲染（真实 bbmodel 无边框预览、三标签、材料进度、解锁/制造按钮态）；`docs/evidence/g4-phase4-warehouse.png`、`g4-phase4-research.png`。修复 `SceneSize.LARGE` 在 GUI scale 2 溢出（改 `MEDIUM`，G3 同类问题复现）。待补：HUD 四角与玩家召唤/制造/维修/断线重连的实时世界验证 |
| 2026-12-01 | G4 持久化重启/重连数据路径确定性验证：新增 `VehicleStoreTest#roundTripsAcrossRestart`（`VehicleStore.CODEC` 编码=世界保存 → 解码=服务器重启加载，实例 fuel/health/位置/旋转/状态/定义/owner 与玩家解锁/制造槽全部还原），`:flymetothemcoo-adapter-262:test` 通过。至此 G4 持久化收尾、G5 配置/schema/reload/分发、Phase 4 GUI 均有可复核证据 |
| 2026-12-01 | in-world E2E 实机（server+client 并发进服）：真实 GuiState GUI（`g4-phase4-live-empty.png`）、RCON 权威召唤 + `state` 骑行、HUD `Speed/Fuel/Health`（`g4-hud-live.png`）、`save-all flush` 后 `vehicles.dat` 282B 含 `bamboo_hopper/ACTIVE/instances/profiles/health`、重启日志 `Reconciled instance … to STORED (proxy missing)`、同 owner 重连 GUI 显示 `Bamboo Hopper 耐久100/100 燃料100/100 [STORED]`（`g4-phase4-persisted-stored.png`）；模型分发实测 `Loaded distributed .bbmodel …` + `config/flymetothemcoo/cache/*.bbmodel`；新增 `DefinitionLoaderMigrationTest`（v1→v2 加载、v9 拒绝）通过 |
| 2026-12-01 | GUI 动作全链路实机（走 `ClientGuiState.send` 同按钮网络链路，`GuiAutoPilot` 驱动，fresh owner CraftBot）：`[gui] Unlocked Bamboo Hopper`→`Submitted 64 x minecraft:bamboo`→`Submitted 16 x minecraft:string`→`Crafted Bamboo Hopper`（快捷栏剩 bamboo64/string16 佐证扣料）；`save-all` 后 `vehicles.dat` 282B→672B（制造实例持久化）；`[gui] Summoned Bamboo Hopper`（SUMMON 经 GuiRequest 非 RCON）；HUD 四角循环 `TOP_LEFT/TOP_RIGHT/BOTTOM_LEFT/BOTTOM_RIGHT`（`g4-hud-topleft/topright/bottomleft/bottomright.png`）；仓库页 `g4-phase4-crafted.png` 显示 [STORED] |
| 2026-12-01 | 制造槽中间态持久化实机（`-Dflymetothemcoo.autotest.submit`，fresh owner SlotBot）：`Unlocked`→`Submitted 64 x minecraft:bamboo`（不制造）；`save-all` 后 `vehicles.dat` 867B，解压 NBT 含 `craft` 键 + `minecraft:bamboo`（craft-slot 中间态落盘），证明「已提交未制造」制造槽持久化 |
| 2026-12-01 | 同步状态：`ea58bf0`（G4/G5/Phase4 主体）已成功 push 到 origin/main；`26c37e1`（craft-slot 验证）已本地提交，但 `git push` 两次因网络 `Recv failure: Connection was reset` 失败，**已提交未推送**，网络恢复后重推 |
| 2026-12-01 | 维修 E2E 实机：新增 `flymetothemcoo damage` 命令 + `VehicleRuntime.setHealth` + `VehicleService.repair` 同步 runtime 健康；RCON `give bamboo16` + `damage 50`→`Damaged ... to 50`→`[autotest] REPAIR health=50.0/100.0`→`[gui] Repaired Bamboo Hopper`；新增 `CraftSlotPersistenceTest`（craftSlots 往返，非制造后）通过 |
| 2026-12-01 | HUD 四角像素/OCR 量化：Fuel 文本 bbox 左上 x[20,115]y[61,74]、右上 x[710,805]y[61,74]、左下 x[20,115]y[459,472]、右下 x[710,805]y[459,472]，OCR 均含 Speed/Fuel100%/Health100%，与四角切换日志一致 |
| 2026-12-01 | 真实控件激活（按钮 onPress 本体）实机：`VehicleGarageScreen.clickButton` 驱动真实 `OreButton`（pointer 命中因该按钮 `bounds().width()==0` 失败，回退 `keyPressed(ENTER)→activate()→action.run()`）；日志 `widget activate button#2 -> ... keyactivate=true` 紧接 `[gui] Submitted 64 x minecraft:bamboo`，证明控件本体激活接线（非直调 send）；材料未齐 CRAFT 服务端拒绝 `Materials incomplete` |
| 2026-12-01 | 文档同步：AGENTS/REQUIREMENTS/FEASIBILITY/PLAN 定位更新为"通用载具平台（转型中）"；D12 跨服作废、G7 取消、版本基线 `26.10.5+26.2`、Gate 状态 G1–G5 通过 / G6 待打包；`HIORE_MODEL_PREVIEW.md` 状态改为"已实现"；README 状态更新为可玩。PLAN 变更记录 `||` 拼接格式缺陷已修正 |
| 2026-12-01 | 清理测试临时产物：删除各模块 `build/`、`run/` 的 world/logs/crash-reports/screenshots/saves/debug 与生成配置 `config/flymetothemcoo`、`.research` 冗余旧版 IA 源码与 zip（保留 `ia-262-src` 与脚本）；`.research` 33M→14M、`run` 82M→5.7M |
| 2026-12-01 | Git 同步：origin 改为 SSH；`ea58bf0..ed27fb4` 全部本地提交已推送（`main==origin/main`）。本次文档修订与清理尚待提交 |