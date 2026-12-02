# Fly Me to the Mcoo — 前期调研与可行性分析（已归档）

> **状态：已归档（Archived，2026-12-02）**。本报告记录了 Phase -1 / Phase 0 前期技术验证（G1–G5）的调研依据与可行性结论，核心路线已证实可行，**本文档自此冻结不再更新**。
> 后续活文档入口：开发宪法见根目录 `AGENTS.md`；现行需求与 D1–D14 决策见 `REQUIREMENTS.md`；最新进度与平台化路线见 `PLAN.md`。
>
> **历史勘误说明（阅读正文时请注意）**：
> 1. 正文 §4.1 提及“原版会同步 scoreboard tags”已被 G3 实测推翻（scoreboard tags 仅服务端保存，客户端需通过其他同步标识/payload 获取载具定义）。
> 2. 正文 §4.3 提及“切子服”、§4.7 提及“维修状态 `REPAIRING`”、§8 提及 HiOre `26.44.52` 均为早期历史记录，已被 D7（即时维修）、D12（单一生存服，不做跨服）及 HiOre `26.45.52+26.2` 取代。
> 3. 2026-12-01 起项目已确定在收尾技术验证后全面转向“通用载具包平台”，平台化技术评估将在 `VEHICLE_PACK_SPEC.md` 中另行展开。

> 历史元信息（Draft 0.7，2026-12-01）：调研对象：ImmersiveAircraft 1.21.1 与官方 26.2 分支、HiOre（26.2）、Minecraft 26.2 本地 jar、Fabric API 0.161.0+26.2。

---

## 1. 结论摘要

**总体可行；G1–G5 已通过，G6 待打包，G7（跨服）已取消（D12 作废）；平台化（载具包）另外评估。**

### 1.1 可行的核心依据

1. **未装客户端进服**不依赖自定义 registry：只要服务端不注册任何会参与客户端同步的 `EntityType` / `Item` / `Block` / `SoundEvent` / `ParticleType` / `MenuType` / `RecipeType` / `Attribute` / `DataComponentType` 等内容，原版 26.2 客户端可以正常登录。载具用原版实体作代理即可。
2. **代理实体可行**：26.2 的 `HappyGhast` 原版最多 4 名乘客，`Minecart` 可骑乘；`Entity.startRiding(Entity, boolean, boolean)` 可在服务端强制上车；发光颜色可用原版 scoreboard team 实现。本项目固定单驾驶员，风险低于多人方案。
3. **装 mod 客户端渲染替换可行**：26.2 的实体渲染仍是两阶段（`extract` + `submit`），`EntityRenderer.submit(PoseStack, SubmitNodeCollector, CameraRenderState)` 可用；`SubmitNodeCollector.submitCustomGeometry(PoseStack, RenderType, CustomGeometryRenderer)` 可提交自定义 `.bbmodel` 几何。GUI 侧 `GuiGraphicsExtractor.entity(...)` 支持原版实体 PIP，但自定义模型预览需要扩展 HiOre。
4. **网络可行**：Fabric `PayloadTypeRegistry.clientboundPlay().registerLarge(...)` 支持大于原版限制的 payload 分片；`ServerPlayNetworking.canSend(player, type)` 可判断客户端是否安装 mod；`send` 可下发模型与状态。
5. **服务端主导分发可行**：服务端是定义/模型唯一事实源；客户端按 SHA-256 缓存，首次同步、之后只同步变更。按当前两份模型与配置估算，首次同步原始约 **150 KiB/客户端**，压缩后约 **80 KiB/客户端**；100 人首次约 **8 MiB（压缩）**，不构成带宽瓶颈。
6. **HUD 可行**：HiOre 没有 HUD 宿主，但 Fabric `HudElementRegistry` + `HudElement.extractRenderState(GuiGraphicsExtractor, DeltaTracker)` 可在 adapter 内实现轻量 HUD；四角位置、只显示速度/燃料/耐久。

### 1.2 已确认的关键决策（2026-11-30）

- **D1 许可**：GPL-3.0-only，直接复用 ImmersiveAircraft 模型与控制代码；发布提供 LICENSE/NOTICE/源码/署名。
- **D2 未装客户端**：仅观察，不打开 GUI、不驾驶、不召唤、不乘坐。
- **D3 乘员**：所有载具仅 1 名驾驶员；AIR 幼年快乐恶魂（小号），GROUND 矿车；不设乘客位。
- **D4 燃料**：保留；使用原版熔炉燃料（26.2 `FuelValues`）；加注/维修全部在自定义 GUI。
- **D5 3D 预览**：扩展 HiOre，新增 `OreModelPreview` + 平台接口。
- **D6 血量归零**：最低耐久 + 失去动力 + 滑行 + 必须维修；不摧毁、不掉落。
- **D7 节奏**：**已修订**：即时完成，无 CD/队列/离线等待；研发扣经验、制造逐项提交材料；不可取消、不返还（2026-11-30）。
- **D8 召唤**：无召唤冷却；每玩家同时仅 1 个 ACTIVE；召唤新载具自动收纳旧载具；保留维度/距离/空间校验。
- **D9 归属**：仅召唤者本人使用；不可共享/乘坐/转让；其他玩家仅观看；销毁不返还，10s 倒计时/二步确认。
- **D10 HUD**：四角任选；仅速度、燃料、耐久；可关闭。
- **D11 目录**：模型/配置统一放 `config/flymetothemcoo/`；服务端分发，客户端只缓存。
- **D12 部署**：**已作废（2026-12-01）**改为单一生存服；不做跨服（G7 取消）。
- **D13 删除定义**：reload 后立即从 GUI/世界删除，不返还任何材料。
- **D14 粒子**：只用原版粒子；不注册自定义 `ParticleType`。

### 1.3 仍需 Gate 验证的关键点

- **幼年快乐恶魂单驾驶员视觉**：体型、座位位置、`isFlyingVehicle() = !isBaby()` 仍需原版客户端实机截图。
- **26.2 渲染复用与代理适配**：ImmersiveAircraft 已有官方 `26.2` 分支；其 `VehicleEntityRenderer.submit(...)` 已通过 `DeferredRenderBuffer.submit(SubmitNodeCollector)` 适配 26.2，`BBModelRenderer` 仍使用 `PoseStack`/`VertexConsumer` 但被封装在 deferred buffer 中。本项目应复用该路径，只需把渲染宿主从自定义 `VehicleEntity` 改成代理实体（`HappyGhast`/`Minecart`），不再从零重写。
- **非 owner 交互拦截**：未装客户端右键代理实体可能触发原版骑乘；必须服务端拒绝并 Gate 验证。
- **部署**：单一生存服，不做跨服；payload/缓存只在单服内。
- **HUD**：HiOre 无 HUD 宿主，需 adapter 用 Fabric HUD API 实现。
- **热加载/安全/缓存**：模型分片、原子切换、路径/大小/频率校验、差量同步。

### 1.4 Gate 最新状态（2026-11-30）

- **G1 通过**：原版 26.2 客户端登录、移动、交互正常，无 registry/未知 ID 错误。
- **G2 通过**：原版客户端看到幼年快乐恶魂 + 红色发光、矿车 + 黄色发光；装 mod 客户端只看到模型、不重复原版实体；owner-only 由服务端 `UseEntityCallback` 校验（非 owner 实机右键因窗口焦点限制留一次手动复验）。
- **G3 通过**：HiOre `OreModelPreview`（26.44.52）+ FlyMe 自定义 PIP 渲染真实 `.bbmodel`；mXparser 动画与 48 格 LOD 回退生效；Sodium 0.9.2 + Iris 1.11.4 实机不崩。证据见 `docs/evidence/G3-render.md`。
- **下一步**：G6 许可打包；G7 取消（不做跨服）；平台化（载具包）规格另立文档。

---

## 2. 调研事实

### 2.1 ImmersiveAircraft（1.21.1 / 26.2）

| 项 | 事实 | 证据 |
| :--- | :--- | :--- |
| 许可 | GPL-3.0 | 仓库 LICENSE |
| 1.21.1 基线 | Java 21、Fabric Loader 0.18.1、Fabric API 0.104.0+1.21.1、Loom 1.13.4 | 1.21.1 `gradle.properties` |
| 26.2 官方分支 | Java 25、Fabric Loader 0.19.5、Fabric API 0.160.0+26.2、Loom 1.17.20 | 26.2 分支 `gradle.properties` |
| 模型格式 | BlockBench 原生 `.bbmodel`（format 4.10 / 4.9） | `assets/immersive_aircraft/objects/*.bbmodel` |
| 目标模型 | `bamboo_hopper.bbmodel` 51,285 B；`biplane.bbmodel` 38,470 B | 文件列表 |
| 纹理 | 竹制浮筒飞机外置 `textures/entity/bamboo_hopper.png` 56,743 B；双翼机 `.bbmodel` 内嵌 base64 纹理 | 模型/资源目录 |
| 载具配置 | `data/immersive_aircraft/aircraft/*.json`，按 datapack 资源重载 | `VehicleDataLoader` |
| 配置字段 | `properties` + `inventorySlots` + `weaponMounts` + `passengerPositions` + `boundingBoxes` + `trails` | `VehicleData.java` |
| 物理参数 | `fuel`、`yawSpeed`、`pitchSpeed`、`engineSpeed`、`acceleration`、`friction`、`horizontalDecay`、`verticalDecay`、`brakeFactor`、`pushSpeed`、`glideFactor`、`driftDrag`、`lift`、`rollFactor`、`groundPitch`、`wind`、`mass`、`groundFriction`/`waterFriction` 等 | `bamboo_hopper.json` / `biplane.json` |
| 控制核心 | `EngineVehicle`（引擎/燃料）、`AircraftEntity`（滚转/滑翔/风）、`AirplaneEntity`（推力/升力）、`BambooHopperEntity` / `BiplaneEntity`（差异） | 源码 |
| 客户端输入 | 油门/按键读取后通过 `EnginePowerMessage` 同步；服务端 tick 模拟 | `EngineVehicle.setEngineTarget` / `AirplaneEntity.updateController` |
| 网络 | 自定义 Cobalt `Message` / `NetworkHandler` | `cobalt/network` |
| 渲染（1.21.1） | `BBModelRenderer` + `PoseStack` + `MultiBufferSource` + `RenderType.entityCutout` | 1.21.1 `BBModelRenderer.java` |
| 渲染（26.2） | `VehicleEntityRenderer.submit(...)` + `DeferredRenderBuffer.submit(SubmitNodeCollector)`；`BBModelRenderer` 仍写 `VertexConsumer`，由 deferred buffer 收集 | 26.2 `VehicleEntityRenderer.java` / `DeferredRenderBuffer.java` |

> **调研纠错（2026-11-30）**：此前只查了默认 `1.21.1` 分支，误判为“必须重写 26.2 渲染”。实际官方 `26.2` 分支已存在并完成 `SubmitNodeCollector` 适配；应复用，不应重写。

**可复用**：

- 载具定义字段与两份现有配置（可平移为 `vehicle.json`）。
- 物理/控制数学（`VehicleStat` 中的公式、`AirplaneEntity` 推力/升力、`AircraftEntity` 滚转/滑翔/风）。
- `.bbmodel` 模型、纹理、座位、碰撞箱、尾迹描述。
- 26.2 分支的 `BBModelRenderer`、`DeferredRenderBuffer`、`BBModel` 解析/动画/LOD；只需将渲染宿主从 `VehicleEntity` 适配到代理实体。

**必须重写/移除**：

- 自定义 `EntityType` 注册与 `VehicleEntity` 实体（会破坏未装客户端兼容）。
- 自定义 `VehicleEntity` 渲染宿主与 Cobalt 网络；26.2 渲染/模型路径可复用，但必须改成代理实体渲染器与配置模型加载器。
- Cobalt 网络层（改用 Fabric `CustomPacketPayload` + `registerLarge`）。
- 物品、合成表、武器、升级、库存 GUI、配置界面。
- 自定义 `SoundEvent` / `ParticleType` 注册（D14：只用原版粒子）。

### 2.2 HiOre（26.2）

| 项 | 事实 | 影响 |
| :--- | :--- | :--- |
| 定位 | client-only、OreUI 风格前置 UI 库 | 不能用于服务端逻辑 |
| 基线 | 26.2、Loader 0.19.3、Fabric API 0.161.0+26.2、Loom 1.19.4、Java 25、无 mappings | 与本项目目标一致 |
| 控件 | 29 项（`OreTabView`/`OreVirtualList`/`OreScrollPane`/`OreButton`/`OreProgressBar`/`OreItemGrid`/`OreEntityPreview` 等） | 足够搭建仓库/研发/制造/维修 |
| 挂载 | `HiOreHost.mount(screen, scene)` 一条式 | GUI 开发成本低 |
| 3D | `OreEntityPreview` 只渲染原版实体；`CustomRenderContext` 只有 `rect/roundedRect/outline/text/icon` | **无自定义模型预览** |
| HUD | 未发现 HUD 宿主/控件；只有 Screen 宿主 | **HUD 需 adapter 用 Fabric API** |
| 独立缩放 | `OreGuiScale` / `renderScale` | GUI 与 PIP 需正确换算 |
| 许可 | LGPL-3.0-only；部分 vendored taffy MIT | 依赖合规 |

**缺口与方案**：

1. **3D 模型预览**：新增 `OreModelPreview`（第 30 控件）+ `IModelPreviewHandle` + `IModelPreviewRenderer` 平台接口；adapter 用 PIP/自定义 render state 渲染 `.bbmodel`。D5 已确认。
2. **HUD**：HiOre 无 HUD 宿主；首期在 adapter 用 Fabric `HudElementRegistry.addLast(...)` + `HudElement.extractRenderState(GuiGraphicsExtractor, DeltaTracker)` 实现轻量 HUD。视觉可复用 HiOre 的字体/Token 查询，但不新增 HiOre 控件；若未来要求 HUD 也完全 OreUI 化，再评估 HiOre HUD host。

### 2.3 Minecraft 26.2（本地 jar 核对）

| 事实 | 值/签名 | 用途 |
| :--- | :--- | :--- |
| `HappyGhast` 最大乘客 | 原版 `MAX_PASSANGERS = 4` | 本项目固定 1 名驾驶员 |
| 幼年快乐恶魂 | `BABY_SCALE = 0.2375f`；`isFlyingVehicle() = !isBaby()` | 本项目选幼年小号，仅 1 名驾驶员；可被服务端强制骑乘 |
| `canAddPassenger` | 仅 `getPassengers().size() < 4` | 不限制幼年；服务端仍须只允许 owner 上车 |
| 骑乘 API | `Entity.startRiding(Entity, boolean, boolean)` | 服务端强制/校验驾驶员 |
| 乘客位置 | `Entity.getPassengerAttachmentPoint(...)` 使用 `EntityAttachments` 的 `PASSENGER` 点 | 座位由原版 attachments 决定，未验证幼年表现 |
| 实体渲染 | `EntityRenderer.submit(S, PoseStack, SubmitNodeCollector, CameraRenderState)` | 自定义模型世界渲染入口 |
| 自定义几何 | `SubmitNodeCollector.submitCustomGeometry(PoseStack, RenderType, CustomGeometryRenderer)` | `.bbmodel` 面提交 |
| 渲染类型 | `net.minecraft.client.renderer.rendertype.RenderTypes` 提供 entity cutout 类工厂 | 需按 26.2 签名核对具体方法 |
| GUI PIP | `GuiGraphicsExtractor.entity(EntityRenderState, float, Vector3fc, Quaternionfc, Quaternionfc, int, int, int, int)` | 原版实体预览；自定义模型需另走 PIP |
| 渲染器查找 | `EntityRenderDispatcher.getRenderer(T)` / `extractEntity` / `submit` | 可 mixin 替换代理实体渲染 |
| 注册渲染器 | Fabric 建议 `EntityRenderers.register(EntityType, provider)`；`EntityRendererRegistry` 已弃用 | 客户端注册入口 |
| 实体状态 | `EntityRenderState.passengerOffset` | 驾驶员/座位视觉偏移的可用字段 |
| 燃料 | `ServerLevel.fuelValues()` → `FuelValues.isFuel(ItemStack)` / `burnDuration(ItemStack)` | 原版熔炉燃料 |
| HUD | Fabric `HudElementRegistry` + `HudElement.extractRenderState(GuiGraphicsExtractor, DeltaTracker)` | 轻量 HUD |
| 存档数据 | `ServerLevel.getDataStorage()` / `SavedData` | 载具持久化 |
| 团队/发光 | `Team` + `Scoreboard` + `Entity.setGlowingTag(true)` | 红/黄发光 |
| 伤害事件 | Fabric `ServerLivingEntityEvents.ALLOW_DAMAGE` / `AFTER_DAMAGE` | 代理实体伤害映射 |
| 命令 | Fabric `CommandRegistrationCallback` | `reload` 等命令 |

> 注意：26.2 的 GUI 使用 `Matrix3x2fStack`，世界实体渲染仍使用 `PoseStack`；两者不可混淆。

### 2.4 Fabric API（0.161.0+26.2）

| 事实 | 签名 | 用途 |
| :--- | :--- | :--- |
| 大 payload | `PayloadTypeRegistry.clientboundPlay().registerLarge(type, codec, maxPacketSize)` | 模型分片传输 |
| 客户端检测 | `ServerPlayNetworking.canSend(ServerPlayer, CustomPacketPayload.Type<?>)` | 判断是否装 mod |
| 发送 | `ServerPlayNetworking.send(ServerPlayer, CustomPacketPayload)` | 状态/模型下发 |
| 接收 | `ClientPlayNetworking.registerGlobalReceiver(type, handler)` | 客户端处理 |
| 连接事件 | `ServerPlayConnectionEvents.JOIN` / `ClientPlayConnectionEvents` | 握手/下发定义 |
| 实体事件 | `ServerLivingEntityEvents.ALLOW_DAMAGE` 等 | 伤害拦截 |
| HUD | `HudElementRegistry.addLast(Identifier, HudElement)` | 轻量 HUD |
| 命令 | `CommandRegistrationCallback.EVENT` | 管理命令 |

---

## 3. 推荐架构

### 3.1 模块划分（建议）

```
flymetothemcoo-core          纯 Java：定义模型、物理、状态机、成本、协议 DTO、校验
flymetothemcoo-adapter-262   唯一可触碰 MC 26.2 / Fabric：实体代理、网络、渲染、HUD、命令、生命周期
flymetothemcoo-mod           资源、fabric.mod.json、打包、语言文件、默认载具模板
```

依赖方向：

```
core ← adapter-262 ← mod
```

- `core` 不依赖 MC/Fabric/Gson/AWT/Swing；物理与协议对象可单测。
- `adapter-262` 内含 `server` / `client` 包；客户端包只在物理客户端加载（`ClientModInitializer`），专用服务器不得加载。
- `mod` 只放资源与打包配置，不放业务代码。

> 若后续需要更严格的平台无关 server/client，可再拆 `server`/`client` 模块；首期不建议，避免过度设计。

### 3.2 关键类型草案（不写实现）

| 类型 | 职责 |
| :--- | :--- |
| `VehicleDefinition` | 解析后的不可变定义；含 schema 版本、模型哈希、物理参数、成本 |
| `VehicleDefinitionRegistry` | 定义快照、原子切换、错误隔离、按 ID 查找 |
| `VehiclePhysics` | 纯 Java 物理状态机；输入 → 加速度/姿态 → 位置 |
| `VehicleInstance` | 实例 UUID、owner、定义 ID、血量、燃料、位置、状态 |
| `VehicleManager` | 实例生命周期、召唤/收纳、持久化、恢复、owner-only |
| `ProxyEntityController` | 代理实体的生成、属性、位置/旋转、team、tag、单驾驶员 |
| `DefinitionSync` | 定义版本 + manifest + 模型分片 + hash 校验 + 缓存 |
| `VehicleRenderer` | 客户端代理实体识别、隐藏原版、渲染 `.bbmodel`、驾驶员偏移 |
| `VehicleHud` | 四角 HUD（速度/燃料/耐久） |
| `VehicleScreen` | HiOre 图鉴/机库/详情页 |
| `ModelPreview` | GUI 内 3D 模型预览（HiOre 扩展点） |

---

## 4. 关键技术方案与可行性

### 4.1 未装客户端可见性（可行性：高，需 Gate G1/G2）

方案：

- 服务端不注册任何同步 registry 内容，只生成原版 `HappyGhast`/`Minecart`。
- 代理实体设置：`setNoAi`（Mob）、`setNoGravity`、`setSilent`、`setInvulnerable`、`setPersistenceRequired`、`noPhysics = true`；每 tick 由服务端设置位置/旋转。
- 发光：`setGlowingTag(true)` + scoreboard team color（AIR=RED，GROUND=YELLOW）；team 的 name tag/death message/collision 规则设为不干扰玩家。
- 类型/实例 ID：`addTag("flymetothemcoo:vehicle")` + `flymetothemcoo:type:<id>` + `flymetothemcoo:instance:<uuid>`；原版会同步 scoreboard tags。
- **单驾驶员 + owner-only**：代理实体只允许 owner 上车；非 owner 的骑乘/交互请求由服务端拒绝；未装客户端仅观看。
- 未装客户端不会收到自定义 payload；只看到代理实体与发光。

风险：

- 幼年快乐恶魂体型小（0.2375 缩放），单名驾驶员位置可能悬空/偏移；需要实机截图。
- 矿车只支持 1 人；本项目所有载具均为单驾驶员，因此可接受。
- 未装客户端右键代理实体可能触发原版骑乘/交互；需要 `UseEntity`/交互拦截与 Gate 验证。
- 代理实体可能被其他 mod/原版机制（拴绳、喂养、繁殖、AI）干扰；需要拦截交互、NoAI、tag 自检。

### 4.2 装 mod 客户端渲染替换（可行性：中高，需 Gate G3）

方案：

- 客户端识别 proxy tag；通过 `EntityRenderDispatcher.getRenderer` mixin 或 `EntityRenderers.register` 返回自定义 `EntityRenderer`。
- 复用 ImmersiveAircraft 26.2 的 `DeferredRenderBuffer` 模式：`BBModelRenderer` 把顶点写入 deferred buffer，代理实体 renderer 在 `submit(state, PoseStack, SubmitNodeCollector, CameraRenderState)` 中调用 `DeferredRenderBuffer.submit(collector)`。
- 渲染宿主从 `VehicleEntity` 改为代理实体/载具运行时（`VehicleRenderHost`）；`BBModelRenderer` 的泛型/`ModelPartRenderHandler` 需解耦，避免把自定义实体注册带进来。
- 原版代理实体不渲染；驾驶员仍由原版玩家 renderer 渲染。
- 远距离 LOD：使用 `.bbmodel` 的 `lod0`/`lod1` 骨骼或降低细节；极远距离可回退原版代理实体。
- 第一人称：驾驶时隐藏自身模型/调整相机；需 Gate 验证。

风险：

- 26.2 分支已给出 `RenderTypes.entityCutout`/`DeferredRenderBuffer` 用法；仍需核对代理实体 renderer 的批次/排序/深度。
- 复用 IA 26.2 代码时不要把自定义 `EntityType`/`VehicleEntity` 注册带入本项目；模型/渲染层需适配代理宿主。
- 与 Sodium/Iris 的兼容性未知；不得使用 raw OpenGL。
- 驾驶员位置偏移：客户端可对驾驶员渲染做视觉平移，但不能改服务端实际位置；单驾驶员已降低风险。

### 4.3 服务端权威物理与输入（可行性：高，需 Gate G4）

方案：

- 客户端每 tick 采集油门/前后/左右/刹车，20 Hz 发送 `ControlInput(seq)`。
- 服务端校验驾驶员、owner、实例、距离、频率；将输入写入运行时；每 tick 用 `VehiclePhysics` 计算新位置/姿态。
- 代理实体 `noPhysics`，服务端设置位置；原版实体追踪器负责附近客户端同步。
- 客户端对代理实体做插值/平滑；首期不做完整预测回滚，后续可加。
- 重连/切维度/切子服：以服务端实例数据为准，客户端丢弃本地预测。

风险：

- 高延迟下手感偏“重”；可通过客户端预测 + 服务端校正优化，但增加复杂度。
- 原版实体位置同步频率/传送包可能造成抖动；需 Gate 实测 `setPos`/`teleportTo` 策略。

### 4.4 热加载、删除与模型分发（可行性：高，需 Gate G5）

方案：

- 服务端扫描 `config/flymetothemcoo/vehicles/<id>/`；解析 JSON/模型，计算 SHA-256。
- 全量校验通过后构建新 `DefinitionRegistry` 快照；失败保留旧快照，记录具体文件/字段错误。
- 通过 `registerLarge` 分片下发定义元数据 + `.bbmodel` + 纹理；客户端按 hash 缓存，重复 join 只发缺失/变更。
- 客户端解析 `.bbmodel`（Gson 在 adapter；核心模型纯 Java），创建渲染资源；失败回退旧模型并 toast。
- `/flymetothemcoo reload` 后广播 `Manifest`；客户端只拉取变更；GUI 重新拉取定义。
- **删除定义并 reload 后立即移除实例、代理实体、GUI 条目与客户端缓存，不返还材料**（D13）。

风险：

- 模型/纹理大小、面数、动画采样可能影响加载/帧率；需上限与 LOD。
- 正在运行的载具使用旧定义还是新定义需定策略；建议“现有实例保持旧快照，新召唤用新快照”，reload 后收纳再召唤即更新。
- 删除定义时必须保证原子清理，避免 GUI/世界短暂不一致。

### 4.5 GUI、3D 预览与 HUD（可行性：中高，依赖 HiOre 扩展 + Fabric HUD）

方案：

- **浏览器式单窗口**：标题栏 `Fly Me to the Mcoo!` + 右侧 `×`（`OreButton`）；第二排 `OreTabs`（`TabPlacement.TOP`）固定 `仓库/研发/设置`。关闭由 `×` 或客户端打开快捷键完成；标签本身不关闭。
- **左侧列表**：HiOre 无通用 Grid，用 `OreVirtualList` 每行 3 张载具卡片（虚拟化、行高固定），底部 `OreTextField` 搜索 + 两个 `OreToggle`（飞行/地面）过滤。卡片显示名称、类型、状态。
- **右侧详情**：`OreModelPreview` 无边框模式（`setChromeVisible(false)`）；仓库页下方 `OreProgressBar`（耐久/燃料）+ `OreItemSlot` 提交框 + `OreButton`（维修/召唤/燃料/收纳）；研发页下方材料清单（`OreItemSlot` 逐项提交）+ 解锁/制造按钮。
- **研发/制造整合（即时）**：研发只扣经验，点击立即 `UNLOCKED`；制造逐项提交材料，已提交数量保存在玩家制造槽，全部到齐后点击即时生成实例并进入 `STORED`。无 CD/队列/离线等待；不可取消、不返还（D7 修订）。
- **维修即时**：点击扣材料立即修复；销毁仍保留 10s/二步确认（D9，防误触）。
- **设置页**：HUD 四角（`OreChoiceBox`）、HUD 开关（`OreToggle`）、打开 GUI 快捷键（`OreKeybind`，默认 `H`）、协议版本/客户端缓存/诊断文本。
- **无边框预览**：HiOre `OreModelPreview` 新增 `setChromeVisible(boolean)`；false 时不画 WELL/边框/占位底，只提交模型；交互、裁剪、占位文字仍由控件负责。虚线只是设计稿标注，运行时不绘制。
- **HUD**：仍用 Fabric `HudElementRegistry` + `HudElement`，四角配置，只显示速度/燃料/耐久（D10）；设置页直接改客户端状态。

风险：

- HiOre 无边框 API 需发版（26.45+ 示例）；本项目升级后才能实现真正的无底色预览。
- 无通用 Grid 控件，`OreVirtualList` 行内卡片需要自定义行工厂；3 列布局在窄窗口下要降级为 2/1 列。
- 逐项提交的“已提交材料”必须持久化（SavedData/PlayerAttachment），否则重登丢失；G5 一并落。
- PIP 与 GUI 缩放/裁剪/深度需严格测试；无边框时模型边缘可能溢出控件，须由 `OreModelPreview` 的 scissor 裁剪兜底。
- **跨仓方案见 `HIORE_MODEL_PREVIEW.md`**：HiOre 只落通用控件/API（LGPL），本项目 adapter 落 `.bbmodel` 渲染（GPL），不把 IA 派生代码复制进 HiOre。
- HUD 与 GUI scale/四角避让需实测；HUD 不应遮挡原版状态栏。

### 4.6 持久化与自动收纳（可行性：高，需 Gate G4；跨服已取消）

方案：

- 世界 `SavedData` 保存实例：UUID、owner、定义 ID、血量、燃料、维度、位置、状态。
- 代理实体只存实例 UUID tag；`ServerEntityEvents`/tick 校验实体与实例一致。
- 启动时加载实例：`ACTIVE` 且区块已加载则恢复代理实体；否则转为 `STORED` 或延迟恢复。
- 玩家研发/制造进度与制造槽按玩家 UUID 保存；即时完成，无离线等待/队列（D7 修订）。
- 每名玩家同时仅 1 个 ACTIVE；召唤新载具自动收纳旧载具；空中默认拒绝召唤（D8）。
- 单一生存服部署（D12 作废）：不做跨服/跨子服携带；服务器重启后按世界存档恢复。
- 每次状态变更/每 30s 保存；崩溃后以最后一次保存为准，禁止复制。

风险：

- 代理实体被区块卸载/服务器崩溃时的状态一致性；需要“实体存在但实例丢失/实例存在但实体丢失”的自愈逻辑。
- 多维度/传送/末地需专门处理（跨服已取消）。
- 空中自动收纳/安全下机需 Gate 验证。

### 4.7 伤害、血量与销毁（可行性：中高）

方案：

- 代理实体 `Invulnerable`；`ServerLivingEntityEvents.ALLOW_DAMAGE` 取消原版伤害。
- 将伤害来源映射为载具伤害：玩家攻击、爆炸、碰撞、火焰、溺水、虚空。
- 血量归零：降到最低耐久并失去动力；飞行滑行降落、不能起飞/移动，地面滑行至停；必须维修后恢复（D6，不摧毁/不掉落）。
- 维修与燃料加注全部在自定义 GUI 中进行；维修期间实例状态 `REPAIRING`，禁止召唤/驾驶。
- 主动销毁：10s 倒计时/二步确认，服务端校验 token；销毁不返还材料（D9）。
- 定义删除：立即销毁实例/代理实体，不返还（D13）。

风险：

- 代理实体是 `LivingEntity`，原版死亡/消失逻辑可能绕过事件；需要 `ALLOW_DEATH` + 自检。
- 其他 mod 的伤害/保护逻辑可能干扰；提供配置与文档。
- 销毁 token/倒计时需服务端权威，防止客户端伪造。

### 4.8 版本升级（可行性：高）

- `adapter-262` 隔离全部 MC/Fabric API；`core` 不随版本变。
- 新增 `adapter-271` 时只改 adapter；协议/schema 版本独立。
- 26.2 基线：Java 25、无 mappings、Loom 1.19.4、Loader 0.19.3、Fabric API 0.161.0+26.2。
- 禁止使用 1.21 时代的 `GuiGraphics`/GUI `PoseStack`/`RenderSystem#setShader` 等过期 API。

### 4.9 HUD（可行性：中高）

- 使用 Fabric `HudElementRegistry` 注册；`HudElement.extractRenderState(GuiGraphicsExtractor, DeltaTracker)` 中绘制。
- 只显示：速度、燃料、耐久；不显示高度/油门/警告。
- 位置：`TOP_LEFT` / `TOP_RIGHT` / `BOTTOM_LEFT` / `BOTTOM_RIGHT`，客户端配置；可关闭。
- 数据来自 `HudState`（≤10 Hz）；客户端只读，不参与物理。
- 视觉沿用 HiOre 字体/Token 查询；不新增 HiOre 控件。若未来要求完全 OreUI HUD，再给 HiOre 增加 HUD host。

### 4.10 跨服（已取消，D12 作废）

- 2026-12-01 决策：目标为单一生存服，不做 Velocity/跨服；本节后续内容作废（仅保留历史）。

### 4.11 服务端主导的模型/配置分发与缓存（可行性：高）

**结论：不会成为带宽瓶颈，推荐“服务端唯一事实源 + 客户端 SHA-256 缓存 + 差量同步”。**

资源体积（当前两份载具）：

| 资源 | 原始 | 说明 |
| :--- | ---: | :--- |
| `bamboo_hopper.bbmodel` | 51,285 B | JSON 文本，可压缩 |
| `bamboo_hopper.png` | 56,743 B | 已压缩纹理 |
| `bamboo_hopper.json` | 4,119 B | 定义 |
| `biplane.bbmodel` | 38,470 B | 内嵌纹理 |
| `biplane.json` | 2,570 B | 定义 |
| **合计** | **153,187 B ≈ 149.6 KiB** | 原始 |

压缩估算（文本 zlib + PNG 原样）约 **81,312 B ≈ 79.4 KiB/客户端**。

带宽估算：

| 客户端数 | 首次同步（原始） | 首次同步（压缩估算） |
| ---: | ---: | ---: |
| 10 | 1.5 MiB | 0.8 MiB |
| 100 | 14.6 MiB | 7.8 MiB |
| 1,000 | 146.1 MiB | 77.5 MiB |

- 首次 join 才需要；之后只发 `Manifest`（版本 + hash + 大小，几 KiB）和变更文件。
- 单载具 reload 广播：bamboo 约 109.5 KiB 原始 / 62.7 KiB 压缩；biplane 约 40.1 KiB 原始 / 16.7 KiB 压缩；100 人约 1.7–6.3 MiB（压缩）。
- 建议每玩家每 tick 最多 1 个 32 KiB 分片；并发 join 排队；避免瞬时带宽峰值。
- 客户端缓存目录 `config/flymetothemcoo/cache/<sha256>/`；LRU/容量上限；删除定义时清理。
- 客户端本地不需要源文件；缓存只是加速层，服务端仍是唯一事实源。
- 首次模型未到时：显示原版代理实体（恶魂/矿车）或加载占位；模型到达后切换。
- 失败回退：旧缓存 → 原版代理实体；GUI 显示加载/错误状态。
- 安全：hash 校验、大小/面数/纹理上限、路径白名单；缓存路径不含用户输入。

---

## 5. 风险登记

| ID | 风险 | 概率 | 影响 | 证据/说明 | 缓解 | Gate |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| R1 | GPL-3.0 许可导致项目必须开源 | 已确认 | 高 | ImmersiveAircraft LICENSE GPL-3.0 | 已确认采用 GPL-3.0；发布提供 LICENSE/NOTICE/源码/署名 | G6 |
| R2 | 未装客户端无法进服（registry 污染） | 中 | 极高 | 自定义 EntityType/Item 等会参与同步 | 硬约束：不注册同步 registry；启动自检；代码审查 | G1 |
| R3 | 幼年快乐恶魂单驾驶员位置/体型异常 | 中 | 中 | `isFlyingVehicle()=!isBaby()`；attachments 未验证 | 单驾驶员降低风险；Gate 实机截图；必要时视觉偏移 | G2 |
| R4 | 矿车只能 1 人 | 已接受 | 低 | `Minecart` 载客限制 | 本项目所有载具均为单驾驶员 | G2 |
| R5 | 26.2 渲染适配/复用失败 | 中低 | 中高 | IA 官方 26.2 分支已有 `DeferredRenderBuffer` + `SubmitNodeCollector`；**G3 已通过**，并新增自定义 PIP 预览 | 复用 `VehicleEntityRenderer.submit`/`DeferredRenderBuffer`；把宿主解耦为 `VehicleRenderHost` | G3 |
| R6 | HiOre 无 3D 模型预览 | 中 | 中 | **已解决**：HiOre 26.44.52 提供 `OreModelPreview`/`IModelPreviewHandle`/`IModelPreviewRenderer`；FlyMe 自定义 PIP 接入 | D5 已确认扩展 `OreModelPreview`；延期则 2D 降级 | G3/D5 |
| R7 | 服务端权威手感差/同步抖动 | 中 | 中 | 输入 20 Hz、实体位置同步 | 客户端插值；后续预测/校正；实测调参 | G4 |
| R8 | 热加载失败/客户端模型不同步 | 中 | 中高 | 模型分片/缓存/原子切换 | 快照 + manifest + hash + 失败回滚；Gate 覆盖增删改 | G5 |
| R9 | 代理实体被其他 mod/原版机制干扰 | 中 | 中 | HappyGhast AI/交互/拴绳/繁殖 | NoAI/Invulnerable/拦截交互/tag 自检；兼容配置 | G2 |
| R10 | 持久化复制/丢失 | 中 | 高 | 收纳/重启/区块卸载 | SavedData 单一事实源；状态机；自愈；崩溃测试 | G4 |
| R11 | 安全漏洞（路径/刷物品/越权） | 中 | 高 | 客户端可伪造 payload | 服务端校验；路径/大小/频率限制；requestId/token | G5 |
| R12 | 与 Sodium/Iris 不兼容 | 中 | 中 | **已实机验证**：Sodium 0.9.2 + Iris 1.11.4，PIP 预览与世界渲染不崩 | 实机测试；只用 RenderPipeline/SubmitNodeCollector；提供降级 | G3 |
| R13 | 版本升级破坏 | 中 | 中 | 26.2 API 变动 | adapter 隔离；协议/schema 版本；CI 多版本 | G6 |
| R14 | HUD 与 GUI scale/原版 HUD 冲突 | 中 | 低中 | HiOre 无 HUD 宿主；四角避让 | Fabric HUD API；四角安全区；可关闭；实测 scale 1/2/3 | G4 |
| R15 | 误销毁/自动收纳导致玩家损失 | 中 | 高 | 10s 倒计时；空中自动收纳 | 服务端 token；空中拒绝；安全下机；二次确认 | G4 |
| R16 | ~~Velocity 跨服~~（已取消） | — | — | 单一生存服，不跨服（D12 作废） | 不适用 | — |
| R17 | 非 owner 通过原版右键骑乘代理实体 | 中 | 中 | 未装客户端可能触发原版交互 | 服务端 owner 校验；交互拦截；Gate G2 | G2 |

---

## 6. Phase 0 技术 Gate 清单

| Gate | 验证内容 | 通过标准 |
| :--- | :--- | :--- |
| **G1** | 空 mod 服务端 + 原版 26.2 客户端进服 | 登录、移动、交互正常；无 registry 错误；日志无未知 ID |
| **G2** | 代理实体 + 单驾驶员 + owner-only + 发光 + 装 mod 隐藏 | 原版客户端看到幼年快乐恶魂（小号）/矿车 + 红/黄发光；装 mod 客户端看到模型占位且原版实体不重复；非 owner 不能乘坐；驾驶员位置可接受 |
| **G3** | `.bbmodel` 渲染与 GUI 预览（复用 IA 26.2） | 代理实体 renderer 复用 `DeferredRenderBuffer`/`BBModelRenderer` 渲染 bamboo_hopper/biplane；GUI PIP 预览可旋转；Sodium/Iris 至少一次不崩 |
| **G4** | 服务端权威物理 + 输入 + 燃料 + HUD + 重连 | 客户端输入驱动飞行；伪造位置无效；燃料加注/耗尽/失控滑行；HUD 四角/三值；断线重连/重启位置一致 |
| **G5** | 热加载 + manifest/缓存差量 + GUI 刷新 | 新增/修改/删除定义后 reload 生效；只同步变更；删除定义立即从 GUI/世界移除；失败回滚 |
| **G6** | 许可与打包 | LICENSE/NOTICE/署名齐全；jar 可在专用服务器/客户端加载；未装客户端可进服 |
| **G7** | ~~Velocity 跨服~~（已取消，D12 作废） | 不适用 |

建议顺序：G1 → G2 → G3 → G4 → G5 → G6；G7 取消。

**当前 Gate 状态（2026-12-01）**：G1–G5 已通过并有实机证据（见 `docs/evidence/`）；G6 待打包；G7 取消（D12 作废）。

---

## 7. 依赖与许可

| 依赖 | 版本/许可 | 使用方式 | 注意 |
| :--- | :--- | :--- | :--- |
| Minecraft Java | 26.2 | 编译/运行 | 无 mappings；Java 25 |
| Fabric Loader | 0.19.3 | 运行时 | 与 HiOre 基线一致 |
| Fabric API | 0.161.0+26.2 | `modImplementation` | 网络/事件/命令/HUD |
| Fabric Loom | 1.19.4 (`net.fabricmc.fabric-loom`) | 构建 | 非重映射版 |
| HiOre | 26.2 当前发布版 | 客户端 GUI | LGPL-3.0；需 3D 预览扩展 |
| ImmersiveAircraft | 26.2 官方分支（1.21.1 仅历史参考） | 代码/模型/渲染参考 | GPL-3.0；使用即整体 GPL-3.0；26.2 基线 Loader 0.19.5 / API 0.160.0 |
| Gson | MC 自带 | adapter 内 JSON/bbmodel 解析 | core 不依赖 |

**许可**：

- **已确认**：直接复用 ImmersiveAircraft 代码/模型，本项目采用 **GPL-3.0-only**；发布时提供完整对应源码、LICENSE、NOTICE 与原作署名。
- 如未来需要闭源：只能 clean-room 重写控制逻辑，并替换 `.bbmodel`/纹理；当前不采用。
- HiOre 作为 LGPL 依赖：保留其 LICENSE/NOTICE；若修改 HiOre，修改部分需按 LGPL 开源。

---

## 8. 建议的下一步

1. D1–D14 已确认；按 `REQUIREMENTS.md` 冻结需求，Phase 0 工程骨架已完成。
2. G1–G5 已通过；下一步 G6 许可打包；G7 取消（不做跨服）；平台化（载具包）规格另立文档。
3. HiOre `OreModelPreview` 已发布 `26.44.52+26.2`，本项目已升级并接入；后续通用控件变更走 HiOre 发版。
4. 所有 Gate 证据（日志、截图、测试、带宽记录）写入 `PLAN.md` 与构建产物；未通过不得宣称可行。
5. 非 owner 实机右键需在窗口聚焦下手动复验一次，服务端校验已实现并有单测覆盖。

> 结论：**方向可行。G1–G5 已通过并有实机证据；G6 待打包；G7（跨服）取消（D12 作废）。服务端主导分发 + 客户端 hash 缓存方案成立，首次同步约 150 KiB/客户端、压缩约 80 KiB/客户端，不构成带宽瓶颈。后续按"通用载具平台（载具包）"规格演进。**