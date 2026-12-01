# AGENTS.md — Fly Me to the Mcoo 开发宪法

> 本文件是最高优先级开发约束；与临时判断冲突时以本文件为准。
> 需求见 `REQUIREMENTS.md`，可行性见 `FEASIBILITY.md`，进度见 `PLAN.md`。
> 违反任一条铁律 = 任务不算完成。

---

## 1. 项目定位与技术基线

**定位**：Minecraft Java Edition **26.2**（Fabric）的**通用载具平台**（2026-12-01 起由"双端载具 mod"转型；当前代码为过渡版内置载具 `bamboo_hopper`/`biplane`，平台化规格见后续 `VEHICLE_PACK_SPEC.md`）。服务端权威、客户端可选安装、全部交互在客户端 GUI（HiOre）；各载具差异由"载具包"配置/模型驱动并热加载。

| 项 | 值 | 说明 |
| :--- | :--- | :--- |
| 目标游戏版本 | 26.2（单一主目标） | 未来新增 `adapter-271` |
| Fabric Loader | 0.19.3 | 与 HiOre 基线一致 |
| Fabric API | 0.161.0+26.2 | 网络/事件/命令 |
| Fabric Loom | 1.19.4（`net.fabricmc.fabric-loom`） | 非重映射版 |
| Java | 25 | toolchain 锁定 |
| Mappings | 无 | 26.1 起不再混淆 |
| GUI 渲染 | `GuiGraphicsExtractor` + `GuiRenderState` | 无 `GuiGraphics` |
| GUI 变换 | `Matrix3x2fStack` | 无 GUI `PoseStack` |
| 世界实体渲染 | `EntityRenderer.submit(PoseStack, SubmitNodeCollector, CameraRenderState)` | 仍有 `PoseStack` |
| 渲染后端 | Blaze3D / `RenderPipeline` | 禁止 raw OpenGL |
| 依赖版本 | HiOre 26.2 发布版 | 客户端 GUI；LGPL-3.0 |

**不可假设**：任何 1.21 时代的类名/方法名（`GuiGraphics`、`RenderSystem#setShader`、`core shader`）一律先核实；任何第三方库接入前确认支持 26.2 且未被混淆；任何数值先写入文档再写代码。

---

## 2. 模块边界

```
flymetothemcoo-core        → 纯 Java：定义/物理/状态机/协议 DTO/校验
flymetothemcoo-adapter-262 → 唯一可引用 MC 26.2 / Fabric 的模块
flymetothemcoo-mod         → 资源、fabric.mod.json、打包
```

- `core`：零 MC/Fabric/Gson/AWT/Swing 依赖；所有通用算法与物理的唯一归口。
- `adapter-262`：实体代理、网络、渲染、命令、生命周期；内含 `server`/`client` 包，客户端包不得在专用服务器加载。
- `mod`：只放资源与打包配置，不放业务代码。
- 依赖方向：`core ← adapter-262 ← mod`；禁止反向依赖。
- 客户端 GUI 只依赖 HiOre 的公开 API；不得复制 HiOre 内部渲染代码绕过主题。

---

## 3. 铁律

### 铁律一：禁止污染同步 registry（生存底线）

服务端**不得注册**任何会参与客户端 registry 同步的内容，包括但不限于：

- `EntityType`、`Item`、`Block`、`BlockEntityType`、`MenuType`、`RecipeType`、`RecipeSerializer`、`SoundEvent`、`ParticleType`、`Attribute`、`DataComponentType`、`Enchantment`、`MobEffect`、`Potion`、`StatType`、`LootPoolEntryType` 等。

只使用原版内容；载具用原版实体代理。Fabric 自定义 payload 类型不在此列，但不得借此注册客户端不识别的原版 registry 内容。

**验证**：G1 必须用原版 26.2 客户端进服；启动日志不得出现未知 registry ID。

### 铁律二：服务端权威

- 客户端只发送输入/请求；不得直接改位置、血量、材料、经验、解锁状态。
- 所有成本、伤害、召唤、收纳、研发/制造/维修由服务端裁决。
- 客户端预测只用于视觉平滑；以服务端状态为准。

### 铁律三：载具配置驱动

- 载具模型、物理参数、成本、时间、座位、碰撞箱、代理实体全部来自定义文件。
- 新增/删除载具原则上不改 Java 代码；配置 schema 变更需版本化与迁移。
- 禁止在代码中硬编码 `bamboo_hopper`/`biplane` 的特殊分支；差异通过配置/可选能力表达。
- 所有载具仅 1 名驾驶员；燃料、维修、制造等成本全部由配置驱动；**默认即时完成（无 CD/队列/离线等待）**，仅保留销毁二步确认。

### 铁律四：热加载原子性与可回滚

- reload 先完整解析/校验，再原子切换快照；失败保留旧快照。
- 单个定义/模型失败只隔离该载具，不影响服务器/其他载具。
- 客户端模型按 SHA-256 缓存；失败回退旧模型并提示。
- 删除定义并 reload 后立即从 GUI/世界删除实例与代理实体，不返还材料（D13）。

### 铁律五：版本隔离

- 所有 MC/Fabric API 只在 `adapter-262`。
- 新增 MC 版本只新增 adapter 模块；`core` 与协议/schema 保持稳定。
- 协议版本、定义 schema 版本、模型格式版本各自独立；不匹配时安全降级。

### 铁律六：网络与安全

- 所有 payload 使用 Fabric `CustomPacketPayload`；大模型用 `registerLarge` 分片。
- 服务端校验：实例归属、驾驶位、距离、频率、请求 ID、输入范围。
- 路径/模型/JSON 限制大小、深度、面数、纹理尺寸；拒绝路径穿越。
- 未装客户端不发送载具 payload；用 `ServerPlayNetworking.canSend` 判断。
- 仅 owner 可使用；其他玩家请求一律拒绝。
- 模型分发用 `Manifest` + SHA-256 缓存差量；客户端缓存不是事实源。

### 铁律七：代理实体隔离

- 代理实体必须：无 AI、无重力、静音、无敌、持久化、`noPhysics`。
- 每个代理实体只承载 1 名驾驶员；不设额外乘客位；仅 owner 可上车，非 owner 骑乘/交互由服务端拒绝。
- 位置/旋转只由 `ProxyEntityController` 设置；其他逻辑不得直接改。
- 拦截原版交互（喂养/拴绳/繁殖/骑乘控制），避免被原版机制移除。
- team/发光只影响代理实体，不影响玩家。

### 铁律八：渲染兼容

- 世界实体渲染用 `SubmitNodeCollector.submitCustomGeometry` 或等价 26.2 路径；禁止 raw OpenGL。
- GUI 预览必须通过 HiOre 的公开扩展点（`OreModelPreview` / `IModelPreviewHandle`）；不得把 `IRenderContext` 暴露给业务。
- `OreModelPreview` 契约与跨仓流程见 `HIORE_MODEL_PREVIEW.md`；HiOre 只放通用控件/接口，`.bbmodel` 解析/渲染留本项目 adapter。
- 与 Sodium/Iris 至少一次实机验证；LOD/远距离降级必须存在。
- 驾驶员位置/第一人称相机需单独验证，不得假设原版行为。
- HUD 使用 Fabric `HudElementRegistry` + `HudElement`，四角任选，仅速度/燃料/耐久；不新增 HiOre 控件。
- 只使用原版粒子；禁止注册自定义 `ParticleType`（D14）。

### 铁律九：持久化单一事实源

- 载具实例数据以世界 `SavedData` 为准；代理实体只携带实例 UUID。
- 状态变更/定时保存；禁止复制/丢失。
- 启动时自愈“实例存在但实体丢失/实体存在但实例丢失”；记录诊断。
- 每玩家同时仅 1 个 ACTIVE；召唤新载具自动收纳旧载具；空中默认拒绝。
- 目标部署为**单一生存服**，不做跨服/跨子服携带（D12 作废、G7 取消）；其他服务器仅供成员测试/创造/研究，不安装本 mod。

### 铁律十：故障隔离与可观测

- 单个载具定义、模型、实例、GUI 页面异常不得中断服务器 tick 或客户端整帧。
- 结构化日志：加载、reload、状态变化、拒绝原因、协议不匹配。
- 诊断命令输出定义版本、客户端检测、实例/代理状态。
- 热路径不得每帧分配或刷屏日志。

### 铁律十一：性能预算

- 服务端：100 实例稳态 < 1 ms/tick（参考机待定）；单载具物理可忽略。
- 客户端：模型缓存不每帧重建；LOD；单载具渲染不掉帧。
- 网络：输入 ≤ 20 Hz、状态/HUD ≤ 10 Hz、模型仅 join/reload 按需分片；燃料/血量/动力丧失状态低频同步。
- 首次模型同步约 150 KiB/客户端（压缩约 80 KiB）；只同步缺失/变更；并发 join 限速。
- 新增功能必须给出实测或可复核的预算数据，否则不合并。

### 铁律十二：许可与文档

- **已确认 GPL-3.0-only**：ImmersiveAircraft 代码/模型进入本项目；发布提供 LICENSE/NOTICE/完整对应源码/署名。
- HiOre 为 LGPL-3.0；保留 LICENSE/NOTICE；修改部分按 LGPL 开源。
- HiOre 通用预览控件/接口以 LGPL-3.0 贡献；IA 派生模型解析/渲染留本项目 GPL-3.0，**不得复制进 HiOre**（见 `HIORE_MODEL_PREVIEW.md`）。
- 发布产物包含 LICENSE/NOTICE/署名；README 含非官方免责声明。
- `PLAN.md` 每阶段同步；`REQUIREMENTS.md`/`FEASIBILITY.md` 变更原地更新。
- 模型/配置统一放 `config/flymetothemcoo/`；模型由服务端分发，客户端只缓存（D11）。
- 部署为单一生存服；不做 Velocity 跨服（D12 作废、G7 取消）。载具包由服主在服务端手动投放，客户端缓存仅来自当前服务器。
- D14 只用原版粒子；不注册自定义 `ParticleType`。
- `README.md` 只写安装/使用/兼容/免责声明，不引用内部开发文档。

---

## 4. 标准执行流

1. **Context Load**：读 `PLAN.md` 当前 Phase → `REQUIREMENTS.md` 相关 FR → `FEASIBILITY.md` 风险/Gate；涉及 GUI 时读 HiOre 对应文档。
2. **Pre-check**：确认 Gate 是否通过；确认不污染 registry；确认配置/协议版本；确认许可。
3. **Implement**：只改目标模块；跨层先改契约；同文件废弃逻辑当场删除。
4. **Verify**：单测 + Gate 证据 + 实机截图/日志；失败不得跳过。
5. **Sync**：更新 `PLAN.md`；需求/风险变化更新对应文档；协议/schema 变化记录版本；commit/push 到 GitHub；非平凡修复用 `alioth` 登记。
6. **Docs（硬性 DoD）**：任何用户可见功能或设计决策变更，必须在**同一提交**内更新 `PLAN.md` 与相关 `REQUIREMENTS.md`/`FEASIBILITY.md`（决策变更标 superseded），否则视为未完成；“阶段”= **每个 Gate/里程碑**（Gx / Phase x），不是大 Phase。提交前必须跑 `./gradlew docsCheck`（pre-commit 亦会执行），失败不得提交。

---

## 5. 提交前自检

- [ ] 没有注册任何同步 registry 内容
- [ ] 客户端不能直接改位置/血量/材料/解锁
- [ ] 载具逻辑由配置驱动，无硬编码载具分支
- [ ] reload 原子切换、失败回滚、错误隔离
- [ ] 协议/schema/模型版本已记录
- [ ] `mod_version` 符合 `<year>.<features>.<fixes>+<mc>`，且未回退
- [ ] 路径/大小/频率/权限校验齐全
- [ ] 代理实体 NoAI/NoGravity/Silent/Invulnerable/noPhysics/持久化
- [ ] 未装客户端不收到载具 payload
- [ ] 渲染无 raw OpenGL；Sodium/Iris 已验证
- [ ] 持久化重启/崩溃测试通过
- [ ] 性能预算有数据
- [ ] LICENSE/NOTICE/署名齐全
- [ ] HiOre 通用层不含 IA/GPL 代码；本项目模型层未反写 HiOre
- [ ] `PLAN.md` 与实际进度同步
- [ ] 已验证并 commit/push 到 GitHub（或记录网络阻塞原因）
- [ ] 非平凡问题已在当次会话用 `alioth` 登记（现象/根因/修复/验证）
- [ ] 没有在 README 引用内部文档
- [ ] 已在同一提交更新 `PLAN.md` 与相关 `REQUIREMENTS.md`/`FEASIBILITY.md`（决策变更已标 superseded）
- [ ] `./gradlew docsCheck` 通过（版本 / 过时词 / D 表 / Gate 证据 / 变更记录格式一致）

---

## 6. 反模式

| 反模式 | 为什么禁止 | 正确做法 |
| :--- | :--- | :--- |
| 为省事注册自定义 EntityType/Item | 未装客户端直接无法进服 | 用原版代理实体 + 配置 |
| 客户端直接设置载具位置/血量 | 可作弊、状态分叉 | 服务端权威 + 输入 payload |
| 在代码里写 `if (id.equals("biplane"))` | 违背配置驱动 | 配置字段/可选能力 |
| reload 时边解析边替换 | 半新半旧、崩溃 | 全量校验后原子切换 |
| 每帧重建模型/纹理 | 卡顿、内存泄漏 | 哈希缓存 + 变更时重建 |
| 用 raw OpenGL 画模型 | 违反 26.2 渲染契约 | `SubmitNodeCollector`/`RenderPipeline` |
| 用原版 GUI 容器承载功能 | 未装客户端不可用、视觉分叉 | HiOre 客户端 Screen |
| 代理实体不加 NoAI/Invulnerable | 被 AI/伤害/拴绳干扰 | 代理实体隔离 + 事件拦截 |
| 只测装 mod 客户端 | 核心需求是未装客户端可玩 | G1/G2 必须用原版客户端 |
| 让未装客户端打开 GUI/驾驶 | 无客户端 UI/控制，必崩或分叉 | 仅观察；GUI 只对装 mod 客户端开放 |
| 先做完整 GUI 再验证代理实体 | 方向错误返工 | 先 Gate G1/G2/G3 |
| 把 IA/GPL 代码复制进 HiOre | 许可污染 LGPL 项目 | 通用层 LGPL，模型层 GPL 留本项目 |
| 让 HiOre 侧凭空实现 `.bbmodel` | 缺乏载具模型上下文，返工 | 契约先行 + 本项目真实模型验证 |
| 只查默认分支就当最新 | 官方 26.2 分支已存在，会误判“必须重写” | 先查 branches/tags/releases，再下结论 |
| 在 README 写 Phase/内部文档 | 用户文档污染 | README 只写使用方式 |
---

## 7. 远程同步与 Alioth 经验登记

### 7.1 GitHub 同步（防止本地丢失）

- 远程仓库：`https://github.com/McooServers/Fly-Me-to-the-Mcoo.git`
- 每个可验证阶段、非平凡变更或文档同步完成后，立即 `git add` / `commit` / `push` 到 `origin` 当前分支；默认 `main`。
- 推送前检查 `git status` 与 `.gitignore`；不得提交 `.research/`、`build/`、`run/`、`.gradle/`、`.arts/`、`.codeartsdoer/`、`.security/`、日志、密钥或本机绝对路径产物。
- 不得把未验证代码标为“完成”后推送；提交信息说明变更与验证结果。
- 网络不可用时，先完成本地 commit，并在 `PLAN.md` 记录“已提交未推送”与原因；网络恢复后立即 push。
- 文档与代码同仓同步；发布前必须确认远程包含最新 `PLAN.md` 与需求/契约文档。
- 直接推送失败时立刻尝试使用SSH推送。

### 7.2 Alioth 经验登记（非平凡问题）

- 每次定位并修复**非平凡问题**，必须在**当次会话内立即**调用 `alioth` skill，向项目中枢登记一条精炼经验。
- 经验必须包含四段：**现象 / 根因 / 修复 / 验证**。
- 经验必须可复核：附错误信息/日志、涉及文件与版本、验证命令与结果、必要的截图/坐标。
- 不等到阶段结束再补记；不把经验只留在对话或提交信息里。
- 平凡问题（typo、格式、单行重命名）不强制登记；是否“非平凡”按是否涉及构建/API/渲染/网络/持久化/许可/兼容性判断。
---

## 8. 版本号规则

格式固定为：

```
<年份>.<累计功能数>.<累计修复数>+<目标MC版本>
```

示例：`26.100.500+26.2`（示例值，不是当前版本）。

| 字段 | 含义 |
| :--- | :--- |
| `26` | 年份代号，与目标 Minecraft 大版本对应；跨年时年份 +1 |
| `100` | 累计新增的用户可见功能数；发布后不重置 |
| `500` | 累计修复的问题数；发布后不重置 |
| `+26.2` | 该 jar 适用的 Minecraft 版本 |

规则：

- 开发阶段与上线维护阶段使用同一格式。
- 累计计数不随版本发布重置；上一个版本号只能递增，不能回退。
- 目标 Minecraft 跨年时：年份 +1、功能数 +1（移植本身计为一个功能），修复数保持不变。
- 每个通过 Gate 的用户可见功能使功能数 +1；每个非平凡修复使修复数 +1。
- 版本号写入 `gradle.properties` 的 `mod_version`，由 `fabric.mod.json` 的 `${version}` 展开；提交前核对 jar 名。
- 当前基线：G1 原版兼容 + G2 代理可见性 + G3 模型/预览 + G4 持久化/重连 + G5 配置/schema/分发 + Phase 4 浏览器式 GUI 计为 10 个功能、修复 5 个，版本 `26.10.5+26.2`（已提交并推送，见 `PLAN.md`）。