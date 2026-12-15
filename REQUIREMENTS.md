# Fly Me to the Mcoo — 需求与决策规格

> 状态：**v0.51（2026-12-15）**。本文件是**唯一产品需求与决策（D1–D17）事实源**；变更历史见 `git log`。
> 开发约束见 `AGENTS.md`；阶段进度见 `PLAN.md`；GUI 映射见 `GUI_DESIGN_MAPPING.md`；载具包/协议详规见 `VEHICLE_PACK_SPEC.md`；HiOre 3D 预览见 `HIORE_MODEL_PREVIEW.md`；Phase 0 调研见 `docs/archive/FEASIBILITY.md`。

---

## 1. 项目定位与范围

Fly Me to the Mcoo 是 Minecraft **26.2**（Fabric）的**通用载具平台（载具包驱动）**，平台本体不内置第三方模型；技术实现**能搬尽搬 Immersive Aircraft**，仅解耦其自定义物品/合成/武器/粒子/实体注册。

- **服务端权威**：物理、研发、制造、维修、燃料、召唤与收纳全部服务端裁决。
- **原版客户端兼容**：不注册同步 registry；以原版代理实体（映射载具包碰撞箱）呈现。
- **纯客户端 HiOre GUI**：管理与交互在客户端界面完成，不打开原版容器。
- **1 包 1 载具 `.zip` 与热加载**：仅服主手动投放；服务端唯一事实源，客户端按 SHA-256 差量缓存。
- **明确不做**：玩家上传、主动销毁（D9）、武器、物品/合成、多人乘客、共享/转让、需同步 registry 的自定义粒子/音效、跨服携带（D12 作废）、多版本单包；`GROUND` 三剖面物理与完整驾驶操控已随 Phase 6 交付（STREET/RACE/OFFROAD）；越障严格按 `step_height` 裁决，`OFFROAD` 提供长行程弹簧-阻尼悬挂。

## 2. 部署形态与角色

| 形态 | 服务端 | 客户端 | 行为 |
| :--- | :--- | :--- | :--- |
| A 完整 | 装 mod | 装 mod | 全部功能、模型渲染、HiOre GUI、HUD |
| B 原版客户端 | 装 mod | 未装 | 正常游玩；仅观察代理实体与发光，不能 GUI/驾驶/召唤/乘坐 |
| C 客户端独装 | 未装 | 装 mod | 安全降级：不崩溃、无载具入口、不发载具 payload |
| D 单人/局域网 | 装 mod | 装 mod | 同 A |

- **驾驶员**管理本人载具；**其他玩家**仅观看、不可交互（D9）；**管理员**负责投放载具包、管理命令与诊断。

---

## 3. 功能需求

### FR-01 载具包、目录与热加载

`config/flymetothemcoo/packs/` 下 **1 包 1 载具 `.zip`**，JSONC 定义；仅服主手动投放、禁止玩家上传（D16），客户端只缓存当前服务器（D11）。支持中英文 ZIP 名与零包启动。包必须声明 `license`/`author`/`AIR`/`GROUND`/经验/制造维修材料/燃料（支持多种，不可缺省），其余差异项包内配置。reload 为**单包错误隔离 + 原子切换**；删除定义立即清理实例、代理与制造槽，不返还（D13）。

### FR-02 载具实例、归属、便捷开关与统计

研发解锁类型，制造产生实例（UUID、定义 ID、所有者、血量、燃料、位置、状态、开关与统计）；仅所有者可用，不可共享/乘坐/转让；主动销毁已弃用（D9）；`max_owned` 默认 1，每玩家同时仅 1 个 ACTIVE（D8）。实例开关含加力、低燃料/低耐久警报；统计含里程、燃料、维修材料与操作次数；收藏列表持久化。执行器支持舱门（≤4）、灯光、起落架（默认 `L`/`G`），动作服务端裁决并持久化 `actuatorFlags`。

### FR-03 研发（经验解锁）

解锁弹窗展示 `research.levels`（0 无需经验）；服务端原子扣经验并**立即解锁**；**无 CD/队列/等待，不可取消、不返还**（D7）。

### FR-04 制造（背包齐备检测 + 一键提交）

材料预览实时检测背包（不足红、充足绿）；全部充足才可提交，服务端**一次性原子扣除全部材料**；“制造载具”**立即生成实例**进入 `STORED`；**无 CD/队列/等待，不可取消、不返还**（D7）；删除定义清理未完成状态（D13）。

### FR-05 维修与加注燃料

维护弹窗展示耐久/燃料条与维修/燃料格（红/绿校验）；材料全部充足才可修复/加注，服务端一次性扣除并**立即生效**；单次默认各需 1 个物品，种类/数量包可配置；每 1 个有效燃料物品 +1 燃料（`fuel_value` 可覆盖），容量与 `blocks_per_fuel` 包可配置。按住加注超过 `0.4 s` 后每 `2` tick 发送一次（10 次/秒），服务端专用令牌桶限频。耐久归零**不摧毁**（最低耐久 + 失去动力滑行 + 必须维修，D6）；低燃料/低耐久用顶部居中脉冲横幅（琥珀/赤红、双触发堆叠、关闭角落 HUD 仍显示）与原版音符盒告警音，受实例与客户端告警音开关控制。

### FR-06 召唤与收纳

召唤校验维度/距离/空间/地面；`allowed_dimensions` 不含当前维度返回 `DIMENSION_NOT_ALLOWED`；空中默认拒绝；无召唤冷却（D8）；机头对齐玩家水平视线。每玩家同时仅 1 个 ACTIVE：新召唤自动收纳旧实例并清理跨维度残留代理；同一实例严禁多个代理；收纳先安全下机，再移除所有维度中该实例的全部代理并写回最新状态。**块加载守卫**：仅目标区块已加载时才把找不到代理的 ACTIVE 判为 STORED；STORED/DESTROYED 的残留代理按 `REASON_STORE` 清除。

### FR-07 HiOre 8 屏 GUI 与自适应布局

全部交互由 HiOre 客户端承载（不打开原版容器），坐标与组件见 `GUI_DESIGN_MAPPING.md`：`1600×900` 基准、共用顶栏与 `仓库`/`设置`/`关于` 标签；仓库页含 3D 预览、全部载具/统计/收藏/维护入口与管理区；5 个弹窗覆盖列表、解锁、维护、统计；设置/关于页含三栏偏好与 10 个双向键位；`GuiStatePayload` 到达时原地刷新；设计基准 + Fit-Scale + 弹性/滚动适配各分辨率与 GUI Scale。P6-8 起全部/收藏载具列表为连续像素滚动：滚轮 40 px/格、22/s 指数平滑、可拖拽滚动条与轨道点击、视口裁剪（含 3D 预览），搜索/筛选/重开复位。

### FR-08 操控、物理、动画、相机、燃料与 HUD

**能搬尽搬 IA（D15）**：复用 IA 26.2 物理、`BBAnimationVariables` + mXparser 动画、`MouseFlight`/`VehicleCameraTransform`/`CameraMixin` 相机；废弃 PoC 自造物理。服务端权威模拟，单驾驶员（D3），客户端 ≤20 Hz 输入帧。飞行附属 API 1.2 保留既有签名与基础通道，AIR 载具依次尝试自主/普通 Provider/原生输入（不接管返回 `false`），支持独立轴、机身轴连续旋转、直升机横移与临时镜头；鼠标拖动转向并在停手后自动回中；键位可重绑，`R` 地面单击/空中二次确认下车，装 mod 端动态提示脱离键。API 1.3 新增地面客户端契约：`GroundVehicleStatus`/`GroundVehicleParams` 只读查询、`GroundControlProvider`/`GroundInputSink` 地面输入接管、`GroundControlContext` 遥测上下文与临时镜头接管；地面 Provider 按注册顺序采样，返回 `false`/异常/未写入时无缝回退原生键盘，绝不改服务端状态。

燃料须由包声明并按实际距离消耗（D4），耗尽或血量归零时失去动力；`flight_profile` 支持 `AIRPLANE`/`ROTORCRAFT`/`AIRSHIP`/`QUADCOPTER`/`HELICOPTER`/`SPACESHIP`；普通操控含余速反倾制动、阻尼回正、低速侧移、独立升降与角速度/角加速度限制；`engine_reaction_speed`、固定翼起降距离包配置；AIR 剖面受 **55.0 m/s** 与**绝对 Y** 上限保护（D17）；受管代理从机身外侧底部放人。相机支持三轴自由视角、第三人称机体偏移与真实 Roll/Pitch 同步（D17）；HUD 五行四角可关（D10）；碰撞伤害、翼尖尾迹、IA 音效 + 动态 OGG、位置平滑与日志降噪见 `VEHICLE_PACK_SPEC.md`。

### FR-09 跨客户端可见性、代理实体与统一碰撞箱

AIR 代理为幼年 `minecraft:happy_ghast` + 红色发光；GROUND 为 `minecraft:minecart` + 黄色发光（D3）。代理必须无 AI、无重力、静音、无敌、持久化、`noPhysics`；仅 1 名驾驶员；拦截非 owner 与原版骑乘/喂养/拴绳/繁殖交互。非 owner 提示本地化（装 mod 端双语、纯原版回退中文）。统一碰撞箱（D17）：包声明碰撞箱（复用 IA `BoundingBoxDescriptor`）经 Mixin 映射到代理 `dimensions`/`AABB`。装 mod 客户端隐藏原版模型并渲染对应 `.bbmodel`（**禁止按代理类型硬编码单一模型**），驾驶员仍由原版玩家渲染；客户端通过原版同步元数据或轻量网络映射获取代理定义 ID（scoreboard tags 不同步）。

### FR-10 载具血量与伤害

血量独立于无敌代理实体；服务端映射攻击、爆炸、碰撞、火焰、溺水、虚空等伤害；归零执行 D6（最低耐久 + 失去动力 + 滑行 + 必须维修），不摧毁、不掉落。P6-13：GROUND 载具用真实水方块（`FluidTags.WATER`）与底盘浸水深度判定入水，一旦开进水格/落水/潜入水下立即把耐久归零、状态转为 `ACTIVE_DISABLED` 并切断动力与水平速度（仅触发一次本地化提示与原版水花/烟雾/熄火音效），雨天与干燥岸边不误判；AIR 载具的浮力与水面阻尼保持 IA 原样，不受该规则影响。

### FR-11 持久化与部署

实例、解锁状态与制造槽持久化至世界 `SavedData`；代理只保存实例 UUID；重启/崩溃不复制、不丢失，并自愈孤立实体或缺失代理。**单一生存服部署（D12 作废）**：不做跨服/跨子服携带。

### FR-12 权限与管理

管理命令（OP level 2）：`reload`、`give`、`remove`、`list`、`summon`、`store`、`debug` 等；敏感操作记日志。玩家入口为客户端快捷键 + `/fmtm garage`；客户端命令根独立 `/fmtm`，不得复用服务端根。`/fmtm unlockall` 解锁全部已加载定义并给每种缺失载具发放满状态收纳实例；`/fmtm restore` 补满自己正在驾驶或已召唤载具的燃料/耐久；均要求 OP level 2 和玩家身份并记日志。

### FR-13 兼容性与降级

原版客户端进服硬兼容；客户端独装连原版服安全降级；启动检测 ImmersiveAircraft 共存并提示；与 Sodium/Iris 兼容（无 raw OpenGL）；协议不匹配拒绝载具功能但允许正常原版游玩。

### FR-14 地面载具

定义类型、代理实体（矿车 + 黄发光）、状态机与 GUI 过滤器支持 `GROUND`；P6-1 已实现三剖面地面物理、4 点地形/摩擦采样、台阶跨越与真实重力；P6-2 已打通地面驾驶闭环：W/Space 兼容油门、S 停稳自动倒车、Shift 手刹、G 地面喇叭、鼠标自由观察、`control_ground`/`horn`/`proxy_ground_telemetry` v4 通道、20 个地面动画变量、骨骼锚点大灯/刹车灯/倒车灯、原版轮胎烟/尘土与 m/s+km/h 地面 HUD。P6-3 已交付三款地面载具包（福特野马 65/福特野马 65 改装/侏罗纪公园吉普）与 `examples/vehicle.example.jsonc`/`schema/vehicle.schema.json`。P6-8 增加服务端权威自动转向灯（`A`/`D` 超 0.1 死区点亮对应侧，8 tick 灭灯保持，反向立即切换）与耐久严格 `<20%` 自动双闪（左右同相、大灯关闭与无人停放均保持、维修回血自动关闭）；状态经 `proxy_ground_telemetry` 的 `flags` bit 13..15 以 v4 零破坏方式同步，三包前后琥珀转向灯与吉普后杠外下角倒车灯按模型几何锚定。P6-10 交付 `flymetothemcoo-api` 1.3 地面客户端 API：可选 `v4/proxy_ground_config` S2C 包同步路面剖面/极速/台阶/轮径/轴距/轮距/碰撞安全速度/弹射起步/rev 支持；`FlyMeApi` 提供 `currentGroundStatus()`/`groundStatus(id)`、`currentGroundParams()`/`groundParams(id)` 与地面 Provider 注册；`GroundControlProvider` 仅提交归一化油门/转向/脚刹/手刹，支持 `triggerHorn()`、`setRevving()` 与 `requestCameraOverride(...)`；无 Provider 或全部拒绝时原生键盘行为保持不变。地面 HUD 角落数值与飞行 HUD 共用 `setVehicleHudPanelVisible(false)` 会话开关，顶部低油/低耐久告警保持显示。P6-13 关闭夹角倒车反复 A/D 挤入地下与入水继续驾驶：`GroundMoveResolver` 在平移前用多子盒足迹校验本 tick 旋转（自由起点二分裁剪到最大安全 `yaw`、已贴墙起点只接受严格更浅的逃逸，实际 `yaw` 写回 `GroundPhysicsSolver` 收敛转向）；已重叠起点只允许移动到完全自由或 `escapeDepth` 严格更小的位姿，彻底移除“重叠子盒数不变即可推进”的棘轮；最小平移推离优先 last-known-safe 方向并校验路径穿墙与脚下支撑，无合法自由位姿时冻结整 tick；GROUND 载具入水立即耐久归零、`ACTIVE_DISABLED`、切断动力与水平速度（D6，不删除实体、不掉落物品）。

---

## 4. 非功能需求

- **NFR-01 性能与带宽**：服务端 100 实例稳态 <1 ms/tick；客户端模型/纹理按哈希缓存、不每帧重建且有 LOD；输入 ≤20 Hz、状态/HUD ≤10 Hz、资产仅 join/reload 差量限速；单载具上限模型 ≤4 MB、纹理 ≤2048×2048、面数 ≤3000。
- **NFR-02 安全**：服务端全权裁决；资产路径限定 `config/flymetothemcoo/`（拒 `..`/绝对路径/符号链接逃逸）；JSON/模型解析设上限；限频、距离/归属校验、requestId 去重与销毁 token 防重放。
- **NFR-03 可维护性**：MC/Fabric API 只在 `adapter-262`；五版本独立演进（MC、协议、schema、包格式、模型格式）；纯 Java 核心有单测覆盖。
- **NFR-04 可观测性**：关键生命周期、reload、拒绝原因与缓存命中记结构化日志；单项失败不崩整服/整帧。
- **NFR-05 许可与合规**：GPL-3.0-only（LICENSE/NOTICE/完整源码/IA 署名）；HiOre LGPL-3.0-only、独立客户端依赖；发布须通过 `verifyReleaseJar`（零内置第三方模型/纹理、零 `dev.hiore` 类与嵌套 jar、许可与 `recommends.hiore` 强校验）。
- **NFR-06 文档与本地化**：用户文案支持 `zh_cn`/`en_us`；`README.md` 不引用内部开发文档。

---

## 5. 载具定义 Schema（当前 v4）

- 当前唯一写入格式 **schema v4**（`FlyMeToTheMcoo.SCHEMA_VERSION = 4`）；加载器兼容 v1/v2/v3 迁移。字段字典见 `VEHICLE_PACK_SPEC.md` §4。
- 五版本独立演进：MC `26.2`、协议 `v4`、schema `v4`、包格式 `pack_format=1`、模型 Blockbench `4.0–4.10`；常量以 `FlyMeToTheMcoo` 为准。

## 6. 网络协议（当前 v4）

- 当前协议 **v4**（`PROTOCOL_VERSION = "4"`），payload 标识 `flymetothemcoo:v4/<短名>`；payload 表/频率/限速见 `VEHICLE_PACK_SPEC.md` §6。
- 自定义通信走 Fabric `CustomPacketPayload`；S2C 前 `ServerPlayNetworking.canSend`；C2S 在主线程校验归属/驾驶位/距离/频率/`requestId`/输入范围；未装客户端不发载具 payload；旧标识仅注册“只丢弃”接收器。

## 7. 状态机

- **载具实例**：`STORED → SUMMONING → ACTIVE → STORING → STORED`；异常：`ACTIVE → ACTIVE_DISABLED`（血量归零/无燃料，维修加注恢复）、`ACTIVE/STORED → REMOVED`（仅删包 reload 时按 D13 清理，不返还）、`SUMMONING → STORED`、`STORING → ACTIVE`。
- **玩家进度**：研发 `LOCKED → UNLOCKED`（即时扣经验）；制造 `IDLE → MATERIALS_SUBMITTED → OWNED`（一键扣齐材料后即时入库）；维修/加注（一键扣单次材料即时生效）。无 CD/队列/返还。

---

## 8. 系统级验收标准

1. **原版兼容**：原版 26.2 客户端无 registry 错误正常游玩，仅观察代理实体与发光，无法交互/驾驶。
2. **双端渲染**：装 mod 客户端按定义渲染 `.bbmodel` 与外置纹理，隐藏原版代理；Sodium/Iris 兼容且有 LOD。
3. **权威与安全**：伪造状态、越权、路径穿越、超限资产与非法频率均被拒绝并记录。
4. **热加载与差量分发**：新增/修改/删除包后 reload 单项隔离生效，客户端仅下载缺失/变更资产；删除定义立即清理实例与槽位。
5. **持久化**：重启/崩溃/重连后实例、耐久、燃料、位置、解锁、收藏与制造状态不丢失、不复制。
6. **GUI/性能/合规**：8 屏 HiOre GUI 与四角三值 HUD 可用；100 实例耗时与带宽有实测数据；双端打包与 GPL/LGPL 合规。

---

## 9. 决策记录（唯一权威 D 表）

| ID | 决策项 | 状态 | 结论 |
| :--- | :--- | :--- | :--- |
| D1 | 许可 | **已确认** | **GPL-3.0-only**；复用 IA 模型与控制代码，发布提供 LICENSE / NOTICE / 完整源码 / 署名 |
| D2 | 未装客户端交互 | **已确认** | 仅观察，不打开 GUI、不驾驶、不召唤、不乘坐 |
| D3 | 代理实体与乘员 | **已确认** | 固定单驾驶员；AIR 用幼年快乐恶魂（红发光），GROUND 用矿车（黄发光） |
| D4 | 燃料系统 | **已确认** | 保留；默认煤炭/木炭，1 个有效燃料物品 = +1 燃料（`fuel_value` 可覆盖），容量与 `blocks_per_fuel` 距离消耗由包配置，在维护弹窗加注 |
| D5 | HiOre 3D 预览 | **已确认** | 扩展 HiOre 通用控件 `OreModelPreview`（LGPL），模型解析/PIP 留本项目（GPL）；见 `HIORE_MODEL_PREVIEW.md` |
| D6 | 血量归零 | **已确认** | 不摧毁、不掉落；降到最低耐久并失去动力滑行，必须维修恢复。GROUND 载具进入真实水方块即按本条归零并转 `ACTIVE_DISABLED`（切断动力/水平速度，一次性提示与反馈），AIR 浮力逻辑不受影响 |
| D7 | 研发/制造/维护节奏 | **已修订** | **即时完成，无 CD / 队列 / 离线等待**；研发扣经验；制造与维护自动检测背包（缺料红字/齐备绿字），**全部材料充足才可一键全量扣除**；不可取消、不返还 |
| D8 | 召唤限制 | **已确认** | 无召唤冷却；每玩家同时仅 1 个 ACTIVE，新召唤自动收纳旧载具；空中默认拒绝召唤 |
| D9 | 归属与销毁 | **已修订** | owner-only，不可共享/乘坐/转让；**弃用主动销毁载具功能（取消 10s 倒计时与销毁 token）** |
| D10 | HUD | **已修订** | Fabric `HudElementRegistry`，屏幕四角任选，固定五行显示速度 / 燃料 / 耐久 / 油门 / 高度，三列字体实测紧凑列宽左对齐，可关闭 |
| D11 | 资产位置与分发 | **已确认** | 服务端 `config/flymetothemcoo/` 为唯一事实源，服务端差量分发，客户端只缓存 |
| D12 | 部署形态 | **已作废** | **单一生存服部署，不做跨服（原 Velocity 跨服与 G7 已取消）** |
| D13 | 删除定义处理 | **已确认** | reload 后立即从 GUI 与世界删除对应实例、代理实体与制造槽，不返还材料 |
| D14 | 粒子与音效 | **已确认** | 只使用原版粒子；固定翼翼尖尾迹使用客户端半透明几何。音效使用 IA GPL-3.0 录音并通过客户端未注册 `SoundEvent` + 本地 `sounds.json` 播放。不注册任何 `ParticleType`/`SoundEvent` |
| D15 | Immersive Aircraft 复用原则 | **已确认** | **能搬尽搬、禁止重复造轮子**：物理、mXparser 物理变量动画、相机、碰撞箱、渲染均直接移植复用 IA 26.2，仅解耦自定义实体注册/物品/武器/粒子/网络层 |
| D16 | 载具包形态与分发治理 | **已确认** | **1 包 1 载具 `.zip`**（`packs/*.zip`），仅服主服务端手动投放、禁止玩家 GUI 上传；平台不内置第三方模型；包必声明 `license`/`author`/类型/经验/材料/燃料；客户端缓存仅来自当前服务器；五版本各自独立；zip 安全校验 + 单包隔离 |
| D17 | 统一碰撞箱、高度与相机 | **已确认** | 载具包碰撞箱直接映射到原版代理实体（防原版客户端误放方块卡载具掉血并省算力）；最大飞行高度用绝对 Y 轴；必做相机系统，支持载具包自定义第一人称驾驶位/相机坐标与第三人称相机距离 |