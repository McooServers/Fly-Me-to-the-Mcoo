# Fly Me to the Mcoo — 需求规格（Draft）

> 状态：Draft 0.3，2026-11-30。基于用户《Mod 设想》与前期调研整理，**尚未开始开发**。
> 本文是需求事实源；可行性、风险与验证 Gate 见 `FEASIBILITY.md`；阶段状态见 `PLAN.md`；开发约束见 `AGENTS.md`。
> 术语：载具定义（Vehicle Definition）、载具实例（Vehicle Instance）、代理实体（Proxy Entity）、未装客户端（Vanilla Client）。

---

## 1. 项目定位

Fly Me to the Mcoo 是一个面向 Minecraft Java Edition **26.2** 的 Fabric 载具 mod。它以 ImmersiveAircraft 的竹制浮筒飞机（`bamboo_hopper`）与双翼机（`biplane`）模型及飞行手感为起点，移除原 mod 的物品、合成表、武器与自定义实体注册，改为：

- **服务端权威**的载具物理、研发、合成、维修、燃料、召唤与收纳；
- **纯客户端 GUI**（HiOre）承载全部交互；
- **代理实体**让未安装本 mod 的原版客户端也能正常进入服务器，并看到可理解的原版实体表现；
- **服务端主导的模型/配置分发**：服务端是唯一事实源，客户端首次同步、之后只同步变更并本地缓存；
- **配置与模型热加载**，`/flymetothemcoo reload` 即可增删改载具。

### 1.1 目标

1. 服务器安装 mod、玩家未安装 mod 时，玩家可正常登录并进行原版游戏。
2. 服务器与玩家都安装 mod 时，玩家可研发、合成、维修、加注燃料、召唤、收纳、驾驶载具，并看到自定义模型。
3. 未安装 mod 的玩家仅作为观察者：看到飞行载具玩家骑在**幼年快乐恶魂（小号）**上并带**红色发光**；地面载具玩家坐在**矿车**中并带**黄色发光**；不能打开 GUI、不能驾驶、不能召唤、不能乘坐。
4. 载具的模型、操控参数、成本、时间等由配置文件与模型文件驱动，支持热加载，不在代码中硬编码。
5. 为 26.2 → 未来版本（如 27.1）保留清晰的适配层。

### 1.2 非目标（本期）

- 不加入 ImmersiveAircraft 的物品、合成表、武器、升级、多人武器系统、自定义实体注册。
- 不做地面载具的完整玩法；仅保留类型、代理实体与配置入口，具体载具后续加入。
- 不做客户端以外的第三方 UI 库；GUI 统一使用 HiOre。
- 不做服务端资源包强依赖；模型由 mod 自身的协议下发。
- 不做跨版本同时兼容（一个构建只面向一个 MC 版本）。
- 不做共享、乘坐、转让、交易载具。

---

## 2. 部署形态与角色

### 2.1 四种部署形态

| 形态 | 服务端 | 客户端 | 预期行为 |
| :--- | :--- | :--- | :--- |
| A 完整 | 装 mod | 装 mod | 全部功能；自定义模型；GUI 可用 |
| B 原版客户端 | 装 mod | 未装 | 可正常进服、原版游玩；仅观察代理实体与发光；**不能打开 GUI、不能驾驶、不能召唤、不能乘坐** |
| C 客户端独装 | 未装 | 装 mod | 安全降级：不崩溃、不显示载具入口、不发送载具请求；可作为普通客户端连接原版服务器 |
| D 单人/局域网 | 装 mod | 装 mod | 与 A 相同；集成服务器路径必须可用 |

> 形态 B 是硬需求；形态 C 是兼容性需求；形态 D 是开发与验收的快捷路径。

### 2.2 角色

- **召唤者 / 驾驶员（Owner / Pilot）**：研发、合成、维修、加注、召唤、收纳、驾驶；载具仅本人可用。
- **其他玩家（Observer）**：仅允许观看，不可乘坐、共享、转让或交互。
- **管理员（OP）**：`reload`、发放/回收载具、查看诊断、强制收纳。
- **服务器所有者**：配置载具定义、模型、成本、权限与兼容策略。

---

## 3. 功能需求

### FR-01 载具定义、目录与热加载

- 模型和配置文件统一放在服务端 `config/flymetothemcoo/` 专用目录，按载具 ID 分目录。
- 建议目录：

```
config/flymetothemcoo/
  vehicles/
    bamboo_hopper/
      vehicle.json
      bamboo_hopper.bbmodel
      bamboo_hopper.png          # 若模型未内嵌纹理
    biplane/
      vehicle.json
      biplane.bbmodel
  cache/                         # 客户端本地缓存（不是事实源）
```

- jar 内可带默认模板；首次启动复制到 `config/flymetothemcoo/vehicles/`，之后以 config 为准。
- 定义字段至少覆盖：ID、显示名、类型、模型、代理实体、物理参数、单座位、碰撞箱、研发/合成/维修成本与时间、燃料、拥有上限。
- `/flymetothemcoo reload` 重新扫描目录；**解析全部成功才切换**，任一失败保留旧快照并输出可定位的错误。
- **删除定义并 reload 后，立即从 GUI 与世界删除对应实例和代理实体，不返还任何材料**（D13）；正在驾驶的玩家先安全下机。
- 客户端在 reload 后自动收到变更后的定义与模型，并刷新 GUI；无需重启客户端。
- 定义与模型带 `schema_version` / `model_format`，未来可迁移。

### FR-02 载具实例与归属

- 玩家研发解锁的是**载具类型**；合成产生**载具实例**。
- 实例至少有：实例 UUID、定义 ID、所有者 UUID、当前血量、燃料、当前维度/位置、状态、最后使用时间。
- 实例可在“收纳”与“已召唤”之间切换；收纳后代理实体移除，数据保存在世界存档中。
- **仅召唤者本人可使用**；不可共享、乘坐、转让；其他玩家仅观看（D9）。
- 默认每人每类型 1 个实例，可通过 `max_owned` 配置；**每名玩家同一时刻仅 1 个 ACTIVE 载具**（D8）。
- 不想要载具时允许主动销毁；**销毁不返还任何材料，需 10s 倒计时或二步确认**（D9）。

### FR-03 研发

- GUI 展示研发所需原版材料、经验、时间（默认 3s）。
- 玩家提交后由服务端校验背包与经验并原子扣除；失败不得扣除。
- 研发进度按玩家保存；**离线继续**；**不可取消、不返还材料**（D7）。
- 研发完成解锁该载具类型的合成权限。
- 队列默认 1（串行，可配置为 1–3）；等待统一默认 3s，可由定义覆盖。

### FR-04 合成

- 研发解锁后可合成载具实例。
- 材料与时间由定义配置（默认 3s）；服务端校验并扣除。
- 合成完成生成实例，默认进入“收纳”状态，可在机库中召唤。
- **离线继续；每人 1 个串行队列；不可取消、不返还材料**（D7）。

### FR-05 维修与销毁

- 每个实例有独立血量；受损后可在 GUI 中维修。
- 维修消耗配置材料与时间（默认 3s）；维修期间实例不可召唤/驾驶。
- **离线继续；不可取消、不返还材料**（D7）。
- 血量归零不摧毁，按 D6 处理（最低耐久、失去动力、滑行、必须维修）。
- **主动销毁载具需 10s 倒计时或二步确认，且不返还任何材料**（D9）；服务端校验销毁 token，防止伪造。

### FR-06 召唤与收纳

- 召唤：在玩家附近生成代理实体并挂载该实例；校验维度、距离、空间、是否已有实例在场；**无召唤冷却**（D8）。
- **每名玩家同一时刻仅允许 1 个 ACTIVE 载具**；召唤新载具时自动收纳旧载具；**空中默认拒绝召唤**，提示先降落/收纳（D8）。
- 收纳：移除代理实体并把实例数据写回存档；驾驶员安全下机后收纳；本期单驾驶员，不处理额外乘客。
- 同一实例不得同时存在两个代理实体。
- 服务器重启后，已召唤实例应恢复到原维度/位置（或安全收纳），见 FR-11。

### FR-07 GUI

GUI 全部由 HiOre 构建，至少包含：

1. **载具图鉴**：当前 mod 的所有载具；分类/搜索；3D 模型预览；属性与成本；研发/合成状态。
2. **我的机库**：当前玩家拥有的实例；状态（收纳/已召唤/维修中/最低耐久）；召唤/收纳/维修/燃料/销毁按钮。
3. **研发/合成/维修详情**：材料清单、经验、时间、进度；不提供取消按钮（D7）。
4. **设置/帮助**：键位、协议版本、模型重载提示、错误诊断、HUD 四角位置与开关。

约束：

- 不打开原版容器 GUI；不依赖未装客户端可用的原版界面。
- 窗口最小 320×240 逻辑像素；面板居中，允许边缘裁切。
- 视觉 Token 沿用 HiOre `DESIGN_SYSTEM.md`，不新造设计系统。
- 模型预览需要 3D；D5 已确认扩展 HiOre 新增 `OreModelPreview` + 平台接口，由 adapter 用 PIP 渲染 `.bbmodel`。
- 具体契约与跨仓流程见 `HIORE_MODEL_PREVIEW.md`：HiOre 只放通用控件/接口，`.bbmodel` 解析与渲染留在本项目 adapter。
- 销毁按钮必须二次确认/倒计时，避免误触。
- 模型解析/世界渲染优先复用 ImmersiveAircraft 26.2 分支的 `BBModel`/`BBModelRenderer`/`DeferredRenderBuffer`；不得把其自定义 `EntityType`/`VehicleEntity` 注册带入本项目。

### FR-08 飞行控制、燃料与 HUD

- 服务端权威模拟；客户端发送输入，不直接改载具位置。
- **所有载具仅允许 1 名驾驶员；本期不设乘客位**（D3 已确认）。
- 输入至少包括：油门/推力、前后、左右、刹车；键位可配置。
- **保留燃料系统**：使用原版可被熔炉燃烧的燃料（26.2 `FuelValues`）；容量、消耗、可接受燃料由定义配置；加注在自定义 GUI 中完成，由服务端校验并扣除。
- 燃料耗尽或血量归零时**失去动力**：飞行载具滑行降落、不能起飞/移动；地面载具滑行至停、不能移动；必须完成维修/加注后恢复。
- 物理参数由定义配置，至少包括 ImmersiveAircraft 的属性：`fuel`、`yawSpeed`、`pitchSpeed`、`engineSpeed`、`acceleration`、`friction`、`horizontalDecay`、`verticalDecay`、`brakeFactor`、`pushSpeed`、`glideFactor`、`driftDrag`、`lift`、`rollFactor`、`groundPitch`、`wind`、`mass`、`groundFriction`、`waterFriction`。
- 支持地面滑行、起飞、空中俯仰/偏航/滚转、失速/滑翔、着陆；具体手感以 ImmersiveAircraft 为基准。
- **HUD 仅显示速度、燃料、耐久**；位置可在屏幕四角任选；可关闭（D10）。
- **只使用原版粒子**；不注册自定义 `ParticleType`（D14）。尾迹/自定义音效不在本期。

### FR-09 跨客户端可见性

- 服务端为每个载具实例生成一个**原版代理实体**：
  - AIR → `minecraft:happy_ghast`，幼年（小号），红色发光；
  - GROUND → `minecraft:minecart`，黄色发光。
- **每个载具只承载 1 名驾驶员**；代理实体只作为视觉与骑乘载体，不承载额外乘客；`max_passengers = 1`。
- 代理实体必须：无 AI、无重力、无碰撞推进、静音、无敌、持久化，位置/旋转由载具运行时每 tick 设置。
- 装 mod 客户端识别代理实体并**隐藏原版外观**，改为渲染对应 `.bbmodel`；驾驶员仍由原版玩家渲染。
- 未装客户端不收到任何自定义 payload；只看到代理实体、驾驶员与发光颜色。
- **仅召唤者本人可使用**；服务端拒绝非 owner 的骑乘/交互请求；其他玩家仅观看（D9）。
- 代理实体不注册自定义 `EntityType`；不使用任何会参与客户端 registry 同步的自定义内容。
- 载具类型/实例 ID 通过原版同步数据（scoreboard tags / custom name）暴露给装 mod 客户端；详细状态通过自定义 payload 同步。

### FR-10 载具血量与伤害

- 载具血量独立于代理实体血量；代理实体保持无敌。
- 可受到的伤害来源至少包括：玩家攻击、爆炸、碰撞、火焰、溺水、虚空。
- 伤害在服务端结算；未装客户端攻击代理实体时，服务端拦截原版伤害并映射为载具伤害。
- 血量归零**不摧毁载具**：降到最低耐久并失去动力；飞行载具滑行降落、不能起飞/移动，地面载具滑行至停；必须完成修理后恢复（D6）。

### FR-11 持久化与跨服

- 载具实例、研发/合成进度、玩家解锁状态、燃料、血量必须持久化。
- 世界重启、服务器崩溃、玩家下线不得复制/丢失载具。
- 使用世界 `SavedData` 保存实例；玩家进度可用 `SavedData` 或 Fabric Attachment。
- 代理实体只携带实例 UUID；真实数据以服务端存档为准。
- **Velocity 代理 + Fabric 子服**：玩家切换子服时载具自动收纳，不跨服携带；子服重启后恢复（D12）。
- 删除定义/reload 时按 D13 立即清理实例、代理实体与客户端缓存。

### FR-12 权限与管理

- 管理命令至少包括：`reload`、`give`、`remove`、`list`、`summon`、`store`、`debug`。
- `reload` 等管理命令默认需要 OP level 2；权限节点/权限插件兼容需 Gate 验证。
- 玩家入口：至少一个可配置按键打开 GUI；可选 `/flymetothemcoo` 客户端命令。
- 非 owner 的召唤/驾驶/维修/销毁请求一律拒绝；管理员操作记录日志。

### FR-13 兼容性与降级

- 未装客户端可进服（硬需求）。
- 客户端独装连接原版服务器不崩溃、不发载具请求。
- 不与 ImmersiveAircraft 同时安装；启动时检测并给出明确提示。
- 与 Sodium/Iris 等渲染 mod 的兼容性需实测；自定义渲染不得使用 raw OpenGL。
- 与常见保护/经济/载具插件的行为冲突需提供配置开关或文档说明。
- **D12 目标为 Velocity + Fabric 子服**；`ServerPlayNetworking.canSend`、payload 透传、跨服切换需 Gate 验证。
- **D14 只使用原版粒子**；不注册自定义 `ParticleType`，以保证兼容性。
- 客户端与服务端协议版本不一致时：拒绝载具功能但允许原版游玩，并提示原因。

### FR-14 地面载具预留

- 定义、代理实体、GUI、状态机必须支持 `GROUND` 类型。
- 本期不实现地面载具的操控与模型；只保证类型可配置、可识别、可降级。
- 地面载具的代理实体默认矿车，单驾驶员（1 人），见 D3。

---

## 4. 非功能需求

### NFR-01 性能与带宽

- 服务端：单载具每 tick 物理计算应可忽略；100 个载具实例的稳态开销目标 < 1 ms/tick（参考机待定）。
- 客户端：单载具渲染不得导致明显掉帧；支持 LOD/远距离降级；模型缓存不得每帧重建。
- 网络：输入 ≤ 20 Hz；状态 ≤ 10 Hz；HUD 状态 ≤ 10 Hz；模型仅在 join/reload 时按需分片发送。
- 首次同步仅发送缺失模型/定义；之后仅发送 manifest 与变更；客户端按 SHA-256 缓存。
- 单载具资源上限：模型 ≤ 4 MB、纹理 ≤ 2048×2048、面数 ≤ 2000（D11）。

### NFR-02 安全

- 所有成本、血量、位置、模型路径由服务端裁决；客户端请求不得直接改状态。
- 配置/模型路径限制在 `config/flymetothemcoo/` 根目录；拒绝 `..`、绝对路径、符号链接逃逸。
- JSON 解析限制大小/深度/数组长度；模型面数、纹理尺寸、文件大小设上限。
- GUI 请求与输入限频；校验玩家与载具距离、驾驶位、实例归属、owner 身份。
- 管理命令按权限级别校验；销毁/召唤/收纳请求带 requestId/token，防重放。

### NFR-03 可维护与可升级

- MC/Fabric 触碰集中在 `adapter-262`；未来新增 `adapter-271`，core 不改。
- 定义 schema、模型格式、网络协议各自独立版本化。
- 载具逻辑配置驱动；新增载具原则上不改 Java 代码。
- 单测覆盖物理数学、配置解析、状态机、成本计算、协议编解码、权限。

### NFR-04 可观测

- 结构化日志：定义加载、reload 结果、实例状态变化、请求拒绝原因、协议不匹配、模型缓存命中/失效。
- 诊断命令输出：当前定义版本、客户端 mod 检测、实例列表、代理实体状态、缓存 hash。
- 错误隔离：单个载具定义/模型失败不得导致服务器或客户端崩溃。

### NFR-05 许可与合规

- **已确认 GPL-3.0-only**：复用 ImmersiveAircraft 代码/模型；发布提供 LICENSE/NOTICE/完整对应源码/署名。
- HiOre 为 LGPL-3.0；作为依赖使用需保留许可与 NOTICE。
- 发布产物必须包含 LICENSE/NOTICE，并保留原作者署名。

### NFR-06 文档

- `PLAN.md` 每阶段同步；需求/可行性/架构变更原地更新。
- `README.md` 只写安装、使用、兼容与免责声明，不引用内部开发文档。
- 用户可见文案中英文 key 化，至少 `zh_cn`、`en_us`。

---

## 5. 载具定义 Schema（建议 v1）

`vehicle.json` 示例（字段为建议值，最终以实现为准）：

```json
{
  "schema_version": 1,
  "id": "flymetothemcoo:bamboo_hopper",
  "type": "AIR",
  "display": {
    "name_key": "vehicle.flymetothemcoo.bamboo_hopper",
    "description_key": "vehicle.flymetothemcoo.bamboo_hopper.desc"
  },
  "model": {
    "file": "bamboo_hopper.bbmodel",
    "texture": "bamboo_hopper.png",
    "scale": 1.0,
    "lod": true
  },
  "proxy": {
    "entity": "minecraft:happy_ghast",
    "baby": true,
    "glow_color": "red",
    "max_passengers": 1,
    "owner_only": true
  },
  "physics": {
    "fuel": 1.5,
    "yawSpeed": 3.5,
    "pitchSpeed": 3.5,
    "engineSpeed": 0.025,
    "acceleration": 0.8,
    "friction": 0.001,
    "horizontalDecay": 0.99,
    "verticalDecay": 0.985,
    "brakeFactor": 0.96,
    "pushSpeed": 0.02,
    "glideFactor": 0.075,
    "driftDrag": 0.01,
    "lift": 0.18,
    "rollFactor": 30.0,
    "groundPitch": 1.0,
    "wind": 0.04,
    "mass": 2.0,
    "groundFriction": 0.85,
    "waterFriction": 0.95
  },
  "fuel_system": {
    "enabled": true,
    "capacity": 1000,
    "consumption": 1.25,
    "accepted": "vanilla_furnace_fuel"
  },
  "seats": [
    {"x": 0.0, "y": 0.625, "z": 0.9375}
  ],
  "bounding_boxes": [
    {"width": 1.1, "height": 1.0, "x": 0.0, "y": 0.0, "z": 2.0}
  ],
  "research": {
    "materials": [{"item": "minecraft:bamboo", "count": 32}],
    "experience": 10,
    "time_seconds": 3
  },
  "craft": {
    "materials": [{"item": "minecraft:bamboo", "count": 64}],
    "time_seconds": 3
  },
  "repair": {
    "materials": [{"item": "minecraft:bamboo", "count": 16}],
    "time_seconds": 3,
    "health_per_batch": 25
  },
  "limits": {
    "max_owned": 1,
    "queue_size": 1,
    "destroy_confirm_seconds": 10,
    "max_health": 100,
    "min_durability": 1
  }
}
```

字段约束：

- `id` 必须全局唯一，命名空间固定 `flymetothemcoo`。
- `type` 本期仅 `AIR`；`GROUND` 预留。
- `physics` 字段名与 ImmersiveAircraft 对齐，便于直接复用两份现有配置；未提供字段使用默认值。
- `materials` 支持 `item` 与可选 `tag`（如 `#minecraft:planks`）；二者择一。
- 所有时间单位为秒；默认 3s；服务端按 tick 换算。
- `max_passengers` 固定为 1（单驾驶员）；`owner_only` 固定为 true。
- `queue_size` 默认 1（串行）；`destroy_confirm_seconds` 默认 10。
- `bounding_boxes` 仅用于服务端碰撞/伤害判定；代理实体碰撞箱另行处理。
- 模型/纹理路径相对于载具目录，禁止绝对路径与 `..`。

---

## 6. 网络协议（建议 v1）

| 方向 | 消息 | 频率 | 说明 |
| :--- | :--- | :--- | :--- |
| C2S | `Hello` | join 1 次 | 协议版本、mod 版本、客户端缓存 hash 列表 |
| S2C | `HelloAck` | join 1 次 | 协议版本、定义版本、是否允许载具功能 |
| S2C | `Manifest` | join/reload | 定义版本 + 每个载具的 SHA-256 + 大小 |
| S2C | `DefinitionSync` | join/reload | 只发送客户端缺失/变更的模型与定义；`registerLarge` 分片 |
| C2S | `GuiRequest` | ≤ 5 Hz | 打开/刷新 GUI、研发/合成/维修/加注/召唤/收纳 |
| S2C | `GuiState` | 变化时 | 解锁、实例、队列、材料/经验快照 |
| C2S | `ControlInput` | ≤ 20 Hz | 油门、前后、左右、刹车、seq |
| S2C | `VehicleState` | ≤ 10 Hz | 血量、燃料、引擎、pitch/roll、状态 |
| S2C | `HudState` | ≤ 10 Hz | 速度、燃料、耐久；仅装 mod 客户端 |
| C2S | `DestroyConfirm` | 事件 | 实例 ID、倒计时 token、requestId |
| S2C | `ActionResult` | 请求响应 | requestId、结果码、消息 |
| 双向 | `Error` | 事件 | 协议/定义/权限/距离错误 |

约束：

- 使用 Fabric `PayloadTypeRegistry.clientboundPlay().registerLarge(...)` 分片传输模型；客户端按 SHA-256 校验。
- 服务端用 `ServerPlayNetworking.canSend(player, type)` 判断客户端是否安装本 mod；未装客户端不发送任何载具 payload。
- 首次 join 只发送缺失文件；之后只发送 `Manifest` 与变更；客户端缓存作为加速层，不是事实源。
- 所有请求带 `requestId`；服务端去重并校验状态；销毁/召唤/收纳带 token。
- 输入带单调 `seq`；服务端丢弃过期/重复输入，限制频率。
- 协议版本不匹配：`HelloAck` 返回拒绝，客户端进入只读降级，不崩溃。
- 模型分片建议 32 KB/片；每玩家每 tick 最多 1 片；并发 join 可排队。

---

## 7. 状态机

### 7.1 载具实例

`STORED → SUMMONING → ACTIVE → STORING → STORED`

异常分支：

- `ACTIVE → ACTIVE_DISABLED`（血量归零/燃料耗尽，失去动力；可维修恢复）
- `ACTIVE → DESTROYED`（owner 主动销毁，或定义被删除；不返还）
- `SUMMONING → STORED`（生成失败）
- `STORING → ACTIVE`（收纳失败，实体仍在）

> 血量归零不等于销毁；只有 owner 主动销毁或定义删除才进入 `DESTROYED`。

### 7.2 玩家进度

- 研发：`LOCKED → RESEARCHING → UNLOCKED`
- 合成：`IDLE → CRAFTING → OWNED`
- 维修：`IDLE → REPAIRING → IDLE`（最低耐久实例）

规则：离线继续；队列 1（串行）；不可取消、不返还材料；完成写档（D7）。

---

## 8. 验收标准

### 8.1 硬性 Gate

1. **原版客户端进服**：服务端装 mod，原版 26.2 客户端可登录、移动、交互，无 registry 错误/断连。
2. **代理实体可见**：原版客户端看到 AIR 载具玩家骑幼年快乐恶魂（小号）、红色发光；GROUND 玩家坐矿车、黄色发光；仅观察，不能交互/乘坐。
3. **装 mod 客户端渲染**：看到对应 `.bbmodel`，原版代理实体不重复显示；仅 owner 可驾驶。
4. **服务端权威**：客户端伪造位置/血量/材料/owner 无效；输入可驾驶；燃料加注/耗尽/失控滑行；血量归零后最低耐久/动力丧失/维修恢复；断线/重连状态一致。
5. **热加载与分发**：新增/修改/删除定义后 `/flymetothemcoo reload` 生效；删除定义立即从 GUI/世界移除；`OreModelPreview` 可预览 `.bbmodel`；客户端按 hash 缓存、只同步变更；失败回滚。
6. **GUI 功能**：研发、合成、维修、燃料、召唤/收纳、销毁（10s/二步确认）、双预览界面全部可用。
7. **持久化与跨服**：重启/切子服后实例、血量、燃料、位置、研发/合成进度不丢失、不复制；载具不跨服携带。
8. **HUD**：四角任选；仅显示速度、燃料、耐久；可关闭。
9. **安全**：路径穿越、超限模型、刷物品、越权请求、伪造销毁 token 被拒绝并记录。

### 8.2 兼容与质量

- 原版客户端 + 装 mod 客户端混服 30 分钟无异常。
- Velocity 代理 + Fabric 子服至少一次实机验证。
- Sodium/Iris 环境至少一次实机验证；无 raw OpenGL。
- 100 实例稳态服务端开销、客户端帧率、网络流量有实测记录。
- 首次同步与差量同步的带宽数据有实测记录。
- `zh_cn`/`en_us` 文案完整；HiOre 视觉逐控件验收。

---

## 9. 决策记录

| ID | 决策 | 状态 | 说明 |
| :--- | :--- | :--- | :--- |
| D1 | 许可 | **已确认：GPL-3.0-only** | 复用 IA 模型/控制代码；发布提供 LICENSE/NOTICE/源码/署名 |
| D2 | 未装客户端交互 | **已确认：仅观察，不交互** | 不能打开 GUI、驾驶、召唤、乘坐 |
| D3 | 代理实体与乘员 | **已确认：所有载具仅 1 名驾驶员；AIR 幼年快乐恶魂（小号），GROUND 矿车** | 不设额外乘客位 |
| D4 | 燃料 | **已确认：保留；原版熔炉燃料；GUI 加注** | 26.2 `FuelValues` |
| D5 | HiOre 3D 预览 | **已确认：扩展 HiOre，新增 `OreModelPreview` + 平台接口** | 契约见 `HIORE_MODEL_PREVIEW.md`；adapter 用 PIP 渲染 `.bbmodel` |
| D6 | 血量归零 | **已确认：最低耐久 + 失去动力 + 滑行 + 必须维修** | 不摧毁、不掉落 |
| D7 | 研发/合成/维修离线/队列/返还 | **已确认：离线继续；不取消、不返还；默认 3s；队列默认 1（可配置）** | 1 个串行队列足够 |
| D8 | 召唤限制 | **已确认：无召唤冷却；每玩家同时 1 个 ACTIVE；新召唤自动收纳旧载具；保留维度/距离/空间校验** | 空中默认拒绝召唤 |
| D9 | 归属/共享/销毁 | **已确认：仅召唤者本人使用；不可共享/乘坐/转让；其他玩家仅观看；销毁不返还；10s/二步确认** | owner-only |
| D10 | HUD | **已确认：四角任选；仅速度、燃料、耐久；可关闭** | Fabric `HudElementRegistry` |
| D11 | 模型/配置位置 | **已确认：`config/flymetothemcoo/` 专用目录；服务端分发，客户端只缓存** | 首次同步 + 差量 |
| D12 | 服务器类型 | **已确认：Velocity 代理 + Fabric 子服；需 Gate 验证** | payload/`canSend`/跨服 |
| D13 | 删除定义后实例 | **已确认：reload 后立即从 GUI/世界删除，不返还** | 原子清理 |
| D14 | 粒子/音效/尾迹 | **已确认：只用原版粒子；不注册自定义 `ParticleType`** | 尾迹/自定义音效后续 |

---

## 10. 本期范围边界

- 只实现 `bamboo_hopper` 与 `biplane` 两个 AIR 载具定义。
- 只实现单驾驶员；不设乘客位、共享、转让。
- 不实现武器、物品、合成表、升级、涂装、交易、任务。
- 不实现地面载具操控；只保留类型与代理实体。
- 不做服务端资源包分发；模型走自定义协议 + 客户端缓存。
- 不做客户端预测的完整回滚；首期服务端权威 + 客户端插值。
- 不做自定义粒子；只用原版粒子。

---

## 11. 变更记录

| 日期 | 版本 | 变更 |
| :--- | :--- | :--- |
| 2026-11-30 | 0.1 | 基于用户设想与前期调研建立需求草案；补充部署形态、代理实体、热加载、协议、安全、验收与待决策项 |
| 2026-11-30 | 0.2 | 确认 D1–D6：GPL-3.0、未装客户端仅观察、单驾驶员、幼年快乐恶魂/矿车、原版燃料 + GUI、血量归零失去动力、HiOre 扩展 |
| 2026-11-30 | 0.3 | 确认 D7–D14：离线 3s/队列 1/不返还、无召唤冷却/自动收纳、owner-only/销毁确认、HUD 四角、config 目录、Velocity、删除定义立即清理、原版粒子；补充服务端分发与缓存策略 || 2026-11-30 | 0.4 | 明确 HiOre 3D 预览契约与跨仓方案：通用控件/接口在 HiOre（LGPL），`.bbmodel` 解析/渲染在本项目 adapter（GPL）；见 `HIORE_MODEL_PREVIEW.md` |