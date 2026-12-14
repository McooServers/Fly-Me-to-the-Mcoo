# AGENTS.md — Fly Me to the Mcoo 开发宪法

> 本文件是最高优先级长期开发约束；与临时判断冲突时以本文件为准。
> 单一事实源分工：产品需求与 D1–D17 决策见 `REQUIREMENTS.md`；阶段进度与路线图见 `PLAN.md`；GUI 设计映射见 `GUI_DESIGN_MAPPING.md`；HiOre 3D 预览契约见 `HIORE_MODEL_PREVIEW.md`；HiOre 通用 GUI 扩展需求见 `HIORE_GUI_EXTENSION_REQUIREMENTS.md`；Phase 0 历史调研归档见 `docs/archive/FEASIBILITY.md`；当前版本号以 `gradle.properties` 的 `mod_version` 为准。
> 违反任一条铁律 = 任务不算完成。

---

## 1. 项目定位与技术基线

**定位**：Minecraft Java Edition **26.2**（Fabric）的**通用载具平台（载具包驱动）**。服务端权威、客户端可选安装、全部交互在客户端 GUI（HiOre）；各载具差异由“载具包”配置与模型驱动并支持热加载。当前阶段与路线图以 `PLAN.md` 为唯一事实源；载具包、协议与持久化规格已由 `VEHICLE_PACK_SPEC.md` 落档。

| 项 | 值 | 说明 |
| :--- | :--- | :--- |
| 目标游戏版本 | 26.2（单一主目标） | 未来跨版本另建 `adapter-<ver>` |
| Fabric Loader | 0.19.3 | 与 HiOre 基线一致 |
| Fabric API | 0.161.0+26.2 | 网络 / 事件 / 命令 / HUD |
| Fabric Loom | 1.19.4（`net.fabricmc.fabric-loom`） | 非重映射版 |
| Java | 25 | toolchain 锁定 |
| Mappings | 无 | 26.1 起不再混淆 |
| GUI 渲染 / 变换 | `GuiGraphicsExtractor` + `GuiRenderState` / `Matrix3x2fStack` | 无 `GuiGraphics`、无 GUI `PoseStack` |
| 世界实体渲染 | `EntityRenderer.submit(PoseStack, SubmitNodeCollector, CameraRenderState)` | 世界渲染仍有 `PoseStack` |
| 渲染后端 | Blaze3D / `RenderPipeline` | 禁止 raw OpenGL |
| GUI 前置依赖 | HiOre `26.53.62+26.2` | 客户端 GUI；LGPL-3.0-only |

**不可假设**：任何 1.21 时代的类名/方法名（`GuiGraphics`、`RenderSystem#setShader`、`core shader`）一律先核实；第三方库接入前确认支持 26.2 且无混淆问题；关键数值与协议先落文档再写代码。

---

## 2. 模块边界

```text
flymetothemcoo-core        → 纯 Java：定义/物理/状态机/协议 DTO/校验
flymetothemcoo-api         → 纯 Java 公开集成 API（GPL-3.0-only）：飞行附属 Provider、姿态/包线与驾驶状态契约
flymetothemcoo-adapter-262 → 唯一可引用 MC 26.2 / Fabric 的模块（含 main/client、fabric.mod.json、standaloneJar 打包）
flymetothemcoo-mod         → 纯静态资源（语言文件、GUI 图标等），打包时由 adapter-262 合入
```

- `core`：零 MC / Fabric / Gson / AWT / Swing 依赖；通用算法、物理与状态机的唯一归口。
- `api`：纯 Java 公开 API，仅依赖 JDK；供第三方飞行附属 `compileOnly` 使用，运行时由 `adapter-262` 通过 Jar-in-Jar 提供；不得依赖 `core` / `adapter-262`。
- `adapter-262`：实体代理、网络、渲染、HUD、命令、存档、生命周期；内含 `main` / `client` 源集，客户端包不得在专用服务器加载。
- `mod`：只放静态资源，不放业务 Java 代码。
- 依赖方向：`core ← adapter-262`、`api ← adapter-262`（编译与 JiJ）；`core` 与 `api` 相互独立；`mod resources → adapter-262`（打包合入）；禁止反向依赖。
- 客户端 GUI 只依赖 HiOre 公开 API；不得复制 HiOre 内部渲染代码绕过主题。

---

## 3. 铁律

### 铁律一：禁止污染同步 registry（生存底线）

服务端**不得注册**任何会参与客户端 registry 同步的内容（如 `EntityType`、`Item`、`Block`、`BlockEntityType`、`MenuType`、`RecipeType`、`RecipeSerializer`、`SoundEvent`、`ParticleType`、`Attribute`、`DataComponentType`、`Enchantment`、`MobEffect`、`Potion`、`StatType`、`LootPoolEntryType` 等）。只使用原版内容与原版代理实体；Fabric 自定义 payload 不在此列，但不得借此引入客户端不识别的 registry 条目。

### 铁律二：服务端权威

- 客户端只发送输入与操作请求；不得直接修改位置、血量、燃料、材料、经验或解锁状态。
- 所有成本扣除、伤害结算、召唤、收纳、研发/制造/维修/加注均由服务端裁决。
- 客户端插值/预测只用于视觉平滑，始终以服务端状态为准。

### 铁律三：配置与载具包驱动（1 包 1 载具 + 能搬尽搬 IA）

- 采用 **1 包 1 载具 `.zip`**（`config/flymetothemcoo/packs/*.zip`）与热加载驱动，仅限服主在服务端手动投放，**禁止玩家通过 GUI 上传载具包**；平台本体不内置第三方模型，包必须声明 `license` / `author`、载具类型（`AIR`/`GROUND`，决定所用解析器）、解锁经验、制造/维修材料与燃料（支持单种或多种物品）。
- 载具的模型、动画、纹理、物理参数（含各速度最大俯仰角、加速度、绝对 Y 最大高度）、第一/第三人称相机与驾驶位、碰撞箱、代理类型全部由载具包驱动；禁止在代码中硬编码具体载具 ID 分支，新增/删除载具不改 Java 代码。
- **能搬尽搬 Immersive Aircraft，禁止重复造轮子**：本项目已是 GPL-3.0-only，凡 IA 26.2 已有成熟实现的模块——物理（`AircraftEntity` / `EngineVehicle` / `VehicleStat`）、物理变量动画（`BBAnimationVariables` + mXparser）、相机（`MouseFlight` / `VehicleCameraTransform` / `CameraMixin`）、碰撞箱（`BoundingBoxDescriptor`）、渲染（`VehicleEntityRenderer` / `BBModelRenderer` / `ModelPartRenderHandler` / `DeferredRenderBuffer`）——一律优先直接移植复用，仅解耦其自定义 `EntityType`/物品/武器/粒子/网络层，不自造简化替代品。
- 业务规则遵循 `REQUIREMENTS.md` D1–D17 决策表（单驾驶员、原版燃料、即时完成无 CD/队列、弃用主动销毁、按实例快捷开关与统计等）。

### 铁律四：热加载隔离与原子切换

- 采用**单包/单载具错误隔离 + 单项内部原子切换**：reload 时先完整解析与校验目标定义/载具包，通过后原子替换快照；单个载具/包失败只隔离该项并保留其旧快照（首次加载则跳过），不得中断服务器或影响其他正常载具。
- 客户端资产按 SHA-256 缓存，服务端为唯一事实源；加载失败回退旧缓存/占位并提示一次，不刷屏。
- 删除定义并 reload 后立即清理对应实例、代理实体、制造槽与客户端缓存，不返还材料（D13）。

### 铁律五：版本隔离

- 所有 MC / Fabric API 只允许出现在 `adapter-262`。
- **五版本各自独立演进**：MC 版本、网络协议版本、定义 schema 版本、载具包格式版本、模型格式版本各自独立；不匹配时安全降级，不崩溃。

### 铁律六：网络与安全

- 所有自定义通信走 Fabric `CustomPacketPayload`；大资产用 `registerLarge` 分片传输。
- 未装客户端不发送任何载具 payload，一律用 `ServerPlayNetworking.canSend` 判定。
- 客户端缓存仅来自当前连接的服务器，按 SHA-256 校验，服务端为唯一事实源。
- 服务端校验：实例归属（owner-only）、驾驶位、距离、频率、requestId/token、输入范围。
- zip 包、路径、JSON、模型与纹理必须设大小/深度/面数/分辨率上限，拒绝 `..`、绝对路径与符号链接逃逸。

### 铁律七：代理实体隔离与统一碰撞箱

- 代理实体必须：无 AI、无重力、静音、无敌、持久化、`noPhysics`。
- **统一碰撞箱**：识别载具包声明的碰撞箱并直接反映到原版代理实体之上，防止原版客户端视角碰撞箱不一致导致误放方块卡载具掉血，同时减少服务端额外碰撞计算。
- 仅承载 1 名驾驶员且仅 owner 可上车；拦截非 owner 交互及原版喂养/拴绳/繁殖/骑乘控制。
- 位置与旋转只由 `ProxyEntityController` 写入；team 与发光只影响代理实体，不影响玩家。

### 铁律八：渲染兼容

- 世界实体渲染走 `SubmitNodeCollector.submitCustomGeometry` 或等价 26.2 路径；**禁止 raw OpenGL**。
- GUI 3D 预览只通过 HiOre 公开扩展点（`OreModelPreview` / `IModelPreviewHandle` / `IModelPreviewRenderer`），契约见 `HIORE_MODEL_PREVIEW.md`。
- 保持 Sodium / Iris 兼容并具备远距离 LOD 降级；HUD 使用 Fabric `HudElementRegistry`；只使用原版粒子（D14）。

### 铁律九：持久化单一事实源

- 载具实例与玩家进度以世界 `SavedData` 为唯一事实源；代理实体只携带实例 UUID。
- 状态变更与定时落盘，启动/重连自愈“实体存在但实例丢失 / 实例存在但实体丢失”异常。
- 每名玩家同时仅 1 个 ACTIVE 载具；召唤新载具自动收纳旧载具，空中默认拒绝；目标为单一生存服，不做跨服。

### 铁律十：故障隔离与可观测

- 单个载具包、模型、实例或 GUI 页面异常不得中断服务器 tick 或客户端整帧渲染。
- 加载、reload、状态切换、请求拒绝、协议不匹配均输出结构化日志；热路径不得每帧分配或刷屏。

### 铁律十一：性能预算

- 服务端：100 实例稳态 < 1 ms/tick；单载具物理开销可忽略。
- 客户端：模型与纹理按哈希缓存，不每帧重建；具备 LOD。
- 网络：输入 ≤ 20 Hz、状态/HUD ≤ 10 Hz、模型与纹理仅 join/reload 按需差量分片并限速。
- 正式平台化上线前必须补齐可复核的实测数据，不可仅停留在估算。

### 铁律十二：许可与文档边界

- 本项目因复用 ImmersiveAircraft 代码/模型，采用 **GPL-3.0-only**；发布产物必须包含 `LICENSE`、`NOTICE`、完整对应源码与原作署名。
- HiOre 为 **LGPL-3.0-only**：通用预览控件/接口留在 HiOre，IA 派生 `.bbmodel` 解析与渲染留在本项目，**严禁反向复制进 HiOre**。
- 发布打包策略（独立依赖 vs Jar-in-Jar 内嵌）必须与 `fabric.mod.json`、`NOTICE` 及 LGPL-3.0 条款保持严格一致。
- `README.md` 只写安装、使用、兼容与免责声明，不得引用内部开发文档。

---

## 4. 标准执行流与提交前自检

### 4.1 执行流

1. **Context Load**：读 `PLAN.md` 当前阶段 → `REQUIREMENTS.md` 对应 FR/决策 → 涉及 GUI 预览时读 `HIORE_MODEL_PREVIEW.md`。
2. **Pre-check**：确认不污染 registry、不破模块边界、不违许可红线、协议/schema 版本清晰。
3. **Implement**：只改目标模块；跨层先改契约；同文件废弃逻辑当场清理。
4. **Verify**：单测 + 实机证据（日志/截图/数据入 `docs/evidence/`）；失败不得跳过。
5. **Sync & Docs（硬性 DoD）**：用户可见功能或设计决策变更须在**同一提交**更新 `PLAN.md` 与 `REQUIREMENTS.md`，提交前运行 `./gradlew docsCheck`（pre-commit 亦会自动执行），通过后再 commit/push。

### 4.2 提交前自检

- [ ] 未注册任何同步 registry 内容；未装客户端收不到任何载具 payload
- [ ] 客户端无法直接改状态；路径/大小/频率/权限/归属校验齐全
- [ ] 载具逻辑配置驱动，无硬编码具体载具分支；reload 单项隔离且原子切换
- [ ] 代理实体满足 NoAI / NoGravity / Silent / Invulnerable / noPhysics / 持久化
- [ ] 渲染无 raw OpenGL；HiOre 通用层未被 GPL/IA 代码污染
- [ ] `LICENSE` / `NOTICE` / `fabric.mod.json` / 打包策略一致；`README.md` 未引用内部文档
- [ ] `PLAN.md`（及发生变更时的 `REQUIREMENTS.md`）已同步；`./gradlew docsCheck` 通过

---

## 5. 反模式

| 反模式 | 禁止原因 | 正确做法 |
| :--- | :--- | :--- |
| 注册自定义 `EntityType` / `Item` / `ParticleType` | 原版客户端无法进服 | 原版代理实体 + 原版粒子 + 配置驱动 |
| 自造简陋物理/动画/相机/碰撞箱替代 IA 成熟代码 | 重复造轮子、引入不稳定性与额外 BUG | 能搬尽搬 IA 26.2（仅解耦自定义实体与网络层） |
| 客户端直接改位置 / 血量 / 材料 / 解锁或经 GUI 上传载具包 | 可作弊、双端状态分叉、安全风险 | 服务端权威裁决 + 仅服主服务端手动投放载具包 |
| 代码里写 `if (id.equals("biplane"))` 或按代理实体硬绑单一模型 | 违背通用载具平台 | 动态同步定义 ID + 载具包驱动 |
| reload 时边解析边改状态 | 半新半旧导致崩溃 | 单包/单项全量校验后原子替换快照 |
| 使用 raw OpenGL 画模型 | 违反 26.2 渲染契约且破坏光影兼容 | `SubmitNodeCollector` / `RenderPipeline` |
| 把 IA/GPL 代码复制进 HiOre | 污染 LGPL 项目许可 | 通用层 LGPL 留 HiOre，模型层 GPL 留本项目 |
| 多份文档重复粘贴决策表与进度 | 极易漂移、维护成本高 | 严格遵守单一事实源（文档间只引用不复制） |
| 在 `README.md` 写 Phase / 内部文档路径 | 污染面向用户的文档 | `README.md` 只写安装、使用、兼容与免责声明 |

---

## 6. 远程同步与经验登记

### 6.1 GitHub 同步

- 远程仓库：`https://github.com/McooServers/Fly-Me-to-the-Mcoo.git`（推送失败时立即切换 SSH 重试）。
- 每个可验证阶段、非平凡变更或文档同步完成后，检查 `git status` 与 `.gitignore`，确保不提交 `.research/`、`build/`、`run/`、`.gradle/`、`.arts/`、`.codeartsdoer/`、`.security/`、临时日志或密钥，随后 `commit` 并 `push` 到 `origin` 当前分支（默认 `main`）。
- 网络不可用时先本地 commit 并在 `PLAN.md` 记录“已提交未推送”，恢复后补推。

### 6.2 非平凡问题经验登记

- 定位并修复构建、API、渲染、网络、持久化、许可或兼容性类非平凡问题时，须保留可复核的四段记录：**现象 / 根因 / 修复 / 验证**（含日志/命令/文件/版本）。
- 若当前运行环境提供 `alioth` 经验中枢工具，在当次会话内同步登记；若环境无该工具，则记录于 `docs/evidence/` 对应证据文档或当次提交说明中，避免经验丢失。

### 6.3 发布流程

- 本项目中，「执行发布流程」表示完成代码与必要文档的远程同步、发布 GitHub Release、更新 GitHub Wiki，并核验三处远端结果。
- 从 `gradle.properties` 读取发行版本。同步 `README.md`、`PLAN.md` 和本次变更涉及的需求、规格或指南。通过单测、`docsCheck` 与发行构件校验后，提交并推送代码与必要文档，为该提交创建并推送 `v<mod_version>` 标签。
- 从标签对应的源码构建安装 JAR、独立 API 及其源码和 Javadoc、完整对应源码和适用的示例包。校验许可、构件版本、文件清单与 SHA-256，上传附件后发布正式 GitHub Release。同步受本次改动影响的 Wiki 页面，并核对远端提交、标签、公开发行版、附件和 Wiki。

### 6.4 本地载具包同步

- 载具包新增或变更后，将每个现有载具包的当前可用版本同步一份到仓库根目录的 `载具包/`（本工作区为 `D:\WorkSpace\FlyMetotheMcoo\载具包`）。该目录受 `.gitignore` 排除，副本仅存本地。
- 新增与更新的载具包一律使用中文 ZIP 外部文件名。中文名用于本地副本、部署和后续发布，包内路径、`pack_id` 和定义 ID 继续遵循载具包规格。现有英文命名的包可直接加载。

---

## 7. 版本号规则

格式固定为：`<年份>.<累计功能数>.<累计修复数>+<目标MC版本>`（示例：`26.10.5+26.2`）。

- **唯一版本号事实源**：`gradle.properties` 中的 `mod_version`（由 `fabric.mod.json` 的 `${version}` 展开；`PLAN.md` 当前状态引用该值，本文件不硬编码具体版本号）。
- 累计计数不随发布重置，版本号单调递增不可回退；目标 MC 跨年时年份 +1、功能数 +1（移植计为 1 个功能）、修复数不变。
- 历史说明：前期技术验证（PoC）期间按已通过验证的核心能力累计；当前已进入平台化阶段（阶段以 `PLAN.md` 为准），每个通过验收的用户可见里程碑功能使功能数 +1，每个非平凡修复使修复数 +1。
