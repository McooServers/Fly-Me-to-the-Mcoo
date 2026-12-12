# Fly Me to the Mcoo — 需求与决策规格

> 状态：**v0.39（2026-12-12）**。本文件是**唯一产品需求与决策（D1–D17）事实源**。
> 开发约束见 `AGENTS.md`；阶段进度与平台化路线见 `PLAN.md`；HiOre 3D 预览契约见 `HIORE_MODEL_PREVIEW.md`；GUI 8 屏映射见 `GUI_DESIGN_MAPPING.md`；HiOre 扩展需求见 `HIORE_GUI_EXTENSION_REQUIREMENTS.md`；Phase 0 历史调研归档见 `docs/archive/FEASIBILITY.md`。
> 后续平台化详细规格：`VEHICLE_PACK_SPEC.md`（载具包与 IA 移植对照）。
> 术语：载具包（Vehicle Pack）、载具定义（Vehicle Definition）、载具实例（Vehicle Instance）、代理实体（Proxy Entity）、未装客户端（Vanilla Client）。

---

## 1. 项目定位与范围划分

Fly Me to the Mcoo 是面向 Minecraft Java Edition **26.2**（Fabric）的**通用载具平台（载具包驱动）**——类似 YSM / 车万女仆的平台化思路，以最大通用性设计，**平台本体不内置第三方模型**。技术实现遵循**能搬尽搬 Immersive Aircraft、不重复造轮子**原则（物理、物理变量动画、相机、碰撞箱、渲染均直接移植复用 IA 26.2 成熟代码，仅解耦其自定义物品、合成表、武器、自定义粒子与自定义实体注册），改为：

- **服务端权威**：物理、研发、制造、维修、燃料、召唤与收纳全部由服务端裁决；
- **原版客户端兼容**：服务端不注册任何同步 registry 条目，通过原版代理实体（映射载具包统一碰撞箱）向未装 mod 客户端呈现载具；
- **纯客户端 HiOre GUI**：所有管理与交互在客户端界面完成，不依赖原版容器；
- **1 包 1 载具 `.zip` 与热加载分发**：仅服主在服务端手动投放载具包（禁止玩家 GUI 上传），服务端为唯一事实源，客户端缓存仅来自当前服务器，按 SHA-256 差量同步，`/flymetothemcoo reload` 动态增删改载具。

### 1.1 两阶段范围边界

| 阶段 | 范围定位 | 明确不做 |
| :--- | :--- | :--- |
| **前期技术验证（PoC，即将收尾）** | 以内置 `bamboo_hopper` / `biplane` 验证核心技术链路（零 registry 污染、代理实体与统一碰撞箱映射、26.2 `.bbmodel` 世界/PIP 渲染、IA 物理/动画/相机移植、磁盘 zip 资产差量与热加载、双端打包隔离） | 不在原型代码上过度打磨所有业务细节（如完整 OP 管理命令、精细防刷限频等，留待平台期按新架构统一实现） |
| **平台化正式一期** | **1 包 1 载具 `.zip`**（`packs/*.zip`）加载与第三方命名空间（详规待 `VEHICLE_PACK_SPEC.md` 落档）、通用代理多模型动态渲染与统一碰撞箱、完整 IA 物理/动画/相机移植、含外置纹理的真差量分发、8 屏机库 GUI（含维护/解锁/统计/收藏弹窗与 HiOre 全局 Mod 切换器）与独立示例载具包 | 平台本体不内置第三方模型；不做玩家 GUI 上传载具包、主动销毁载具（D9 修订）、武器、物品/合成表、多人乘客位、共享/转让/交易、需注册同步 registry 的自定义粒子/音效、跨服携带（D12 已作废）、多 MC 版本单包兼容、地面载具完整操控（预留类型与解析器入口） |

---

## 2. 部署形态与角色

| 形态 | 服务端 | 客户端 | 预期行为 |
| :--- | :--- | :--- | :--- |
| A 完整 | 装 mod | 装 mod | 全部功能、自定义 `.bbmodel` 渲染、HiOre GUI、HUD |
| B 原版客户端（硬需求） | 装 mod | 未装 | 正常进服与原版游玩；仅观察代理实体与红/黄发光；**不能打开 GUI、驾驶、召唤或乘坐** |
| C 客户端独装 | 未装 | 装 mod | 安全降级：不崩溃、不显示载具入口、不发送载具 payload |
| D 单人 / 局域网 | 装 mod | 装 mod | 同 A，集成服务器路径可用 |

- **驾驶员（Owner / Pilot）**：研发、制造、维修、加注、召唤、收纳、驾驶、收藏与配置本人载具。
- **其他玩家（Observer）**：仅观看，不可乘坐、共享、转让或交互（D9）。
- **管理员 / 服主（OP / Admin）**：投放载具包、执行 `reload`/管理命令、查看诊断与配置策略。

---

## 3. 功能需求

### FR-01 载具包（1 包 1 载具 `.zip`）、目录与热加载

- 服务端资产统一存放在 `config/flymetothemcoo/packs/`，采用 **1 包 1 载具 `.zip`**（`packs/*.zip`，内含 `manifest`、`vehicle.json`、模型、动画与纹理，详规见 `VEHICLE_PACK_SPEC.md`）。**正式版仅加载 `.zip` 载具包**；PoC 过渡期的 `vehicles/<id>/vehicle.json` 目录不再加载，检测到非空旧目录时仅记录一次性迁移警告，允许零包启动并由 GUI 显示空态引导。
- **仅允许服主在服务端手动投放载具包，禁止玩家在 GUI 中上传**（D16）；平台本体不内置第三方模型；客户端本地 `cache/` 仅缓存当前服务器下发的资产，不是事实源（D11）。
- **配置注释与协作友好**：`vehicle.json` 支持 **JSONC**（解析前通过自写状态机剥离 `//` 与 `/* */` 注释，字符串字面量内不动，不引入额外第三方依赖）；平台配套提供逐字段中文注释的 `vehicle.example.jsonc` 模板、`schema/vehicle.schema.json` 与 `VEHICLE_PACK_SPEC.md` 字段字典，便于协助者批量制作载具包。
- 载具包**必须显式声明**：`license`、`author`、载具类型（`AIR`/`GROUND`，直接决定使用哪套解析器与代理类型）、解锁经验、制造材料、维修材料、燃料（材料与燃料均支持单种或多种物品，但不可缺省）；其余所有差异项（模型、动画、速度、能耗、血量、绝对 Y 最大飞行高度、物理参数、各速度最大俯仰角、第一人称驾驶位/相机坐标、第三人称相机距离、碰撞箱等）沿用 IA `VehicleData` 骨架并在载具包内配置（v1 保留 IA 武器/库存/升级字段兼容但不启用）。可选 `limits.allowed_dimensions` 声明可召唤维度（缺省仅 `minecraft:overworld`，支持单或多个维度及友好简称，详规见 `VEHICLE_PACK_SPEC.md` §4.7.5）。
- `/flymetothemcoo reload` 重新扫描加载：**采用单包错误隔离 + 单包内部原子切换**（校验 zip 大小/面数/纹理尺寸/路径穿越与 schema 通过后再切换快照；单包失败保留该包旧快照或跳过，不影响其他正常载具）。
- **删除载具包/定义并 reload 后，立即从 GUI 与世界清理对应实例、代理实体与制造槽，不返还材料**（D13）；正在驾驶的玩家先安全下机。
- reload 后服务端向在线客户端同步新 `Manifest` 与变更资产，客户端无须重启即可刷新渲染与 GUI。

### FR-02 载具实例、归属、便捷开关与统计

- 研发解锁**载具类型**；制造产生**载具实例**（含实例 UUID、定义 ID、所有者 UUID、血量、燃料、维度/位置、状态、最后使用时间、**按实例保存的便捷开关**与**累计统计数据**）。
- 实例仅所有者本人可用，不可共享、乘坐或转让；**主动销毁功能已弃用**（D9 修订）。
- 每类型拥有上限由 `max_owned` 配置（默认 1）；**每名玩家同时仅允许 1 个 ACTIVE 载具**（D8）。
- **按实例便捷开关**保留加力模式（消耗与加速倍数由包声明）、低燃料警报和低耐久警报。普通飞控默认参与采样，启停归附属管理，机库不再提供「模拟飞行」开关。旧存档和 v4 的对应字段仅用于兼容旧客户端。飞行附属接口见 FR-08。

- **实例统计与玩家收藏**：实例持久化累计行驶里程、累计消耗燃料、累计维修材料、加注次数、召唤次数、维修次数（供 `统计信息弹窗` 展示）；玩家档案持久化收藏的载具列表（供 `收藏载具弹窗` 展示）。
- **载具执行器与状态**：载具包可声明舱门（≤ 4）、灯光与可收放起落架；舱门通过准星射线交互（`reach` 1–8 格），灯光/起落架默认快捷键 `L`/`G`。所有动作经 `ActuatorActionPayload` 由服务端裁决，状态按实例持久化 `actuatorFlags`（门/灯光/起落架），客户端仅做视觉插值。

### FR-03 研发（经验解锁）

- 在 `载具解锁弹窗` 展示解锁所需经验等级（`research.levels`，0 表示无需经验）；点击“扣除 X 等级解锁载具”后服务端原子扣除经验并**立即解锁**。
- **无 CD、无队列、无离线等待；不可取消、不返还经验**（D7 修订）。研发只耗经验，材料属于制造阶段。

### FR-04 制造（背包齐备检测 + 一键提交）

- 研发解锁后，在 `载具解锁弹窗` 展示所需制造材料预览格，实时检测玩家背包：单格材料不足时右下角所需数量显**红色**（`#FF2929`），充足时变**绿色**。
- **仅当所有所需材料在背包中全部充足时**，才启用“提交材料”按钮；点击后由服务端复核并**一次性原子扣除全部制造材料**并记录已提交状态，随后启用“制造载具”按钮；点击后**立即生成实例**进入 `STORED`。
- **无 CD、无队列、无等待；不可取消、不返还**（D7 修订）；定义删除时同步清理未完成状态（D13）。

### FR-05 维修与加注燃料（维护弹窗）

- 维修与加注燃料统一收拢在 `载具维护弹窗`（`640×360`），展示剩余耐久/燃料条、所需维修材料预览格与所需燃料预览格。
- 与 FR-04 一致，预览格实时检测背包并按红/绿显示所需数量；**仅当本次所需全部材料在背包中充足时**才启用“修复载具”或“加注燃料”按钮；点击后服务端一次性原子扣除单次所需全部材料并**立即修复/加注**（默认单次修复与加注所需数量均为 1，默认燃料为煤炭或木炭，但物品种类与数量均允许载具包自定义）。**每 1 个有效燃料物品默认为 +1 燃料**（`fuel_value` 可覆盖）；燃料容量与每 1 单位燃料可飞行距离（`fuel_system.capacity` / `fuel_system.blocks_per_fuel`）均由载具包配置。
- **按住连发加注**：单击维持原有“一次 +1 燃料”行为；按住 `加注燃料` 超过 `0.4 s` 后每 `2` tick 发送一次加注请求（10 次/秒），持续消耗背包燃料直至加满或燃料耗尽。服务端为 `ACTION_REFUEL` 使用专用令牌桶（15 burst / 12 次每秒），其余 GUI 请求保持 8 burst / 5 次每秒，`requestId` 重放窗口对所有动作共享。
- 耐久归零**不摧毁载具**，降为最低耐久并失去动力（滑行停稳，必须维修恢复，D6）；**主动销毁功能已弃用**（D9 修订）。
- **低燃料 / 低耐久屏幕告警与原版音符盒音效**：阈值触发时在屏幕顶部居中渲染脉冲告警横幅——低燃料为琥珀黄、低耐久为赤红，均带实时剩余百分比；两类同时触发时垂直堆叠。客户端告警音统一采用两个区分清晰的原版音符盒音效（低燃料 `NOTE_BLOCK_BELL` 音高 `1.0`、低耐久 `NOTE_BLOCK_PLING` 音高 `0.85`，独立触发，不再播放载具包刺耳 `sputter` 杂音）。横幅与音效由实例级「低燃料警报」/「低耐久警报」与客户端告警音开关控制，**关闭角落数值 HUD 时横幅仍显示**；角落 HUD 开启时对应行同步脉冲高亮。

### FR-06 召唤与收纳

- 召唤校验维度、距离、空间与地面条件；**载具包 `limits.allowed_dimensions` 未包含当前维度时服务端拒绝并返回 `DIMENSION_NOT_ALLOWED`**（缺省仅主世界）；**空中默认拒绝召唤**；**无召唤冷却**（D8）；召唤生成时自动将机头朝向对齐玩家当前水平视线方向（`wrapDegrees(player.getYRot())`）。
- 每名玩家同时仅 1 个 ACTIVE：召唤新载具时自动安全收纳该玩家**全部**旧 ACTIVE/ACTIVE_DISABLED 实例，并清理其名下的跨维度残留代理（D8）；同一实例严禁存在多个代理实体。
- 收纳先让驾驶员安全下机，再移除**所有维度**中该实例的**全部**代理实体（含重复/僵尸代理）并将最新耐久/燃料/位置写回存档。
- **块加载守卫**：扫描自愈只在该实例所在维度的目标区块已加载时才把“找不到代理”的 ACTIVE 实例判定为 STORED；区块未加载期间保持 ACTIVE，避免服务器启动早期误把已存在载具收纳。任何状态下为 STORED/DESTROYED 的实例，其残留代理一经发现立即按 `REASON_STORE` 清除且绝不重新挂载。

### FR-07 HiOre 8 屏 GUI 架构与自适应布局

全部交互由 HiOre 客户端界面承载（不打开原版容器），完整坐标与组件映射见 `GUI_DESIGN_MAPPING.md`，所需 HiOre 扩展能力见 `HIORE_GUI_EXTENSION_REQUIREMENTS.md`：

1. **主面板共用顶栏与标签栏（基准画布 `1600×900`）**：
   - 顶栏（高 `40px`）：最左 `☰` 展开按钮对接 **HiOre 跨 Mod 全局 GUI 切换器**（MASA 风格，玩家仅需绑定一个 HiOre 快捷键即可在所有 HiOre 前端 mod 间切换），标题 `Fly Me to the Mcoo!`，最右关闭按钮 `×`。
   - 标签栏（高 `40px`）：固定三个标签（各 `180×40`，左图标 + 文本 + 底部 `3px` 绿高亮条）——**`仓库`、`设置`、`关于`**。
2. **仓库页（`1600×900`）**：
   - 左侧 `1099×795` 无边框 3D 预览区（`OreModelPreview.setChromeVisible(false)`），右侧竖排功能图标按钮：**全部载具**、**数据统计**、**收藏列表**、刻意拉大间距以突出的**工具（维护）**，以及右下角**收藏 `☆`**。预览的旋翼和螺旋桨按模型动画连续转动，预览视角可保持固定。
   - 右侧 `410×787` 管理区：载具名称、简介与性能预览、剩余耐久/剩余燃料进度条（`OreProgressBar`）、按实例保存的便捷开关区（`OreToggle`：`加力模式`、`低燃料警报`、`低耐久警报`），底部 `召唤载具`（绿 `PRIMARY`）与 `收纳载具`（红 `DANGER`）。
3. **5 个模态弹窗（支持多层叠加）**：
   - `全部载具弹窗`（`1280×720`）与 `收藏载具弹窗`（`1280×720`）：5 列载具卡片滚动网格（未解锁带锁图标 🔒），弹窗底部提供搜索框与 `AIR`/`GROUND` 过滤；
   - `载具解锁弹窗`（`640×360`）：名称/简介、所需材料预览格（背包不足红字/充足绿字）、`扣除 X 等级解锁载具`（`SECONDARY`）、`提交材料` + `制造载具`（`PRIMARY`）；
   - `载具维护弹窗`（`640×360`）：耐久/燃料条、维修材料与燃料预览格（背包红/绿校验）、`修复载具` + `加注燃料`（`PRIMARY`）；
   - `统计信息弹窗`（`640×360`）：单载具累计行驶里程、消耗燃料、维修材料及加注/召唤/维修次数（后续结合数据补图表排版）。
4. **设置页（`1600×900`）与关于页（`1600×900`）**：设置页采用三栏分隔布局（左栏显示/体验/反馈开关分组；中栏 `操作` 含鼠标控制与三个滑块、`按键绑定` 2×5 网格与 `恢复默认按键`；右栏模型分组含 `同步服务端模型` 按钮）；关于页展示项目简介、开源协议与作者署名。
   - 设置页真实接入并持久化客户端偏好至 `config/flymetothemcoo/client.json`：HUD 开关与四角、低燃料/低耐久告警音、第一人称载具模型显隐、载具视角姿态同步（`cameraAttitudeSync`，默认开启）及「摄像机高级设置」弹窗（三轴自由视角总开关、第一/第三人称姿态跟随、Yaw/Pitch/Roll 分轴开关、第三人称 FA Roll 同步与 `K` 快捷键）、鼠标控制模式默认关闭且可在设置页开启、灵敏度倍率、第三人称距离倍率、LOD 距离倍率、预览自动旋转、操作反馈与上次选择的载具定义 ID；损坏时回退默认值。
   - **双向键位**：`俯冲/前进`、`拉升/后退`、`左转`、`右转`、`加油门`、`收油门/刹车`、`脱离载具`、`自由视角`、`鼠标控制开关`、`打开载具机库` 共 10 个 `KeyMapping` 同时出现在原版“选项 → 控制”和设置页 `OreKeybind` 中，两处编辑同一对象并立即写入 `options.txt`。捕获按键时 `ESC` 仅取消捕获、不关闭机库。默认键位 `W/S/A/D/Space/Left Shift/R/Left Alt/M/V`。
   - **选择记忆**：关闭机库或重启客户端后优先恢复上次查看/召唤的载具定义（`client.json` 持久化）；同一定义保留本会话上次实例，若不可用则回退到 ACTIVE 实例、最近使用实例，最后才回退到列表首项。
   - 服务端 `GuiStatePayload` 返回时当前机库界面**原地刷新**，不得重建整屏或关闭已打开弹窗；列表弹窗采用固定 `5×2` 分页与右侧滚动指示，避免 PIP 模型不随 `OreScrollPane` 变换而错位。
   - `DefView` 展示字段包含本地化简介、最大速度、最大绝对高度、载具耐久、拥有上限与是否支持加力；`description_key` 优先于原文描述，由客户端 `ClientPackLangOverlay` 解析。

约束与布局模型：
- 不打开原版容器 GUI；沿用 HiOre 视觉 Token；跨仓 3D 预览契约见 `HIORE_MODEL_PREVIEW.md`。
- **自适应布局模型**：采用 **“设计基准坐标系（`1600×900` / `1280×720` / `640×360`）+ 外层等比自适应（Fit-Scale 居中）+ 内层弹性约束 / 滚动”**，确保任意窗口分辨率、GUI Scale 与竖屏下 1:1 不重叠；具体 HiOre 扩展原语需求见 `HIORE_GUI_EXTENSION_REQUIREMENTS.md`。

### FR-08 操控、物理、动画、相机、燃料与 HUD

- **能搬尽搬 Immersive Aircraft（D15）**：**整体废弃 PoC 自造的 `VehicleMotion` / `VehicleProfile`**，以侧挂控制器（`VehicleSimulation`）直接移植复用 IA 26.2 成熟实现——物理（`AircraftEntity` / `EngineVehicle` / `VehicleStat`）、动画（`BBAnimationVariables` + mXparser 物理变量表达式，还原不同速度/工况动画而非硬编码切段）、相机与操控（**`MouseFlight` 鼠标转向飞行 + 自由视角**、`VehicleCameraTransform`、`CameraMixin`），避免重复造轮子。
- 服务端权威模拟，单驾驶员（D3）。客户端每 tick 至多发一帧输入（≤ 20 Hz），两种通道共享序号、限频和超时。
- **飞行附属 API 1.2** 保留 1.0 和 1.1 的公开签名与两条控制通道。服务端权威，已握手、本地驾驶、包允许的 AIR 载具依次尝试自主 Provider、普通 Provider、原生输入。仅首个有效提交者控制当前 tick，失效时释放临时镜头。附属应在不接管时返回 `false`。
- **鼠标拖动转向**：拖动时视线持续引导载具。停手后十字准星与飞行框轻柔起步，随无操作时间增加逐渐增强靠拢力度，转向随之收住。再次拖动立即接管并重置回中力度，自由视角期间保持原视线控制。详见 `VEHICLE_PACK_SPEC.md` §4.6。
- **驾驶状态和数值面板** 与飞控开关无关。只向本地驾驶员提供绑定实例与服务端 tick 的 `VehicleStatus`，同姿态回放时钟采样。仅允许会话内隐藏 HUD 数值面板，保留警报、声音、MouseFlight 和玩家设置。`VehicleFlightParams` 补充包线，固定翼可声明只读失速告警参考值。未知值不推测。详见 `VEHICLE_PACK_SPEC.md` §9.2。
- **高级输入与镜头** 按双方协商选择独立轴输入。空中固定翼与直升机可启用机身轴连续旋转，直升机另支持独立横移。赢得输入仲裁的附属可调整第三人称位置、视线俯仰与机身俯仰锁定。第三人称位置遵守镜头碰撞，释放覆盖后恢复玩家偏好。通道、能力门控与降级契约见 `VEHICLE_PACK_SPEC.md` §9.2。
- **客户端键位与下车**：统一分类 `key.category.flymetothemcoo.controls`，默认 `W/S/A/D` 俯冲/拉升/左转/右转、`Space` 加油门、左 `Shift` 收油门/刹车、`R` 脱离载具、`M` 切换鼠标控制、左 `Alt` 自由视角、`V` 打开机库、`L` 切换灯光、`G` 收起/放下起落架、`K` 切换三轴自由视角；全部可在原版控制页或设置页/弹窗重绑；MouseFlight 默认关闭。`R` 在地面单击下车，空中需二次确认；仅对装 mod 客户端屏蔽原版 `Shift` 下车，并将上车/空中/地面脱离提示动态替换为当前自定义脱离键（`按 [键] 脱离载具`），纯原版客户端保持原版行为。
- **燃料系统**：载具包必须显式声明燃料配置（支持单种或多种物品，默认沿用 26.2 原版熔炉燃料 `FuelValues` 校验有效燃料），容量与 `fuel_system.blocks_per_fuel`（每 1 燃料可飞行格数）由载具包配置；动力飞行时按实际移动距离消耗燃料，加注每 1 个燃料物品 +1（`fuel_value` 可覆盖），在 GUI 中加注（D4）。
- 燃料耗尽或血量归零时失去动力：飞行载具滑行降落且无法起飞，地面载具滑行停稳。
- 固定翼载具包可独立配置 `physics.takeoff_roll_distance` 与 `physics.landing_brake_distance`，由服务端在干燥跑道上解算标称起飞滑跑与落地全刹距离。按机型体量设定距离，轻型飞机短于大型喷气机。字段与测量条件见 `VEHICLE_PACK_SPEC.md` §4.5.12。
- **物理与高度限制**：载具包驱动全量 IA 物理参数（含加速度、能耗、各速度最大俯仰角等，按开发逐步梳理裁剪冗余字段）；`flight_profile` 支持 `AIRPLANE`/`ROTORCRAFT`/`AIRSHIP`/`QUADCOPTER`/`HELICOPTER`，直升机由 `HELICOPTER` 专用剖面驱动。普通操控支持基于余速的反倾制动、阻尼回正、低速侧移与独立升降速度；普通俯仰和侧倾在按键、反打与松键时共享角速度和角加速度限制。松杆时由二阶参考平滑建立反倾制动并收平，包参数见 `VEHICLE_PACK_SPEC.md` §4.5.11，`physics.engine_reaction_speed`（0–1000）可调引擎响应；全部 `AIR` 剖面受平台级 **`55.0 m/s`** 极速硬上限与推力渐近收敛保护，防止超速导致服务端区块加载滞后拉回；**最大飞行高度直接采用绝对 Y 轴高度定义**（D17）。受管代理下机仅从机身左右外侧底部（`[-2.0, +0.5]` 垂直窗口）平稳放人并清零向上残留速度，禁止原版 `HappyGhast` 将乘客弹至机顶旋翼高度。
- **自定义相机、三轴自由视角与真实姿态同步（必做，D17）**：移植 IA 相机能力，支持载具包单独声明**第一人称驾驶位/相机坐标**与**第三人称相机距离**；支持客户端可配置的三轴自由视角（总开关 + `K` 快捷键、第一/第三人称与 Yaw/Pitch/Roll 独立开关，第三人称按机体局部坐标偏移并保留方块碰撞检测），且不改动服务端飞行物理；第一人称非 MouseFlight 且开启 `cameraAttitudeSync`（默认开）或第三人称开启 `thirdPersonRollSync`（默认关）时将载具真实 Roll/Pitch 写入 `Camera` 内部旋转与方向向量（使 `Camera.getViewRotationMatrix` 直接反映普通转弯 Banking Roll，免改源码兼容 Flight Assistant 等 HUD 模组），并统一驾驶舱偏移与视锥裁剪避免重复旋转；`VehiclePoseBuffer` 采用跨 ±180° 最短弧 Roll 插值。
- **HUD**：使用 Fabric `HudElementRegistry`，固定自上而下五行显示**速度、燃料、耐久、油门、高度**（标签/数值/单位三列按字体实测紧凑列宽左对齐，数值位数变化不跳变），四角任选且可关闭（D10）。
- **按速度的方块碰撞伤害**：载具包通过 `limits.collision_safe_speed`（格/秒，默认 `5.0`）与 `limits.collision_damage_scale`（默认 `3.0`）配置安全速度与伤害系数；撞击速度不超过安全速度时 **0 伤害**，超过后按 `excess × scale × (1 + excess × 0.08)` 超线性扣除耐久，`0.5 s` 冷却避免贴墙摩擦连续判定。碰撞反馈只使用原版音效与 `ParticleTypes.CRIT`，数值完全由包驱动、代码不得硬编码具体载具。
- **粒子**：只使用原版粒子，不注册自定义 `ParticleType`（D14）。
- **包配置尾迹**：`trails` 由载具包声明本地发射点（`x/y/z`）、最低速度 `min_speed`、间隔 `interval`、寿命 `lifetime` 与散布 `spread`；AIR 用于翼尖、GROUND 用于车轮，只生成原版 `ParticleTypes.FIREWORK`，兼容 IA `length`/`size`/`rotate`/`gray` 字段。
- **引擎音效（IA 套件 + 包内动态 OGG，客户端本地）**：移植 Immersive Aircraft 的 GPL-3.0 螺旋桨/引擎录音（`propeller*`、`woosh`、`warship`、`engine_start*`），按 `enginePower`/`engineTarget` 以脉冲方式播放，油门越高脉冲越密、音量/音高越强，加力提升；载具包可用可选 `sound` 块选择 `engine`/`engine_start` 预设、`volume`（0–2）与 `pitch`（0.25–2），并可用 `sound.loop_profile` + `sound.assets` 声明多 RPM 层、内外/远近分层的动态 OGG 循环（`sounds/**/*.ogg`，单文件 ≤1 MiB、单包 ≤8 MiB，客户端按 SHA-256 流式加载），缺省按 `flight_profile` 选取。**客户端只使用未注册的 `SoundEvent.createVariableRangeEvent` + 本地 `sounds.json` / 动态音频流，绝不注册 `SoundEvent`**；未装客户端保持静音。
- **上下车鞍具音**：管理代理的 Happy Ghast 原版挽具上下车音被抑制，改装客户端播放原版马鞍音（上车 `1.0`、下车 `0.85` 音高）。
- **真实服务器位置平滑（FR-09 客户端侧）**：`ProxyTelemetryPayload` 携带服务端权威 `(x,y,z)` 与单调 `serverTick`；客户端以 `serverTick` 驱动 `VehiclePoseBuffer` 快照回放缓冲（目标延迟 `3.0` tick、进度死区 `0.5–5.5` tick），并以 MC 26.2 `xo`/`xOld` 双字段锁步写入代理实体，消除 10 Hz 到达抖动导致的转向停顿/突进。在此基础上以每 tick 恒定速度步进并按 20% 折叠预测误差（误差 > 6 格视为传送直接吸附），拦截原版 6.67 Hz 追踪插值并以 20 Hz 写入代理实体，驾驶员与旁观者均无节拍性快慢抖动；服务端不再覆盖骑手 `yRot`，客户端只在载具转向时每 tick 至多应用一次 `deltaYaw` 并移除 ±105° 相机硬钳制。
- **持续加注日志防刷屏**：按住连发 `ACTION_REFUEL` 时，客户端与服务端的每次加注日志均降级为 `DEBUG`；拒绝、状态切换与异常等关键事件仍保留 `INFO`/`WARN` 结构化日志。

### FR-09 跨客户端可见性、代理实体与统一碰撞箱

- 代理实体：AIR 为幼年 `minecraft:happy_ghast` + 红色发光；GROUND 为 `minecraft:minecart` + 黄色发光（D3）。
- 代理实体必须无 AI、无重力、静音、无敌、持久化、`noPhysics`，仅承载 1 名驾驶员且拦截非 owner 及原版骑乘/喂养/拴绳/繁殖交互。
- **非 owner 交互提示本地化**：拦截右键他人载具时，服务端返回 `Component.translatableWithFallback` 提示；装 Mod 客户端按 `zh_cn`/`en_us` 本地化，纯原版客户端无对应翻译键时回退中文可读文本，不出现原始键名或英文硬编码。
- **统一碰撞箱（D17）**：识别载具包声明的碰撞箱（复用 IA `BoundingBoxDescriptor`）并通过 Mixin 直接覆写/映射到原版代理实体的 `dimensions`/`AABB`（统一 `HappyGhast` 与 `Minecart` 控制器接口），减少服务端额外碰撞计算，并需结合原版同步机制（如 `LivingEntity` 的 `scale` 属性等）实测对齐未装客户端视角碰撞表现，防止误放方块将载具卡入方块掉血。无 mod 客户端看到“原版代理实体 + 映射后的统一碰撞箱”。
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
- 玩家入口：可配置客户端快捷键 + `/fmtm garage` 客户端命令；所有非 owner 越权请求一律拒绝。
- **客户端命令根独立为 `/fmtm`**（`garage` / `mouseflight` / `hud`），不得复用服务端 `/flymetothemcoo` 根，避免 Fabric 客户端命令在本地遮蔽 `reload`/`list`/`give`/`remove`/`summon`/`store`；`/flymetothemcoo` 仅保留服务端管理命令。
- **管理员试飞**：客户端 `/fmtm unlockall` 和 `/fmtm restore` 转发同名 `/flymetothemcoo` 服务端命令。服务端要求 OP level 2 和玩家身份。前者解锁当前所有已加载定义，每种缺失的载具发放一台满状态的收纳实例，已有实例不重复发放。后者补满自己正在驾驶或已召唤的载具燃料与耐久。两者均不消耗经验或材料，执行结果记入管理日志。
- 服务端 `give <玩家> <定义ID>` 与 `remove`/`summon`/`store` 的末位 ID 参数接受不加引号的命名空间 ID（如 `example_biplane:biplane`）及成对引号包裹形式。

### FR-13 兼容性与降级

- 原版客户端进服硬兼容；客户端独装连原版服安全降级。
- 启动时检测与 ImmersiveAircraft 共存并给出明确提示；与 Sodium / Iris 兼容（无 raw OpenGL）。
- 协议版本不匹配时拒绝载具功能并提示原因，但允许玩家正常原版游玩。

### FR-14 地面载具预留

- 定义类型、代理实体（矿车 + 黄发光）、状态机与 GUI 过滤器须支持 `GROUND`；完整地面物理操控与地面载具包留待平台扩展阶段实现。

---

## 4. 非功能需求

- **NFR-01 性能与带宽**：服务端 100 实例稳态 < 1 ms/tick；客户端模型/纹理按哈希缓存不每帧重建且支持 LOD；输入 ≤ 20 Hz、状态/HUD ≤ 10 Hz、资产仅 join/reload 差量分片下发并限速；单载具上限（模型 ≤ 4 MB、纹理 ≤ 2048×2048、面数 ≤ 3000）。
- **NFR-02 安全**：服务端全权裁决；资产路径严格限定在 `config/flymetothemcoo/`（拒 `..`/绝对路径/符号链接逃逸）；JSON 与模型解析设上限；请求限频、距离/归属校验、requestId 去重与销毁 token 防重放。
- **NFR-03 可维护性**：MC/Fabric API 严格隔离在 `adapter-262`；**五版本独立演进**（MC 版本、网络协议版本、定义 schema 版本、载具包格式版本、模型格式版本）；纯 Java 核心具备单测覆盖。
- **NFR-04 可观测性**：关键生命周期、reload、拒绝原因与缓存命中均记结构化日志；单项失败不崩整服/整帧。
- **NFR-05 许可与合规**：本项目 **GPL-3.0-only**（含 LICENSE/NOTICE/完整源码/ImmersiveAircraft 署名）；HiOre 为 **LGPL-3.0-only**、独立客户端依赖，打包方式与 `NOTICE` 保持一致；平台化后须在 `VEHICLE_PACK_SPEC.md` 明确第三方纯数据/模型载具包的许可边界；发布产物须通过自动化 `verifyReleaseJar` 审计（零内置第三方模型/纹理、零 `dev.hiore` 类与嵌套 jar、许可与 `recommends.hiore` 强校验）。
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
- 采用 **1 包 1 载具 `.zip`**（`packs/*.zip`），解除 `id` 命名空间固定 `flymetothemcoo` 的限制，改为 `<pack_id>:<vehicle_id>`；
- **沿用 IA `VehicleData` 字段骨架**（`properties`/`passengerPositions`/`boundingBoxes`/`trails`，v1 保留 `inventorySlots`/`weaponMounts` 等字段兼容但不启用），同时叠加平台扩展字段，并复刻 `VehicleData` 的 `FriendlyByteBuf` 编解码范式用于服务端分发；
- **支持 JSONC 中文注释**（加载前剥离 `//` 与 `/* */`），配套 `vehicle.example.jsonc` 注释模板与 `schema/vehicle.schema.json`；
- 包清单（`manifest.json`）必含 `license`、`author`、包格式版本与载具类型（`AIR`/`GROUND`，决定解析器）；
- 必含解锁经验、制造材料、维修材料与燃料声明（支持单种或多种物品，支持物品 ID 与 `#tag`）；
- 新增**绝对 Y 最大飞行高度**、**第一人称驾驶位/相机坐标**、**第三人称相机距离**、统一碰撞箱定义与外置多纹理/物理变量动画配置。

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
- **安全与反馈**：新增服务端请求限频、requestId 去重、实例快捷开关同步、手动“同步服务端模型”触发与结构化错误码（原 `DestroyConfirm` 随 D9 弃用销毁而移除）。

---

## 7. 状态机

- **载具实例**：`STORED → SUMMONING → ACTIVE → STORING → STORED`；异常分支：`ACTIVE → ACTIVE_DISABLED`（血量归零或无燃料失控，维修/加注恢复）、`ACTIVE/STORED → REMOVED`（仅当服主删除载具包并 reload 时按 D13 清理，不返还）、`SUMMONING → STORED`、`STORING → ACTIVE`。
- **玩家进度**：研发 `LOCKED → UNLOCKED`（即时扣经验）；制造 `IDLE → MATERIALS_SUBMITTED → OWNED`（背包齐备后一键扣齐全部材料，再点击即时制造入库）；维修/加注（背包齐备后一键扣除单次材料即时生效）。无 CD/队列/返还。

---

## 8. 系统级验收标准

1. **原版兼容**：服务端装 mod，原版 26.2 客户端无 registry 错误正常游玩，仅观察代理实体与发光，无法交互/驾驶。
2. **双端渲染**：装 mod 客户端按载具定义动态渲染对应 `.bbmodel` 与外置纹理，隐藏原版代理实体；Sodium / Iris 兼容且有 LOD。
3. **服务端权威与安全**：伪造状态、越权、路径穿越、超限资产与非法频率均被服务端拒绝并记录。
4. **热加载与差量分发**：新增/修改/删除载具包后 `reload` 单项隔离生效，客户端仅下载缺失/变更资产并刷新 GUI，删除定义立即清理实例与槽位。
5. **持久化**：服务器重启/崩溃/重连后实例（含便捷开关与统计数据）、耐久、燃料、位置、解锁、收藏与制造状态不丢失、不复制。
6. **GUI / HUD / 性能 / 合规**：8 屏 HiOre GUI（含自适应缩放与跨 Mod 切换抽屉）与四角三值 HUD 可用；100 实例服务端耗时、首次/差量带宽有实测数据；双端打包（HiOre 独立前置）与 GPL/LGPL 合规。

---

## 9. 决策记录（唯一权威 D 表）

| ID | 决策项 | 状态 | 结论 |
| :--- | :--- | :--- | :--- |
| D1 | 许可 | **已确认** | **GPL-3.0-only**；复用 IA 模型与控制代码，发布提供 LICENSE / NOTICE / 完整源码 / 署名 |
| D2 | 未装客户端交互 | **已确认** | 仅观察，不打开 GUI、不驾驶、不召唤、不乘坐 |
| D3 | 代理实体与乘员 | **已确认** | 固定单驾驶员；AIR 用幼年快乐恶魂（红发光），GROUND 用矿车（黄发光） |
| D4 | 燃料系统 | **已确认** | 保留；默认煤炭/木炭，1 个有效燃料物品 = +1 燃料（`fuel_value` 可覆盖），容量与 `blocks_per_fuel` 距离消耗由载具包配置，在维护弹窗加注 |
| D5 | HiOre 3D 预览 | **已确认** | 扩展 HiOre 通用控件 `OreModelPreview`（LGPL），模型解析/PIP 留本项目（GPL）；见 `HIORE_MODEL_PREVIEW.md` |
| D6 | 血量归零 | **已确认** | 不摧毁、不掉落；降到最低耐久并失去动力滑行，必须维修恢复 |
| D7 | 研发/制造/维护节奏 | **已修订** | **即时完成，无 CD / 队列 / 离线等待**；研发扣经验；制造与维护自动检测背包（缺料红字/齐备绿字），**全部材料充足才可一键全量扣除**；不可取消、不返还 |
| D8 | 召唤限制 | **已确认** | 无召唤冷却；每玩家同时仅 1 个 ACTIVE，新召唤自动收纳旧载具；空中默认拒绝召唤 |
| D9 | 归属与销毁 | **已修订** | owner-only，不可共享/乘坐/转让；**弃用主动销毁载具功能（取消 10s 倒计时与销毁 token）** |
| D10 | HUD | **已修订** | Fabric `HudElementRegistry`，屏幕四角任选，固定五行显示速度 / 燃料 / 耐久 / 油门 / 高度，三列字体实测紧凑列宽左对齐，可关闭 |
| D11 | 资产位置与分发 | **已确认** | 服务端 `config/flymetothemcoo/` 为唯一事实源，服务端差量分发，客户端只缓存 |
| D12 | 部署形态 | **已作废** | **单一生存服部署，不做跨服（原 Velocity 跨服与 G7 已取消）** |
| D13 | 删除定义处理 | **已确认** | reload 后立即从 GUI 与世界删除对应实例、代理实体与制造槽，不返还材料 |
| D14 | 粒子与音效 | **已确认** | 只使用原版粒子；音效使用 IA GPL-3.0 录音并通过客户端未注册 `SoundEvent` + 本地 `sounds.json` 播放。不注册任何 `ParticleType`/`SoundEvent`；尾迹用 `ParticleTypes.FIREWORK` |
| D15 | Immersive Aircraft 复用原则 | **已确认** | **能搬尽搬、禁止重复造轮子**：物理、mXparser 物理变量动画、相机、碰撞箱、渲染均直接移植复用 IA 26.2，仅解耦自定义实体注册/物品/武器/粒子/网络层 |
| D16 | 载具包形态与分发治理 | **已确认** | **1 包 1 载具 `.zip`**（`packs/*.zip`），仅服主服务端手动投放、禁止玩家 GUI 上传；平台不内置第三方模型；包必声明 `license`/`author`/类型/经验/材料/燃料；客户端缓存仅来自当前服务器；五版本各自独立；zip 安全校验 + 单包隔离 |
| D17 | 统一碰撞箱、高度与相机 | **已确认** | 载具包碰撞箱直接映射到原版代理实体（防原版客户端误放方块卡载具掉血并省算力）；最大飞行高度用绝对 Y 轴；必做相机系统，支持载具包自定义第一人称驾驶位/相机坐标与第三人称相机距离 |

---

## 10. 变更记录

| 日期 | 版本 | 变更摘要 |
| :--- | :--- | :--- |
| 2026-11-30 | 0.1–0.4 | 建立需求基线；冻结 D1–D14 初始决策与 HiOre 3D 预览跨仓契约 |
| 2026-11-30 | 0.5 | 修订 D7：取消全部 CD / 队列 / 离线等待，整合研发与逐项提交制造；确认浏览器式 GUI 与 schema v2 |
| 2026-12-01 | 0.6 | 同步 PoC 阶段协议 v2 与持久化/配置/模型分发能力边界 |
| 2026-12-01 | 0.7 | 作废 D12（改为单一生存服、取消跨服）；明确转型为“通用载具平台（载具包驱动）”长期定位 |
| 2026-12-02 | 0.8 | 明确两阶段范围（PoC 技术验证收尾 → 平台化一期）；修正协议 v2/v3 对照、FR-09 代理同步表述与平台化命名空间演进；统一本文件为唯一需求与 D 表事实源 |
| 2026-12-02 | 0.9 | 补齐平台化核心决策 D15–D17：能搬尽搬 IA 不重造轮子、1 包 1 载具 `.zip`（仅服务端手动投放/不内置第三方模型/`license+author`/五版本独立）、统一代理碰撞箱、绝对 Y 最大高度与自定义第一/第三人称相机 |
| 2026-12-02 | 0.10 | 同步昨晚架构决策细节：配置支持 JSONC 中文注释 + IA `VehicleData` 字段骨架（保留武器/库存/升级兼容）；整体废弃自造物理并引入 `MouseFlight`；明确 PoC 流式 GUI 不可用，正式 GUI 改为即时设计 SVG+@2x PNG 驱动的“基准坐标系+外层等比自适应+内层弹性/滚动”模型（后续落 `GUI_DESIGN_MAPPING.md`） |
| 2026-12-09 | 0.11 | 对齐 8 屏即时设计稿与最新决策：修订 D9 弃用主动销毁；修订 D7 为背包红/绿全量检测一键扣料；新增统计弹窗与实例统计字段、玩家收藏列表、按实例便捷开关（含加力倍速与 Mcoo-Flight-Simulator 软兼容）；确立 HiOre 跨 Mod 全局 GUI 切换器（MASA 风格）并落档 `GUI_DESIGN_MAPPING.md` 与 `HIORE_GUI_EXTENSION_REQUIREMENTS.md` |
| 2026-12-10 | 0.12 | Phase 4B 实施收口：HiOre `26.52.60+26.2`、8 屏 GUI 1:1、二层弹窗、跨 Mod 切换抽屉、客户端本地设置（HUD/告警/第一人称模型/MouseFlight/第三人称距离/LOD/预览旋转/反馈）、`DefView` 展示/性能字段、原地状态刷新、列表分页与手动模型同步 |
| 2026-12-10 | 0.13 | Phase 5 发布收口：平台 jar 零内置第三方载具模型/纹理，仅加载 `packs/*.zip`（legacy `vehicles/` 仅迁移警告）；剥离历史开发探针/自动机/demo 入口；新增 100 客户端冷加入公平性压测与 `verifyReleaseJar` 发布审计；四端实机矩阵与 GPL/LGPL 合规核验 |
| 2026-12-10 | 0.14 | Playtest Round 1：多包 `lang/*.json` 按 SHA-256 合并并保留 `name_key` 回退；统一 6 个客户端键位与专属 R 键下车（纯原版 Shift 下车不受影响）、MouseFlight 默认关闭；遥测 2-tick 定速插值与乘客姿态同步；HUD 修订为五指标三列固定宽；设置页去掉分组 A–E 前缀并新增鼠标控制开关 |
| 2026-12-10 | 0.15 | Playtest Round 1/2 与 HiOre `26.53.62+26.2` 接入收口：新增载具包 `limits.allowed_dimensions`（缺省仅主世界）与服务端召唤维度裁决 `DIMENSION_NOT_ALLOWED`；燃料重整为 1 物品 = +1 燃料、`fuel_system.blocks_per_fuel` 按距离消耗、维护弹窗展示真实配置容量 |
| 2026-12-11 | 0.16 | Playtest Round 2：新增选择/召唤记忆与设置页双向键位（10 个 `KeyMapping`、2×5 `OreKeybind`、ESC 取消捕获）；维护弹窗按住连发加注与专用 refuel 令牌桶；HUD 改为字体实测紧凑列宽并将“血量”统一为“耐久”；接入包驱动按速度碰撞伤害（`collision_safe_speed` / `collision_damage_scale`、超线性公式、0.5s 冷却、原版音效粒子）；收纳/召唤跨维度清理全部重复代理、块未加载不误判 STORED、复活僵尸代理一律清除 |
| 2026-12-11 | 0.17 | Playtest Round 3：`ProxyTelemetryPayload` 新增权威 `(x,y,z)` 并以 20 Hz 速度积分 + 30% 误差折叠平滑（拦截原版 6.67 Hz 插值、`setOldPosAndRot` 与客户端重力移动）；服务端不再覆盖骑手 `yRot`、移除 ±105° 相机钳制且每 tick 至多应用一次转向；抑制 Happy Ghast 挽具上下车音并播放原版马鞍音；地面高度改为屋顶安全的向下支撑扫描（heightmap 快路径）；载具包 `trails` 映射原版烟花尾迹（AIR/GROUND、IA `length` 兼容）；新增五层节流原版引擎声 |
| 2026-12-11 | 0.18 | Playtest Round 4：3D 预览改为按模型真实 AABB 中心/包围球自动居中与容器自适应（仓库 520×388、卡片 98×98 共用一套公式，移除卡片右移 hack 与仓库固定 56/1.9 缩放）；`SeatTransform` 共享座位矩阵并让乘客在 `setOldPosAndRot` 恢复上一 tick 座位，消除 20 Hz 相机与载具相对振荡（误差折叠降为 20%）；引擎声改为移植 IA GPL-3.0 音效套件（9 个 `.ogg` + `sounds.json`），载具包可选 `sound` 块（`engine`/`engine_start`/`volume`/`pitch`，缺省按 `flight_profile`），客户端使用未注册 variable-range `SoundEvent`，零同步 registry 污染 |
| 2026-12-11 | 0.19 | Playtest Round 5/6：`ProxyTelemetryPayload` 新增单调 `serverTick` 并驱动客户端 `VehiclePoseBuffer` 回放（3.0 tick 延迟、0.5–5.5 死区），`xo`/`xOld` 双字段锁步消除 20 Hz 撕裂，持续加注日志双端降为 `DEBUG`；新增顶部居中低燃料/低耐久脉冲告警横幅（琥珀黄/赤红、实时百分比、双告警垂直堆叠、受实例开关控制且关闭角落 HUD 仍显示）与角落 HUD 对应行脉冲高亮；右键非 owner 载具改用 `Component.translatableWithFallback`，装 Mod 端双语本地化、纯原版客户端回退中文可读文本 |
| 2026-12-11 | 0.20 | Wave 4：新增载具执行器（舱门/灯光/起落架，`L`/`G` 快捷键、服务端 `actuatorFlags` 持久化）、`HELICOPTER` 飞行物理与 `physics.engine_reaction_speed`、包内动态 OGG 循环音效（`sound.loop_profile` + `sound.assets`，零 `SoundEvent` 注册）；`flight_profile` 扩展至五类、单载具面数上限放宽至 3000、协议升级 v4 |
| 2026-12-11 | 0.21 | Playtest Round 7：新增包驱动 `physics.ground_taxi_speed`（m/s，地面 0 油门精确稳态，未配置回退 `pushSpeed`）；FMM 代理实体服务端追踪与客户端渲染统一放宽至 12 区块（192 格，不影响原版实体）；鼠标模式默认死区降至 0.005 并改为连续线性微调；长矛强制下马对代理骑手拦截；解锁/维护材料单行最多 10 格且超限包拒绝；全部弹窗关闭按钮防点击穿透；设置页改为左列操作+模型、右列 12 键位；7 包名称去括号/涂装并统一加力 ≥2×、续航与滑行数值 |
| 2026-12-11 | 0.22 | 模组开发者 API 构件与第一人称 Camera 真实姿态同步：拆出独立纯 Java GPL-3.0-only `flymetothemcoo-api`（`FlyMeApi` `1.0`、`ProviderMetadata`、ABI 安全的只读 `VehicleAttitude`/`VehicleFlightParams`）；解除 `McooFlightSimCompat` 单一 `elytra_flight_simulator` 硬编码，任意已注册 `FlightSimControlProvider` 均可激活与显示开关；新增 `canSend` 门控 `v4/proxy_flight_params` S2C 同步与本地 `groundY`/`agl`；第一人称非 MouseFlight 启用 `cameraAttitudeSync`（默认开启）时写入 `Camera` 内部旋转与方向向量，支持 Flight Assistant 免改源码读取 Roll 且消除重复旋转 |
| 2026-12-11 | 0.23 | 三轴自由视角与全视角 FA 兼容（纯客户端，不改飞行物理）：新增 `threeAxisFreeCamera` 总开关与 `K` 快捷键、第一/第三人称与 Yaw/Pitch/Roll 分轴开关、第三人称 FA Roll 同步（`thirdPersonRollSync` 默认关）及 `CameraSettingsModal` 弹窗；第三人称启用时按机体局部坐标偏移并执行 `getMaxZoom` 碰撞检测；`VehiclePoseBuffer` 与客户端 Roll 插值改用跨 ±180° 最短弧 |
| 2026-12-12 | 0.24 | 直升机手感增强、55 m/s 平台极速上限、召唤朝向与下机防弹起：`HELICOPTER` 剖面改为速度绑定动态俯仰（24°→45°）与侧摆（最高 48°）并提升松杆水平惯性；全部 `AIR` 剖面增加 `55.0 m/s` 极速硬上限与推力渐近收敛；召唤时自动将机头朝向对齐玩家水平视线；受管代理下机拦截原版顶面下马，改为车身外侧底部平稳落地/侧落并清零向上速度 |
| 2026-12-12 | 0.25 | 上机动态脱离键提示与原版音符盒告警音：通过 `HudOverlayMessageMixin` 拦截受管代理 `mount.onboard` 提示替换为 `按 [自定义键] 脱离载具`，同步修复空中/地面脱离提示改用实际按键名；停用低燃料刺耳 `sputter` 循环音，统一采用原版 `NOTE_BLOCK_BELL`（低燃料）与 `NOTE_BLOCK_PLING`（低耐久）独立触发 |
| 2026-12-12 | 0.26 | 客户端命令根独立与 ID 参数修复：客户端本地命令根由 `flymetothemcoo` 改为 `/fmtm`（`garage`/`mouseflight`/`hud`），避免 Fabric 客户端命令在本地遮蔽服务端 `give`/`list`/`reload`/`summon`/`store`/`remove`；服务端末位 ID 参数改为 greedy string 并在 core `CommandInput` 统一 trim/成对引号剥离，`give` 增加定义 ID 补全 |
| 2026-12-12 | 0.27 | 飞行附属 API 1.1 支持自主激活、独立三轴能力协商及临时 Camera，旧 Provider、普通操纵与原版连接维持兼容 |
| 2026-12-12 | 0.28 | API 1.2 补充驾驶状态、临时隐藏数值面板与飞行包线，取消普通飞控逐实例激活条件 |
| 2026-12-12 | 0.29 | 机库预览独立按帧推进模型动画，旋翼保持连续转动，不受世界 tick 及视角自动旋转设置影响 |
| 2026-12-12 | 0.30 | 普通直升机加入速度反馈、带阻尼的松杆制动与分离的升降速度，校正旋翼垂直分量的航向依赖 |
| 2026-12-12 | 0.31 | 延长普通直升机松杆俯仰和制动收势。管理员新增全部载具解锁与发放、当前载具补满命令 |
| 2026-12-12 | 0.32 | 普通直升机在按键、反打与松键时限制俯仰和侧倾的角速度及其变化。松杆由近临界阻尼参考平滑建立反倾制动并收平。载具包参数与数值见 §4.5.11 |
| 2026-12-12 | 0.33 | 双端协商空中机身轴旋转，固定翼可连续俯仰。直升机通过独立协商的输入通道支持机身轴旋转和左右横移。镜头接管新增第三人称偏移、相对俯仰与机身俯仰锁定。 |
| 2026-12-12 | 0.34 | 鼠标飞行在停止拖动后平滑归中，释放转向输入。再次拖动立即恢复操控。 |
| 2026-12-12 | 0.35 | 鼠标回中从零平滑建立力度，峰值减半，再次操作时重新计时。 |
| 2026-12-12 | 0.36 | 鼠标回中速度上限降至 60°/s，沿用渐增曲线。 |
| 2026-12-12 | 0.37 | 以日蚀普通飞控满舵稳态偏航为参考，鼠标回中速度上限调至 32°/s。 |
| 2026-12-12 | 0.38 | 鼠标回中峰值调至 24°/s，从零到峰值的渐增时间延长至 1 秒。 |
| 2026-12-12 | 0.39 | 固定翼支持包配置起飞滑跑和落地刹车距离，六款固定翼按机型调校。 |
