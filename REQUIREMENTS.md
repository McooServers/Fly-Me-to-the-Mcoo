# Fly Me to the Mcoo — 需求与决策规格

> 状态：**v0.8（2026-12-02）**。本文件是**唯一产品需求与决策（D1–D14）事实源**。
> 开发约束见 `AGENTS.md`；阶段进度与平台化路线见 `PLAN.md`；HiOre 3D 预览契约见 `HIORE_MODEL_PREVIEW.md`；Phase 0 历史调研归档见 `docs/archive/FEASIBILITY.md`。
> 术语：载具包（Vehicle Pack）、载具定义（Vehicle Definition）、载具实例（Vehicle Instance）、代理实体（Proxy Entity）、未装客户端（Vanilla Client）。

---

## 1. 项目定位与范围划分

Fly Me to the Mcoo 是面向 Minecraft Java Edition **26.2**（Fabric）的**通用载具平台（载具包驱动）**。项目吸收 ImmersiveAircraft 的 `.bbmodel` 渲染与飞行手感经验，移除其自定义物品、合成表、武器与自定义实体注册，改为：

- **服务端权威**：物理、研发、制造、维修、燃料、召唤、收纳与销毁全部由服务端裁决；
- **原版客户端兼容**：服务端不注册任何同步 registry 条目，通过原版代理实体向未装 mod 客户端呈现载具；
- **纯客户端 HiOre GUI**：所有管理与交互在客户端界面完成，不依赖原版容器；
- **服务端主导资产分发与热加载**：服务端为配置/模型唯一事实源，客户端按 SHA-256 差量缓存，`/flymetothemcoo reload` 动态增删改载具。

### 1.1 两阶段范围边界

| 阶段 | 范围定位 | 明确不做 |
| :--- | :--- | :--- |
| **前期技术验证（PoC，即将收尾）** | 以内置 `bamboo_hopper` / `biplane` 验证核心技术链路（零 registry 污染、代理实体、26.2 `.bbmodel` 世界/PIP 渲染、服务端物理与存档、热加载与资产分发、双端打包隔离） | 不在原型代码上过度打磨所有产品细节（如完整管理命令、精细物理调参、全量安全防刷，留待平台期按新架构统一实现） |
| **平台化正式一期** | 载具包（`.zip`/目录）驱动与第三方命名空间（详规待 `VEHICLE_PACK_SPEC.md` 落档）、通用代理多模型动态渲染、全量 `physics` 配置驱动、含外置纹理的真差量分发、完整机库 GUI/经济/销毁确认与官方示例包 | 不做武器、物品/合成表、多人乘客位、共享/转让/交易、自定义粒子/音效、跨服携带（D12 已作废）、多 MC 版本单包兼容、地面载具完整操控（仅保留类型与代理入口） |

---

## 2. 部署形态与角色

| 形态 | 服务端 | 客户端 | 预期行为 |
| :--- | :--- | :--- | :--- |
| A 完整 | 装 mod | 装 mod | 全部功能、自定义 `.bbmodel` 渲染、HiOre GUI、HUD |
| B 原版客户端（硬需求） | 装 mod | 未装 | 正常进服与原版游玩；仅观察代理实体与红/黄发光；**不能打开 GUI、驾驶、召唤或乘坐** |
| C 客户端独装 | 未装 | 装 mod | 安全降级：不崩溃、不显示载具入口、不发送载具 payload |
| D 单人 / 局域网 | 装 mod | 装 mod | 同 A，集成服务器路径可用 |

- **驾驶员（Owner / Pilot）**：研发、制造、维修、加注、召唤、收纳、驾驶、销毁本人载具。
- **其他玩家（Observer）**：仅观看，不可乘坐、共享、转让或交互（D9）。
- **管理员 / 服主（OP / Admin）**：投放载具包、执行 `reload`/管理命令、查看诊断与配置策略。

---

## 3. 功能需求

### FR-01 载具包、定义目录与热加载

- 服务端资产统一存放在 `config/flymetothemcoo/`（当前 PoC 为 `vehicles/<id>/`，平台化将演进为载具包结构，见后续 `VEHICLE_PACK_SPEC.md`）；客户端本地 `cache/` 仅作加速缓存，不是事实源（D11）。
- 定义至少覆盖：ID、类型（`AIR`/`GROUND`）、显示名、模型与纹理、代理类型、物理参数、单座位、碰撞箱、研发经验、制造与维修材料、燃料系统、拥有上限。
- `/flymetothemcoo reload` 重新扫描加载：**采用单包/单定义错误隔离 + 单项内部原子切换**（校验通过再切换快照；单项失败保留该项旧快照或跳过，不影响其他正常载具）。
- **删除定义并 reload 后，立即从 GUI 与世界清理对应实例、代理实体与制造槽，不返还材料**（D13）；正在驾驶的玩家先安全下机。
- reload 后服务端向在线客户端同步新 `Manifest` 与变更资产，客户端无须重启即可刷新渲染与 GUI。

### FR-02 载具实例与归属

- 研发解锁**载具类型**；制造产生**载具实例**（含实例 UUID、定义 ID、所有者 UUID、血量、燃料、维度/位置、状态、最后使用时间）。
- 实例仅所有者本人可用，不可共享、乘坐或转让（D9）。
- 每类型拥有上限由 `max_owned` 配置（默认 1）；**每名玩家同时仅允许 1 个 ACTIVE 载具**（D8）。
- 主动销毁不返还材料，必须经过 10s 倒计时或二步确认（D9）。

### FR-03 研发（经验解锁）

- 展示解锁所需经验等级（`research.levels`，0 表示无需经验）；点击后服务端原子扣除经验并**立即解锁**。
- **无 CD、无队列、无离线等待；不可取消、不返还经验**（D7 修订）。研发只耗经验，材料属于制造阶段。

### FR-04 制造（逐项提交材料）

- 研发解锁后在同一“研发”标签页展示制造材料清单；玩家按材料项**逐项提交**，服务端原子校验并扣除背包物品。
- 已提交数量持久化保存在玩家制造槽（按玩家 + 载具定义）；关界面/下线不丢失、**不返还**（D7）。
- 全部材料到齐后“制造载具”可用，点击后服务端复核并**立即生成实例**进入 `STORED`，同步清空该制造槽；无 CD/队列/等待。定义删除时同步清理制造槽（D13）。

### FR-05 维修与销毁

- 实例受损后在仓库页点击维修，服务端原子扣除配置材料并**立即修复**（默认修满）；无 CD/等待/取消/返还。
- 血量归零**不摧毁载具**，降为最低耐久并失去动力（滑行停稳，必须维修恢复，D6）。
- 主动销毁须完成 10s 倒计时或二步确认，由服务端校验销毁 token 防伪造，不返还任何材料（D9）。

### FR-06 召唤与收纳

- 召唤校验维度、距离、空间与地面条件；**空中默认拒绝召唤**；**无召唤冷却**（D8）。
- 每名玩家同时仅 1 个 ACTIVE：召唤新载具时自动安全收纳旧载具（D8）；同一实例严禁存在多个代理实体。
- 收纳先让驾驶员安全下机，再移除代理实体并将最新血量/燃料/位置写回存档。

### FR-07 浏览器式 HiOre GUI

全部交互由 HiOre 客户端界面承载（不打开原版容器）：

1. **标题栏**：左侧标题 + 右侧关闭按钮 `×`；点 `×` 或再次按快捷键均可关闭。
2. **标签栏**：`OreTabs` 固定三个标签：`仓库`、`研发`、`设置`（标签本身不可关闭）。
3. **仓库页**：左侧已拥有载具卡片网格（窄窗口自动降列）+ 搜索与 `AIR`/`GROUND` 过滤；右侧无边框 3D 模型预览（`OreModelPreview.setChromeVisible(false)`），下方耐久/燃料条与维修、召唤、加注燃料、收纳、销毁操作。
4. **研发页**：左侧全部可用载具网格 + 搜索/过滤（平台化后支持按载具包筛选）；右侧无边框 3D 预览，未解锁显示经验解锁按钮，已解锁显示逐项材料提交格与制造按钮。
5. **设置页**：HUD 四角位置与开关、打开 GUI 快捷键、协议版本、客户端缓存与诊断信息。

约束：最小 320×240 逻辑像素；沿用 HiOre 视觉 Token；跨仓 3D 预览契约与许可边界见 `HIORE_MODEL_PREVIEW.md`。

### FR-08 操控、燃料与 HUD

- 服务端权威模拟；客户端按 ≤ 20 Hz 发送油门、俯仰、偏航、刹车与单调 `seq`；单驾驶员（D3）。
- **燃料系统**：采用 26.2 原版熔炉燃料（`FuelValues`），容量与消耗率由定义配置，在 GUI 中加注（D4）。
- 燃料耗尽或血量归零时失去动力：飞行载具滑行降落且无法起飞，地面载具滑行停稳。
- 物理参数由配置驱动（覆盖 ImmersiveAircraft 的 `fuel`、`yawSpeed`、`pitchSpeed`、`engineSpeed`、`acceleration`、`friction`、`horizontalDecay`、`verticalDecay`、`brakeFactor`、`pushSpeed`、`glideFactor`、`driftDrag`、`lift`、`rollFactor`、`groundPitch`、`wind`、`mass`、`groundFriction`、`waterFriction` 等）。
- **HUD**：使用 Fabric `HudElementRegistry`，仅显示**速度、燃料、耐久**，四角任选且可关闭（D10）。
- **粒子**：只使用原版粒子，不注册自定义 `ParticleType`（D14）。

### FR-09 跨客户端可见性与代理实体

- 代理实体：AIR 为幼年 `minecraft:happy_ghast` + 红色发光；GROUND 为 `minecraft:minecart` + 黄色发光（D3）。
- 代理实体必须无 AI、无重力、静音、无敌、持久化、`noPhysics`，仅承载 1 名驾驶员且拦截非 owner 及原版骑乘/喂养/拴绳/繁殖交互。
- 装 mod 客户端识别代理实体并隐藏原版模型，改为渲染对应载具定义的 `.bbmodel`（**不得按代理实体类型硬编码单一模型**）；驾驶员仍由原版玩家渲染。
- **定义标识同步**：原版 scoreboard tags 不会同步给客户端，服务端仅在内部用 tags/UUID 关联实例；客户端必须通过原版同步元数据或轻量网络映射获取每个代理实体对应的载具定义 ID。

### FR-10 载具血量与伤害

- 载具血量独立于无敌代理实体；服务端拦截并映射玩家攻击、爆炸、碰撞、火焰、溺水、虚空等伤害源。
- 血量归零执行 D6（最低耐久 + 失去动力 + 滑行 + 必须维修），不摧毁、不掉落。

### FR-11 持久化与部署

- 载具实例、解锁状态与制造槽全部持久化至世界 `SavedData`；代理实体只保存实例 UUID，重启/崩溃后不得复制或丢失，并自动自愈孤立实体或缺失代理。
- **单一生存服部署（D12 作废）**：不做跨服/跨子服携带，服务器重启后按本服存档恢复。

### FR-12 权限与管理

- 管理命令（OP level 2）：`reload`、`give`、`remove`、`list`、`summon`、`store`、`debug` 等；管理员敏感操作记日志。
- 玩家入口：可配置客户端快捷键 + `/flymetothemcoo garage` 客户端命令；所有非 owner 越权请求一律拒绝。

### FR-13 兼容性与降级

- 原版客户端进服硬兼容；客户端独装连原版服安全降级。
- 启动时检测与 ImmersiveAircraft 共存并给出明确提示；与 Sodium / Iris 兼容（无 raw OpenGL）。
- 协议版本不匹配时拒绝载具功能并提示原因，但允许玩家正常原版游玩。

### FR-14 地面载具预留

- 定义类型、代理实体（矿车 + 黄发光）、状态机与 GUI 过滤器须支持 `GROUND`；完整地面物理操控与地面载具包留待平台扩展阶段实现。

---

## 4. 非功能需求

- **NFR-01 性能与带宽**：服务端 100 实例稳态 < 1 ms/tick；客户端模型/纹理按哈希缓存不每帧重建且支持 LOD；输入 ≤ 20 Hz、状态/HUD ≤ 10 Hz、资产仅 join/reload 差量分片下发并限速；单载具上限（模型 ≤ 4 MB、纹理 ≤ 2048×2048、面数 ≤ 2000）。
- **NFR-02 安全**：服务端全权裁决；资产路径严格限定在 `config/flymetothemcoo/`（拒 `..`/绝对路径/符号链接逃逸）；JSON 与模型解析设上限；请求限频、距离/归属校验、requestId 去重与销毁 token 防重放。
- **NFR-03 可维护性**：MC/Fabric API 严格隔离在 `adapter-262`；协议、定义 schema、模型格式独立版本化；纯 Java 核心具备单测覆盖。
- **NFR-04 可观测性**：关键生命周期、reload、拒绝原因与缓存命中均记结构化日志；单项失败不崩整服/整帧。
- **NFR-05 许可与合规**：本项目 **GPL-3.0-only**（含 LICENSE/NOTICE/完整源码/ImmersiveAircraft 署名）；HiOre 为 **LGPL-3.0-only**，打包方式与 `NOTICE` 保持一致；平台化后须在 `VEHICLE_PACK_SPEC.md` 明确第三方纯数据/模型载具包的许可边界。
- **NFR-06 文档与本地化**：用户文案支持 `zh_cn` 与 `en_us`；`README.md` 不引用内部开发文档。

---

## 5. 载具定义 Schema（PoC v2 → 平台化 v3）

当前前期验证代码采用 **schema v2**（兼容 v1 迁移，忽略已取消的 `time_seconds`/`queue_size` 字段）：

```json
{
  "schema_version": 2,
  "id": "flymetothemcoo:bamboo_hopper",
  "type": "AIR",
  "display": { "name_key": "vehicle.flymetothemcoo.bamboo_hopper" },
  "model": { "file": "bamboo_hopper.bbmodel", "texture": "bamboo_hopper.png", "scale": 1.0, "lod": true },
  "proxy": { "entity": "minecraft:happy_ghast", "baby": true, "glow_color": "red", "max_passengers": 1, "owner_only": true },
  "physics": { "engineSpeed": 0.025, "lift": 0.18, "yawSpeed": 3.5, "pitchSpeed": 3.5, "rollFactor": 30.0, "mass": 2.0 },
  "fuel_system": { "enabled": true, "capacity": 1000, "consumption": 1.25, "accepted": "vanilla_furnace_fuel" },
  "seats": [{ "x": 0.0, "y": 0.625, "z": 0.9375 }],
  "bounding_boxes": [{ "width": 1.1, "height": 1.0, "x": 0.0, "y": 0.0, "z": 2.0 }],
  "research": { "levels": 3 },
  "craft": { "materials": [{ "item": "minecraft:bamboo", "count": 64 }], "instant": true },
  "repair": { "materials": [{ "item": "minecraft:bamboo", "count": 16 }], "instant": true, "health_per_batch": 100 },
  "limits": { "max_owned": 1, "destroy_confirm_seconds": 10, "max_health": 100, "min_durability": 1 }
}
```

**平台化 schema v3 演进方向（待 `VEHICLE_PACK_SPEC.md` 冻结）**：
- 解除 `id` 命名空间固定 `flymetothemcoo` 的限制，改为 `<pack_id>:<vehicle_id>` 以支持多载具包共存；
- 增加包级清单（`pack.json`：包 ID、版本、作者、依赖/兼容版本）与外置多纹理/动画/相机/最大高度等扩展字段；
- `materials` 正式支持物品 ID 与物品标签（`#minecraft:planks`）。

---

## 6. 网络协议（PoC v2 → 平台化 v3）

### 6.1 当前 PoC 已验证基线（协议 v2）

| 方向 | Payload | 频率 | 说明 |
| :--- | :--- | :--- | :--- |
| C2S | `ControlPayload` | ≤ 20 Hz | 油门、转向、俯仰、刹车、`seq` |
| S2C | `HudPayload` | ≤ 10 Hz | 速度、燃料、耐久、动力状态 |
| C2S | `GuiRequestPayload` | 事件 | `OPEN`/`RESEARCH`/`SUBMIT`/`CRAFT`/`REPAIR`/`SUMMON`/`STORE`/`DESTROY`/`REFUEL` |
| S2C | `GuiStatePayload` | 变化时 | 玩家经验、载具定义与制造槽视图、实例视图、结果消息 |
| S2C | `ManifestPayload` | join/reload | 定义版本 + 各载具 SHA-256 摘要 |
| S2C | `ModelDataPayload` | 按需 | 通过 `registerLarge`（8 MB 上限）传输 `.bbmodel` 字节 |

### 6.2 平台化目标协议（v3 演进项）

在进入平台化开发时补齐以下契约：
- **握手与真差量同步**：新增 `Hello`(C2S，携带协议版本与本地已有 SHA-256 集合) / `HelloAck`(S2C，版本不匹配安全降级)，服务端仅下发客户端缺失或变更的资产；
- **统一资产分片与限速**：将 `ModelDataPayload` 演进为按内容 SHA-256 寻址的 `AssetData`（同时覆盖 `.bbmodel` 与外置 `.png` 纹理），单玩家按 tick 限速排队；
- **动态代理映射**：新增轻量实体映射同步（`entityId ↔ definitionId`），解除客户端按代理实体类型硬编码模型；
- **安全与反馈**：新增 `DestroyConfirm`（携带服务端签发 token）、服务端请求限频、requestId 去重与结构化错误码。

---

## 7. 状态机

- **载具实例**：`STORED → SUMMONING → ACTIVE → STORING → STORED`；异常分支：`ACTIVE → ACTIVE_DISABLED`（血量归零或无燃料失控，维修/加注恢复）、`ACTIVE/STORED → DESTROYED`（owner 确认销毁或定义删除，不返还）、`SUMMONING → STORED`、`STORING → ACTIVE`。
- **玩家进度**：研发 `LOCKED → UNLOCKED`（即时扣经验）；制造 `IDLE → MATERIALS_SUBMITTED → OWNED`（逐项提交、到齐即时制造）；维修 `DAMAGED → IDLE`（即时扣材料修满）。无 CD/队列/返还。

---

## 8. 系统级验收标准

1. **原版兼容**：服务端装 mod，原版 26.2 客户端无 registry 错误正常游玩，仅观察代理实体与发光，无法交互/驾驶。
2. **双端渲染**：装 mod 客户端按载具定义动态渲染对应 `.bbmodel` 与外置纹理，隐藏原版代理实体；Sodium / Iris 兼容且有 LOD。
3. **服务端权威与安全**：伪造状态、越权、路径穿越、超限资产、伪造销毁 token 与非法频率均被服务端拒绝并记录。
4. **热加载与差量分发**：新增/修改/删除载具包后 `reload` 单项隔离生效，客户端仅下载缺失/变更资产并刷新 GUI，删除定义立即清理实例与槽位。
5. **持久化**：服务器重启/崩溃/重连后实例、耐久、燃料、位置、解锁与制造槽不丢失、不复制。
6. **GUI / HUD / 性能 / 合规**：浏览器式三页 GUI 与四角三值 HUD 可用；100 实例服务端耗时、首次/差量带宽有实测数据；双端打包与 GPL/LGPL 合规。

---

## 9. 决策记录（唯一权威 D 表）

| ID | 决策项 | 状态 | 结论 |
| :--- | :--- | :--- | :--- |
| D1 | 许可 | **已确认** | **GPL-3.0-only**；复用 IA 模型与控制代码，发布提供 LICENSE / NOTICE / 完整源码 / 署名 |
| D2 | 未装客户端交互 | **已确认** | 仅观察，不打开 GUI、不驾驶、不召唤、不乘坐 |
| D3 | 代理实体与乘员 | **已确认** | 固定单驾驶员；AIR 用幼年快乐恶魂（红发光），GROUND 用矿车（黄发光） |
| D4 | 燃料系统 | **已确认** | 保留；使用 26.2 原版熔炉燃料（`FuelValues`），在 GUI 中加注 |
| D5 | HiOre 3D 预览 | **已确认** | 扩展 HiOre 通用控件 `OreModelPreview`（LGPL），模型解析/PIP 留本项目（GPL）；见 `HIORE_MODEL_PREVIEW.md` |
| D6 | 血量归零 | **已确认** | 不摧毁、不掉落；降到最低耐久并失去动力滑行，必须维修恢复 |
| D7 | 研发/制造/维修节奏 | **已修订** | **即时完成，无 CD / 队列 / 离线等待**；研发扣经验，制造逐项提交材料并自动入库，维修即时；不可取消、不返还（取代早期离线 3s/队列 1 方案） |
| D8 | 召唤限制 | **已确认** | 无召唤冷却；每玩家同时仅 1 个 ACTIVE，新召唤自动收纳旧载具；空中默认拒绝召唤 |
| D9 | 归属与销毁 | **已确认** | owner-only，不可共享/乘坐/转让；销毁不返还且须 10s 倒计时或二步确认 |
| D10 | HUD | **已确认** | Fabric `HudElementRegistry`，屏幕四角任选，仅显示速度 / 燃料 / 耐久，可关闭 |
| D11 | 资产位置与分发 | **已确认** | 服务端 `config/flymetothemcoo/` 为唯一事实源，服务端差量分发，客户端只缓存 |
| D12 | 部署形态 | **已作废** | **单一生存服部署，不做跨服（原 Velocity 跨服与 G7 已取消）** |
| D13 | 删除定义处理 | **已确认** | reload 后立即从 GUI 与世界删除对应实例、代理实体与制造槽，不返还材料 |
| D14 | 粒子与音效 | **已确认** | 只使用原版粒子，不注册自定义 `ParticleType`；尾迹/自定义音效后续评估 |

---

## 10. 变更记录

| 日期 | 版本 | 变更摘要 |
| :--- | :--- | :--- |
| 2026-11-30 | 0.1–0.4 | 建立需求基线；冻结 D1–D14 初始决策与 HiOre 3D 预览跨仓契约 |
| 2026-11-30 | 0.5 | 修订 D7：取消全部 CD / 队列 / 离线等待，整合研发与逐项提交制造；确认浏览器式 GUI 与 schema v2 |
| 2026-12-01 | 0.6 | 同步 PoC 阶段协议 v2 与持久化/配置/模型分发能力边界 |
| 2026-12-01 | 0.7 | 作废 D12（改为单一生存服、取消跨服）；明确转型为“通用载具平台（载具包驱动）”长期定位 |
| 2026-12-02 | 0.8 | 明确两阶段范围（PoC 技术验证收尾 → 平台化一期）；修正协议 v2/v3 对照、FR-09 代理同步表述与平台化命名空间演进；统一本文件为唯一需求与 D 表事实源 |
