# PLAN.md — Fly Me to the Mcoo 进度与路线图

> 维护规则：
> 1. 本文件是**唯一活态进度事实源**，原地覆写；完成项只保留单行摘要，不写流水账。
> 2. 任意时刻仅展开 1 个 Active 阶段；其余阶段保持单行概览。
> 3. 不重复粘贴 D1–D17 决策表与历史调研（见 `REQUIREMENTS.md` §9 与 `docs/archive/FEASIBILITY.md`）。
> 4. 任何验证结论均须附 `docs/evidence/` 可复核证据。

---

## 1. 当前状态

- **日期**：2026-12-10
- **当前版本**：`26.14.5+26.2`（唯一事实源：`gradle.properties`；HiOre 当前基线 `26.45.52+26.2`，扩展需求已落 `HIORE_GUI_EXTENSION_REQUIREMENTS.md`）
- **当前阶段**：**Stage 0.2 — 前期技术验证（PoC）收尾（Active）**
- **定位策略**：现有代码作为**前期技术验证原型**，已证实核心创意与 26.2 关键链路可行（G1–G5 均有实机证据）；补完剩余 5 项不依赖 GUI 重构的后端/渲染/IA 移植技术验证（**T1–T5**）后，即冻结原型并全面转向**通用载具平台（1 包 1 载具 `.zip` 驱动、能搬尽搬 Immersive Aircraft）**正式开发。
- **双线并行边界**：
  - **FlyMe 侧（现在即可换新对话推进）**：`Stage 0.2` 的 **T1 → T2 → T3 → T4（G6）→ T5**，以及 `Phase 1` 的 **`VEHICLE_PACK_SPEC.md`**。
  - **HiOre 侧（已交接可并行推进）**：8 屏设计稿已通过 `jsdesign` MCP 解析落档 `GUI_DESIGN_MAPPING.md`，面向 DeepSeek 维护者的无歧义接口规范已落档 `HIORE_GUI_EXTENSION_REQUIREMENTS.md`；待 HiOre 补齐能力发版且列表弹窗底部搜索/筛选补图后，在 `Phase 4` 按图 1:1 实现。
- **同步状态**：已推送至 `origin/main`（SSH）并同步至 Alioth 项目中枢（`flymetothemcoo`）。

---

## 2. 总体路线图

### 前期技术验证（PoC）
- [x] **Stage 0.1 — 前期调研与需求冻结**：IA 1.21.1/26.2 分支、HiOre、MC 26.2/Fabric API 核对，D1–D17 确认（2026-11-30 ~ 2026-12-02）。
- [ ] **Stage 0.2 — 技术验证收尾（Active，无需 UI 设计稿）**：G1–G5 核心原型已通过；待按下方 §3.2 展开清单补完 **T1–T5**，随后冻结原型代码。

### 通用载具平台化开发（PoC 退出后全面启动）
- [ ] **Phase 1 — 平台规格冻结**：落档 `VEHICLE_PACK_SPEC.md`（1 包 1 载具 `.zip`、JSONC 注释 + IA `VehicleData` 骨架、`<pack_id>:<vehicle_id>`、五版本独立、schema v3 / 协议 v3、IA 类映射表）；`GUI_DESIGN_MAPPING.md` 与 `HIORE_GUI_EXTENSION_REQUIREMENTS.md` 已先行落档（待列表弹窗底部搜索/筛选补图微调）。
- [ ] **Phase 2 — 载具包引擎与资产分发层**：JSONC 剥离解析、`.zip` 安全校验/单包隔离原子热加载、D13 删除清理、`.bbmodel`+外置纹理按 SHA-256 真差量分片与当前服务器隔离缓存。
- [ ] **Phase 3 — 完整移植 IA 核心（替换自造物理）与多模型渲染**：彻底废弃 PoC 自造 `VehicleMotion`/`VehicleProfile`，以侧挂控制器完整移植 IA 26.2 `AircraftEntity`/`EngineVehicle`/`VehicleStat`、`BBAnimationVariables`+mXparser、`MouseFlight`/`VehicleCameraTransform`/`CameraMixin`、`BoundingBoxDescriptor` 统一代理碰撞箱，以及动态 `entity ↔ definitionId` 渲染；支持加力倍速与 `Mcoo-Flight-Simulator` 软兼容开关接口。
- [ ] **Phase 4 — 平台级 8 屏机库 GUI、经济与安全收口**：接入升级后的 HiOre（Fit-Scale 缩放、多内容弹窗、图标按钮、红绿数量槽、跨 Mod 切换抽屉），按 `GUI_DESIGN_MAPPING.md` 1:1 复刻全部 8 屏；补齐背包全量红/绿校验扣料、实例统计、收藏列表、请求限频防重放与 OP 管理命令（D9 主动销毁已弃用）。
- [ ] **Phase 5 — 兼容压测与正式发布**：原版+装 mod 混服稳定性、Sodium/Iris 复验、剥离开发测试钩子、100 实例/带宽最终验收、平台不内置第三方模型与 GPL/LGPL 合规发布。
- [ ] **Phase 6 — 生态扩展**：`GROUND` 地面载具解析器与操控物理、独立示例载具包与 `vehicle.example.jsonc` / `schema/vehicle.schema.json`。

---

## 3. Active 阶段：Stage 0.2 — 前期技术验证收尾（可换对话直接执行）

### 3.1 已完成的核心技术验证（G1–G5）

| ID | 验证项 | 状态 | 可复核证据与真实结论 |
| :--- | :--- | :--- | :--- |
| G1 | 空 mod 服务端 + 原版 26.2 客户端进服 | done | `docs/evidence/G1-server-start.log`、`G1-build.txt`；零同步 registry 污染，原版客户端正常登录游玩 |
| G2 | 代理实体 + 单驾驶员 + owner-only + 红/黄发光 | done | `docs/evidence/G2-proxy.md`；幼年快乐恶魂（红）/矿车（黄）隔离、NBT 锁定与服务端 `UseEntityCallback` 校验通过 |
| G3 | `.bbmodel` 世界渲染 + HiOre `OreModelPreview` PIP + Sodium/Iris | done | `docs/evidence/G3-render.md`；HiOre `26.45.52+26.2` 落地 `OreModelPreview` + `setChromeVisible(false)`；Sodium 0.9.2 + Iris 1.11.4、mXparser 动画与 48 格 LOD 实机通过 |
| G4 | 服务端权威物理原型 + 燃料/耐久 + 四角 HUD + SavedData 持久化/自愈 | done | `docs/evidence/G4-G5-phase4.md`；20 Hz 输入、燃料滑行、HUD 四角像素/OCR 量化、`vehicles.dat` 重启自愈与单测通过（注：自造物理原型将在平台期整体替换为 IA 26.2 移植） |
| G5-PoC | 配置迁移 + 服务端裁决 GUI 网络链路 + 模型字节下发原型 | done | `docs/evidence/G4-G5-phase4.md`；v1→v2 迁移、研发/制造/维修/召唤服务端裁决网络链路与 `ModelDataPayload` 落盘原型通过（注：PoC 流式 GUI 布局不可用，仅算管线验证，正式 GUI 待设计稿重构） |

### 3.2 剩余 5 项技术验证任务卡（无需 UI 设计稿，可直接按卡开工）

> **执行原则**：每项只验证**决定平台架构是否无坑落地**的技术难点，验证完立刻留证到 `docs/evidence/` 并提交推送；不要在原型上过度打磨业务细节（如完整 OP 命令、旧流式 GUI 调样式）。
> **推荐推进顺序**：`T1` → `T2` → `T3`（技术风险最高，亦可前置）→ `T4（G6）` → `T5`。

#### T1：单代理类型多模型动态渲染绑定（`done`，2026-12-09）
- **核心问题**：当前 `FlyMeToTheMcooClient` 将 `HAPPY_GHAST` 写死为 `bamboo_hopper.bbmodel`、`MINECART` 写死为 `biplane.bbmodel`，装 mod 客户端召唤同属 `AIR` 代理的 `biplane` 会渲染成错模型。
- **涉及位置**：`ProxyModelRegistry.java`、`VehicleNetworking.java`、`VehicleRuntime.java`、`VehicleRuntimeRegistry.java`、`ProxyEntityController.java`、`ClientModelCache.java`、`BBModelLoader.java`、`ClientProxyStateRegistry.java`、`ProxyModelRenderer.java`、`FlyMeToTheMcooClient.java`。
- **实机验证结论与证据（`docs/evidence/T1-dynamic-model.md`）**：
  - 核心新增 `ProxyModelRegistry` 维护 `entityId ↔ (definitionId, modelFile)` 并覆写 `ProxyConfigPayload` / `ProxyRemovePayload` 同步与 `STOP_TRACKING`/`store`/`despawn` 清理，严格以 `ServerPlayNetworking.canSend` 隔离原版端；移除 `FlyMeToTheMcooClient` 与 `ProxyModelRenderer` 双模型硬编码，未就绪或非安全路径安全回退原版渲染；
  - 同世界同屏在两具 `minecraft:happy_ghast` 代理上并排正确渲染 `bamboo_hopper.bbmodel`（58 objects）与 `biplane.bbmodel`（9 objects）且隐藏原版恶魂（[t1-two-air-models.png](docs/evidence/t1-two-air-models.png)），`store` 收纳 `biplane` 后即时解绑移除（[t1-after-remove.png](docs/evidence/t1-after-remove.png)）；
  - 纯净原版 26.2 客户端 `T1Vanilla` 正常进服见两只幼年红色发光快乐恶魂且零报错；`ProxyModelRegistryTest` 与 `./gradlew check`（含 `docsCheck`）全绿通过。

#### T2：1 包 1 载具 `.zip` 磁盘资产（含外置 `.png`）真差量分发 + 单包隔离热加载 + D13 清理（`done`，2026-12-09）
- **核心问题**：当前 `VehicleService` 仍从 jar 内 `/assets/` 读模型且每次开 GUI 全量发 `.bbmodel`（不发外置 `.png` 纹理）；`reload` 未实现单包损坏保留旧快照与 D13 删除清理。
- **涉及位置**：`core/pack/*`、`PackZipLoader.java`、`DefinitionLoader.java`、`DefinitionManager.java`、`PackSyncManager.java`、`VehicleCleanup.java`、`VehicleService.java`、`VehicleProtocol.java`、`ClientModelCache.java`、`ProxyEntityController.java`、`BBTexture.java`、`BBModelLoader.java`、`BBModelRenderer.java`。
- **实机与单测结论（`docs/evidence/T2-pack-sync-reload.md`）**：
  1. 落地 `core/pack/` 纯 Java 状态机（`JsoncStripper`、`PackSecurity`、`AssetDiff`、`PackReloadPlanner`、`PackCleanupPlan`）与 `PackZipLoader`，在 `config/flymetothemcoo/packs/*.zip` 实现 1 包 1 载具安全加载、JSONC 剥离、单包错误隔离及原子快照保留；
  2. 新增 `ClientHelloPayload` + SHA-256 限速队列（`PackSyncManager`）+ `ClientModelCache` 按服磁盘缓存与 `DynamicTexture` 注册；实机验证首次冷入服同步 2 份磁盘 `.zip` 包（`t2pack:sky_hopper` 青蓝 + `t2pack:crimson_biplane` 绯红，[t2-disk-packs-render.png](docs/evidence/t2-disk-packs-render.png)）、二次重连发送 `0` 字节（`knownHashes=8 -> deltaAssets=0`）、仅改单包纹理热加载仅下发 `1` 份 PNG（[t2-after-texture-reload.png](docs/evidence/t2-after-texture-reload.png)）、损坏及 `../escape.txt` 包错误隔离保留旧快照；
  3. 落地 `VehicleCleanup` D13 清理，删包 `reload` 后即时安全下机、`ProxyRemovePayload` 销毁代理并清空 `VehicleStore` 实例/制造槽/解锁与客户端缓存（[t2-after-d13-delete.png](docs/evidence/t2-after-d13-delete.png)）；纯净原版 26.2 客户端 `T2Vanilla` 全程零报错；`./gradlew check`（含 `docsCheck`、`core/pack/*Test`、`PackZipLoaderTest`）全绿通过。

#### T3：IA 26.2 核心移植验证（统一代理碰撞箱 + 侧挂物理/动画 + `MouseFlight` 与自定义相机）（`done`）
- **核心问题**：验证“能搬尽搬 IA 26.2”最核心的 3 处解耦风险——不注册自定义 `EntityType` 时，IA 物理、相机与统一碰撞箱能否无缝嫁接到原版 `HappyGhast` / `Minecart` 代理实体上。
- **IA 源码参考**：本地 `.research/ia-262-src/` 中的 `AircraftEntity`、`EngineVehicle`、`VehicleStat`、`BBAnimationVariables`、`MouseFlight`、`VehicleCameraTransform`、`CameraMixin`、`CameraAccessorMixin`、`BoundingBoxDescriptor`、`VehicleEntity`。
- **实机与单测结论（`docs/evidence/T3-ia-port-hitbox-camera.md`）**：
  1. **统一碰撞箱（`ProxyEntityAdapter` + `EntityDimensionsMixin` / `LivingEntityDimensionsMixin`）**：`AIR`（`3.00×1.50×3.00`）与 `GROUND`（`1.80×1.00×1.80`）均实机拦截重叠方块放置（`testplace`）；核实 MC 26.2 `HappyGhast.sanitizeScale` 硬限制 `scale <= 1.0f`，幼年代理（`0.95×0.95`）在原版客户端不能放大，但服务端统一 AABB + `blocksBuilding` 权威回滚阻断，杜绝卡方块掉血（含 Phase 3 成年代理可选权衡结论）；
  2. **侧挂物理与 mXparser 动画（`VehicleSimulation` 替换 `VehicleMotion` / `VehicleProfile`）**：单测与实机完整跑通起滑离地 → 盘旋爬升（`roll=-18.77°`、`pitch=-52.85°`、`11.88 m/s`）→ 绝对 Y 限高（`78.00` 严守不越界）→ `fuel=0` 滑翔落地；`BBAnimationVariables`（`engine_rotation` `0→404.41`、`pressing_interpolated_*`）驱动实机像素变化 `8.87%`；
  3. **相机与 `MouseFlight` + 原版零污染**：第一人称驾驶位/相机偏移、第三人称距（`6.0`）、`MouseFlight` 准星与机头指示、下机完全恢复均截图验证（Sodium 0.9.2 + Iris 1.11.4）；未装 mod 原版 26.2 客户端 `T3Vanilla` 正常进服零报错。

#### T4（G6）：双端打包、HiOre 服务端隔离与 GPL/LGPL 合规验证（`done`，2026-12-10）
- **核心问题**：原 `fabric.mod.json` 写死 `"depends": { "hiore": "*" }` 且 `adapter-262/build.gradle` 内嵌 5 个 HiOre jar，与 `NOTICE` 独立依赖声明及 HiOre `"environment": "client"` 定位冲突；`standaloneJar` 未将 `:flymetothemcoo-core` 写入 `fabric.mod.json` `jars` 数组；生产包默认暴露 `GuiAutoPilot` / `demo` 与测试子命令。
- **涉及位置**：`fabric.mod.json`、`adapter-262/build.gradle`、`DevHooks.java`、`DevHooksTest.java`、`client/hiore/HiOreSupport.java`、`HiOreScreens.java`、`FlyMeToTheMcooClient.java`、`ProxyEntityController.java`、`NOTICE`、`README.md`。
- **实机与合规验证结论（`docs/evidence/T4-G6-packaging.md`）**：
  1. **打包与许可自洽**：确认 HiOre 为 `environment: "client"` / `LGPL-3.0-only`，定案为**独立客户端依赖（不 JiJ 内嵌）**；`fabric.mod.json` 将 `hiore` 移至 `recommends`（`>=26.45.52+26.2`），`build.gradle` 移除 5 个 HiOre `include`、改用 `include project(':flymetothemcoo-core')` + `MathParser.org-mXparser:5.2.1`；审计 `standaloneJar` 确认根含 `LICENSE`/`NOTICE`、`META-INF/jars/` 仅含 `core` 与 `mXparser`（零 `hiore-*`），`NOTICE` 与 `README.md` 同步一致；
  2. **客户端隔离与开发钩子门控**：新增 `HiOreSupport`/`HiOreScreens` 隔离所有 `dev.hiore.*` 类加载，新增 `DevHooks` 统一以 `-Dflymetothemcoo.devHooks=true` 门控全部 probe / `GuiAutoPilot` / `demo` 与开发子命令；`DevHooksTest`（6/6）与 `./gradlew check`（含 `docsCheck`）全绿零警告；
  3. **真实 `standaloneJar` 四端实机验证**：干净独立专用服（仅 Fabric Loader + Fabric API + `standaloneJar`，无 HiOre）`2.240s` 正常启动且 `/flymetothemcoo reload` 可用、开发子命令不可见；官方原版 26.2 客户端 `T4Vanilla` 零报错进服；Fabric 客户端无 HiOre（52 mods）正常启动、世界渲染/骑乘/HUD 数据链路正常并安全提示缺失 HiOre；Fabric 客户端含独立 HiOre jar（53 mods）正常加载 Garage 与 3D 预览。

#### T5：100 实例服务端 tick 与资产分发带宽基线实测（`pending`）
- **核心问题**：`AGENTS.md` 铁律十一要求 100 实例稳态 < 1 ms/tick 及带宽可复核实测，目前全为估算。
- **验证切口**：
  1. 编写可复现的压测命令或基准测试：在服务端生成 100 个活跃/托管载具实例（跑完 T3 的 IA 侧挂物理步进），采样连续 200+ ticks 的平均/P95/P99 tick 耗时；
  2. 在 T2 真差量分发链路上统计单客户端首次同步（`.bbmodel` + `.png` 原始与压缩字节）与二次重连差量同步的真实收发字节数。
- **通过标准与证据（`docs/evidence/T5-perf-bandwidth.md`）**：
  - 产出含测试环境（CPU/JVM/MC 版本）、复现步骤、平均/P95 tick 耗时与真实带宽记录的基准报告，确认满足或记录需在平台期优化的具体瓶颈。

### 3.3 退出 Stage 0（全面转向平台化开发）的条件

1. **T1–T5** 全部通过并在 `docs/evidence/` 留存可复核证据；
2. 无阻碍载具包平台的未知 MC 26.2 / Fabric / HiOre / IA 移植技术盲区；
3. 冻结当前原型实现，进入 **Phase 1**：先落档 `VEHICLE_PACK_SPEC.md`；收到用户即时设计稿（SVG + @2x PNG）后落档 `GUI_DESIGN_MAPPING.md` 并统一敲定 HiOre 布局原语扩展。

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
