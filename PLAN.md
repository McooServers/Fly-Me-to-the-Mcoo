# PLAN.md — Fly Me to the Mcoo 进度与路线图

> 维护规则：
> 1. 本文件是**唯一活态进度事实源**，原地覆写；完成项只保留单行摘要，不写流水账。
> 2. 任意时刻仅展开 1 个 Active 阶段；其余阶段保持单行概览。
> 3. 不重复粘贴 D1–D19 决策表与历史调研（见 `REQUIREMENTS.md` §9 与 `docs/archive/FEASIBILITY.md`）。
> 4. 任何验证结论均须附 `docs/evidence/` 可复核证据。

---

## 1. 当前状态

- **日期**：2026-12-19
- **当前版本**：`26.65.133+26.2`（唯一事实源 `gradle.properties`；HiOre 依赖 `26.53.62+26.2`）
- **实机复测修复**：修复 `GroundTelemetrySmoother` 因 `(nextWheelSpin - wheelSpin) / elapsed` 在 TCP 合批/抖动下正反馈发散导致的车轮转速失真与停车后高速空转数秒问题，改为纯服务端包间权威增量 + 同 tick 合批累计 + 静止立即归零 + 断包衰减，新增 4 项回归单测。
- **实机冒烟热修**：修复 `VehicleStoreManager.rotateBackupOnce` 沿用 MC 1.21 扁平 `world/data/...` 路径导致 MC 26.2 实机不生成 `vehicles.dat.bak` 的缺陷，改为 `DimensionType.getStorageFolder(overworld.dimension(), worldRoot).resolve("data/flymetothemcoo/vehicles.dat")` 并补单测与规格路径说明。
- **批次 C2 收官（N-05 & 审计全闭环）**：四大上帝类安全拆分完成——`VehicleRuntime`（1,995→696）、`VehicleRuntimeRegistry`（990→569）、`VehicleNetworking`（1,605→634，保留全 34 record / 28 `v4` 通道零扰动）、`ClientProxyStateRegistry`（1,233→619），12 个内聚包级协作者全部 ≤568 行，零行为/线协议/性能回归；审计登记表 **N-01 ~ N-14 全部 14 项闭环**，见 [健康审计](docs/evidence/health-audit-2026-12-19.md)。
- **批次 C1 收官**：N-08 客户端磁盘缓存 256 MiB 全局配额与旧 `serverKey` 优先 LRU 清理（`ClientCacheQuota` + 8 用例）；N-11 HiOre 文档基线与 `examples/` 说明对齐；N-12 `NOTICE` 补齐 Polaris-Vehicle MIT 音频声明；N-13 删除遗留 PoC 常量、`destroyConfirmSeconds` 死字段与 `DefinitionManager.allPackAssets()`；N-14 微基准墙钟断言隔离至 `./gradlew benchmarkTest`（`@Tag("benchmark")`）并补充 `org.gradle.parallel=false` 原因注释（R-19）；见 [健康审计](docs/evidence/health-audit-2026-12-19.md)。
- **批次 B 收官**：N-06 纯逻辑下沉 `core`（1,166 行）、N-07 `fabric-api 0.153.0+26.2` 45 类/40 成员兼容实证、N-09 运行时/客户端高风险类单测补齐、N-10 `DeferredRenderBuffer` 扁平数组池化与微基准；见 [N07 记录](docs/evidence/N07-fabric-api-floor-check.md)、[N10 记录](docs/evidence/N10-client-render-buffer-opt.md)、[健康审计](docs/evidence/health-audit-2026-12-19.md)。
- **N-01/P1 收官**：三场景 100 实例正式两轮 Avg **0.491 / 0.446**（50/50）、**0.319 / 0.313**（100 AIR）、**0.439 / 0.443 ms/tick**（100 GROUND）全部 <1.0 ms/tick；同步闭环 N-02 SavedData 治理、N-03 规格事实源、N-04 升级护栏，见 [N01 性能复测](docs/evidence/N01-perf-recheck-26.65.128.md)、[健康审计](docs/evidence/health-audit-2026-12-19.md)。
- API 1.7 旋翼总距与遥测加固：地面绝对总距偏航不再丢失、通道边界校验、追踪首帧遥测与 HUD 非有限值防护，见 [旋翼验证](docs/evidence/rotor-collective.md)。
- 普通航天器控制接入起飞、降落确认程序。
- **fix(pr8)**：修复普通航天器入口门控与 `program` 所有权冲突、空中降落确认卡在 1 tick、确认期推进抖动/加力误开、首帧起降程序快照缺失；起降状态机收敛为可单测的 `NativeShipProcedure`（起飞/降落独立计数、虚空无支撑防护、落地无条件复位）。新增 `NativeShipProcedureTest` 9 项用例，见 [航天器验证](docs/evidence/starship-handling.md)。
- 原生角落仪表显示直升机总距、旋翼转速、负载与升降速度。
- 特技直升机总距与旋翼遥测，见 [验证记录](docs/evidence/rotor-collective.md)。
- 航天器镜头为速度和加力保留额外 5 格后拉空间，逐帧插值。
- 自由视角允许鼠标垂向环顾，航天器横滚继续跟随机身。
- 航天器起降动画按渲染帧插值，见 [航天器验证](docs/evidence/starship-handling.md)。
- 航天器停机与空中巡航按接地遥测区分。
- 公开起降程序阶段与进度，见 [载具包规格](VEHICLE_PACK_SPEC.md)。
- 航天器撞墙解除巡航，保持飞行。
- 航天器喷口离地发光，尾焰随纵向油门缩放。
- 主世界按包配置显示翼尖扰流，水滴仅保留推进流光与尾环。
- 原生尾焰与翼尖扰流补齐顶点属性，见 [航天器验证](docs/evidence/starship-handling.md)。
- 航天器喷口默认绘制沿尾焰流动的高光，沿用喷口颜色。
- 航天器彩色喷口支持载具包独立配色、原生尾焰和 API 查询，见 [航天器验证](docs/evidence/starship-handling.md)。
- 支持飞控在擦地时保持机身控制，见 [航天器验证](docs/evidence/starship-handling.md)。
- 特技航天器三轴平移统一沿机身方向，见 [航天器验证](docs/evidence/starship-handling.md)。
- 航天器驾驶仪表显示纵向推进量，见 [航天器测试](docs/evidence/starship-handling.md)。
- 航天器接地制动、按住加力及镜头跟随，见 [航天器测试](docs/evidence/starship-handling.md)。
- 轮式转向与普通驾驶统一采用限速反打过渡与按舵量比例缩放的高速转向，改善入弯响应并消除反打突变；见 [转向惯性](docs/evidence/steering-inertia.md)。
- 地面驾驶入弯和回中响应调校，见 [转向惯性](docs/evidence/steering-inertia.md)。
- **P6-15**：原生轮式转向（40° 前轮角、轴距弧线与高速渐进回中）、地面漂移物理/轮胎预设、API 1.4 固定喷口与 API 1.5 漂移/跟随镜头。见 [P6-15 验收记录](docs/evidence/P6-15-wheel-steering.md)、[漂移验证](docs/evidence/drift.md)、[轮胎验证](docs/evidence/tires.md)、[喷口联调](docs/evidence/engine-nozzles.md)。
- **当前阶段**：**Phase 6 — 地面载具（已完成）**；P6-0 平台模型/动画底座、P6-1 三剖面地面物理与台阶/地形贴合、P6-2 地面驾驶反馈闭环、P6-3 三款地面载具包/schema/示例与版本收口、P6-4 实机 10 项问题修复、P6-5 实机 6 项问题修复、P6-6 实机 4 项问题修复、P6-7 实机 4 项问题修复与弹射/长按轰鸣体验、P6-8 列表平滑滚动与自动转向/双闪、P6-9 列表弹窗裁剪修复与地面燃料定义、P6-10 地面载具客户端 API 1.3、P6-11 无越障车撞墙穿模与 0.5 越障上限修复、P6-12 高速/转向卡方块边缘自动脱困、P6-13 地面夹角倒车转向穿模与入水即损修复、P6-14 吉普 2 格墙越障上限与柔和长行程悬挂、P6-15 原生轮式转向/漂移物理/轮胎预设/API 1.4/1.5 全部完成。
- **现状摘要**：
  - Stage 0、Phase 1–5 已通过单测与实机验收：平台 jar 零内置第三方模型、仅加载 `packs/*.zip`；100 实例压测、四端发布矩阵与 GPL/LGPL 合规审计完成；证据见 [Phase5 发布验证](docs/evidence/Phase5-release-verification.md)。
  - 平台当前支持 `AIRPLANE`/`AIRSHIP`/`ROTORCRAFT`/`QUADCOPTER`/`HELICOPTER`/`SPACESHIP` 飞行剖面与 `GROUND` 三剖面地面物理；载具包驱动模型、动画、物理、相机、碰撞箱、灯光、舱门、起落架与 OGG 循环音效。
  - P6-0 已支持 Blockbench 5.0 顶层 `groups[]` 分离式 outliner、渲染一致的预览包围盒、`model.yaw_offset`/`model.origin_offset`、`animation.name`/`animation.speed`/`loop=once`；新增离线工具 `tools/prepare_ground_bbmodel.py`（干跑证据见 [P6-0 模型底座验证](docs/evidence/P6-0-model-pipeline.md)）。
  - P6-1 已落地 `GroundPhysicsSolver`/`GroundStepResolver`：三剖面 `ground` 配置（STREET/RACE/OFFROAD + 逐字段覆盖）、油门/脚刹/倒车、无 Boost 手刹漂移、方块摩擦/涉水、四轮坡度姿态、动态俯仰/横滚、悬挂、真实重力与台阶跨越；`VehicleRuntime` 完成 4 点轮位采样与休眠快路径。100 实例地面核心基准平均 0.096 ms/tick，证据见 [P6-1 地面物理验证](docs/evidence/P6-1-ground-physics.md)。
  - P6-2 已打通地面驾驶闭环：W/Space 兼容油门、S 停稳自动倒车、Shift 手刹、G 地面喇叭（原版山羊号角 + 8 tick 冷却）、鼠标自由观察；新增 `control_ground`/`horn`/`proxy_ground_telemetry` 三个 v4 通道（全部 `canSend` 门禁，旧客户端零影响）；20 个地面动画变量与 `LightEvaluator`/`VehicleLightRenderer` 骨骼灯锚点；原版轮胎烟/尘土与 m/s+km/h 地面 HUD。证据见 [P6-2 地面反馈验证](docs/evidence/P6-2-ground-feedback.md)。
  - P6-3 已交付 `福特野马65`（STREET）、`福特野马65赛道版`（RACE）、`侏罗纪公园吉普`（OFFROAD）三个真实地面载具包，以及 `examples/vehicle.example.jsonc` 与 `schema/vehicle.schema.json`；端到端真实包加载、BBModel 解析、骨骼灯光锚点、PNG 纹理校验全部通过，见 [P6-3 地面载具包验证](docs/evidence/P6-3-ground-packs-verification.md)。
  - P6-4 已闭环 26.45.88 三车实机试驾 10 项问题：BBMesh 循环顶点排序与逐面外向法线（吉普破面）、方向盘几何轴/符号自动推导、车身怠速弹跳移除、地面引擎点火锁存与矿车滚动兜底音效、三包四档无缝 OGG `loop_profile`、托管代理玩家/创造/爆炸伤害拦截、座位 +0.35/+0.35/+0.75 与吉普挡风玻璃透明化、0.5/1.0 格台阶权威 step-up 与 40 tick 仿真，见 [P6-4 地面实机修复](docs/evidence/P6-4-ground-bugfix-batch10.md)。
  - P6-5 已闭环 26.45.89 三车实机试驾 6 项问题：清除 26.2 矿车 `passengerOffset` 双重插值（轮胎统一下陷 0.10–0.18 格）、按真实灯罩几何重写三包大灯/尾灯锚点（mustang2/mustang 骨骼局部坐标）、方向盘双层骨骼平转（倾角父骨 + 局部盘面法线子骨）、三车放大到 1.06/1.95 并重算座位/碰撞箱/轮组/相机、地面小落差 0 伤害与半砖连续阶梯精确支撑/OVERLAPPING step-up、重写 V8/赛道/直六引擎声浪并新增包配置 `Space` 轰油门 OGG，见 [P6-5 地面实机修复](docs/evidence/P6-5-ground-bugfix-batch11.md)。
  - P6-6 已闭环 26.45.90 三车实机复测 4 项问题：Polaris-Vehicle MIT 真实录音替换全部合成引擎/rev/start OGG（无放炮噪声）、`GroundMoveResolver` 高速子步进（28/21/36 m/s 冲半砖/整格/连续阶梯 0 伤害且不跌速，真实墙体仍扣血）、两款野马尾灯/刹车灯/倒车灯重锚到三条灯组与吉普倒车灯移至刹车灯正下方、赛道版前铲上移 0.07 模型格使渲染净空 69.4 mm，见 [P6-6 地面实机修复](docs/evidence/P6-6-ground-bugfix-batch12.md)。
  - P6-7 已闭环 26.45.92 三车实机复测 4 项问题：PCA 盘面法向的双层方向盘（吉普 y 轴 +90°、野马 z 轴 -90°，全转角法向固定）、吉普刹车/尾灯与倒车灯上下对调、服务端权威 `W/Space + Shift` 弹射起步（STREET/RACE/OFFROAD 极速比 0.38/0.48/0.30，提前松油门/离地/断油/下车安全取消）、Space 或 W+Shift 长按无缝动态轰鸣（0.62 s 最短拉转、3.5 s 红线呼吸、0.3 s 收油淡出）；证据见 [P6-7 地面打磨](docs/evidence/P6-7-ground-polish-batch13.md)。
  - P6-8 已闭环列表与灯光 2 项问题：全部/收藏载具列表弹窗改为连续像素平滑滚动（滚轮步进 40 px、22/s 指数趋近、可拖拽滚动条、列表视口裁剪与仅相交卡片渲染，3D 预览随卡片布局与裁剪）；地面 `A`/`D` 自动左右转向灯（8 tick 灭灯保持、反向立即切换）、耐久严格 `<20%` 自动双闪（左右同相、无人停放也持续、维修回血自动关闭）、v4 `flags` 空闲 13..15 位零破坏扩展；三款地面包补齐前后琥珀转向灯，吉普倒车灯从上层琥珀位挪至后保险杠左右外下角（x=±0.44, y=0.30, z=-1.14）；证据见 [P6-8 列表滚动与转向灯](docs/evidence/P6-8-list-scroll-and-turn-signals.md)。
  - P6-9 已闭环列表弹窗搜索/筛选器消失与地面燃料图标 2 项问题：HiOre `popClip()` 嵌套裁剪在 26.2 `enableScissor` 交集语义下永久锁死视口裁剪，改用 `GarageGameObjectRenderer` 原生 scissor 成对 push/pop，恢复底部搜索框、占位提示与类型筛选器（全部/收藏两个列表弹窗）；三款地面包把 `vanilla_furnace_fuel` 预设替换为按车型差异化的明确燃料数组，平台侧同时为仍使用该预设的第三方包提供煤炭图标与「任意熔炉燃料」名称兜底；证据见 [P6-9 弹窗裁剪与地面燃料](docs/evidence/P6-9-modal-scissor-and-ground-fuel.md)。
  - P6-10 已交付 `flymetothemcoo-api` 1.3 地面载具客户端 API：新增 `GroundVehicleStatus`/`GroundVehicleParams`/`GroundControlContext`/`GroundInputSink`/`GroundControlProvider`，`FlyMeApi` 提供地面 Provider 注册与只读状态/包线查询；新增可选 `v4/proxy_ground_config` S2C 通道，客户端按注册顺序采样地面 Provider 并支持限幅/异常隔离/顺序回退/精确 `onControlLost`/临时相机接管/喇叭与轰油门；原生键盘输入在无 Provider 或全部返回 false 时 100% 保持原样；证据见 [P6-10 地面载具 API 1.3](docs/evidence/P6-10-ground-vehicle-api-1.3.md)。
  - P6-11 已闭环无越障车撞墙穿模与 0.5 越障野马爬 1 格墙 2 项实机问题：`VehicleRuntime.resolveGroundMove` 在首个子步即被挡（`moved=false`）时漏写回碰撞位置，导致车身直接扎入方块；`GroundPhysicsSolver.updateGroundContact` 在支撑面高于车辆时无条件把 `y` 瞬移到墙顶；四轮采样 `maxRise` 与轮高阈值 0.6 过宽，使 0.5 车型把 1.0 整格当成前轮地面。修复为“任何 blocked/stepped/位置偏差都写回”、`CLIMB_MARGIN` 收紧至 0.03 且支撑面高于 `stepHeight + 0.03` 时绝不抬升、`maxRise = stepHeight + 0.05`；同时新增数据驱动 `ground.body_length`（0=按轮位自动推导）与按 yaw 展开的多子盒纵列足迹（最多 5 个重叠子盒，统一越障/滑墙/脱困校验），三款地面包按模型 bbox 写入 5.48/5.87/4.75；证据见 [P6-11 撞墙与越障上限](docs/evidence/P6-11-ground-wall-collision-and-step-limit.md)。
  - P6-12 已闭环高速撞墙/贴墙转向卡进方块边缘无法脱困：`GroundMoveResolver` 的 `lowStep` 低台阶分支现在要求目标足迹在 `cursorY + stepHeight + 0.02 .. boxMaxY` 区间内全部自由，半砖/雪片/地毯不再能带着车身扫进 1–2 格高墙，且低台阶紧邻可继续攀爬的一级台阶时仍在本 tick 内完成 0.5→1.0 叠加；起始碰撞盒与方块重叠且本 tick 无法自行脱离时，按 8 个世界方向 + 车身前后左右共 12 个方向、`0.04/0.10/0.20/0.35/0.55/0.80` 半径阶梯做最小平移推离（静止且被上次撞墙清零速度时同样生效，平地静止仍走 Stage 0 早退），推离不计碰撞伤害；受阻子步在逐轴滑墙前做 3 次二分贴边停靠；既有重叠的脱困回退从“仅允许倒车”放宽为“不增加被阻挡子盒数即可移动”，前进/倒车/侧滑均不会双轴死锁；证据见 [P6-12 卡方块边缘脱困](docs/evidence/P6-12-ground-anti-wedge-depenetration.md)。
  - P6-13 已闭环地面载具夹角倒车反复 A/D 挤入地下与入水不损坏 2 项实机问题：`GroundMoveResolver` 新增旋转护栏（应用新 `yaw` 前检查多子盒足迹，自由起点二分裁剪到最大安全转角，已贴墙起点只接受严格更浅的逃逸，并把实际 `yaw` 写回 `GroundPhysicsSolver` 做转向收敛）；已重叠起点只能移动到完全自由或 `escapeDepth` 严格更小的位姿，彻底移除“重叠子盒数不变即可推进”的棘轮；最小平移推离新增 last-known-safe 方向偏好、路径“离开又进入”穿墙检测与脚下支撑校验，无合法自由位姿时冻结整 tick（位置/转向/y 均不写）；`GroundWaterProbe` + `VehicleRuntime` 对 GROUND 载具用真实 `FluidTags.WATER` 方块与水面高度判定底盘浸水（雨天/干燥岸边不误判），入水即把耐久归零、状态持久化为 `ACTIVE_DISABLED`、切断水平速度与动力，仅触发一次本地化提示 + 原版水花/烟雾/熄火音效；AIR 浮力逻辑零改动；证据见 [P6-13 夹角防穿模与入水即损](docs/evidence/P6-13-ground-corner-anti-clip-and-water-damage.md)。
  - P6-14 已闭环吉普越过 2 格墙与越野悬挂偏硬 2 项实机问题：`VehicleRuntime.probeStepSurface` 与 `GroundScan` 不再把“最高实心方块柱体内被覆盖的下层顶面”当成台阶面，2.0/1.5 格墙、墙脚雪片/地毯/半砖在低/中/满速与 30° 斜撞下 100% 阻挡，真正的 1.0 台阶与 1.0→2.0 水平阶梯仍可通行；新增 `ground.suspension_stiffness`/`suspension_damping` 与 `GroundSuspensionDynamics` 弹簧-阻尼，OFFROAD 改为 0.36 长行程 + 0.28/0.66 软阻尼，降低地形姿态跟随与动态载荷幅度并单独柔化 10 Hz 悬挂遥测，STREET 适中、RACE 紧致；另加纯视觉垂向吸震（`GroundVisualSuspension`：跨 1.0 台阶首帧仅 0.35 格视觉跳变，模型与第一/第三人称相机同步回到权威位置，平地/AIR/步行玩家恒为 0）；证据见 [P6-14 吉普越障与软悬挂](docs/evidence/P6-14-offroad-wall-limit-and-soft-suspension.md)。
  - P6-15 已交付原生轮式转向、地面漂移物理与轮胎预设：`GROUND` 开启轮式转向后按 `wheelbase` 与后轮中点积分弧线，前轮角上限 28°→40°、高速渐进回中与烧胎前轴支点；漂移分支接入摩擦圆/轴荷/逐轮降雨/独立踏板与比例巡航；`ground.tire_type` 可选 `ROAD`/`RACE`/`OFFROAD`/`SNOW`（`DEFAULT` 普通驾驶保持传统中心摩擦、漂移驾驶使用 `ROAD` 四轮路面表）；API 1.4 固定喷口/加力尾焰与 API 1.5 漂移/跟随镜头；机库「设置 → 操作」提供轮式转向开关；证据见 [P6-15 验收记录](docs/evidence/P6-15-wheel-steering.md)、[漂移验证](docs/evidence/drift.md)、[轮胎验证](docs/evidence/tires.md)、[喷口联调](docs/evidence/engine-nozzles.md)。
  - API 1.0–1.7 已发布（`flymetothemcoo-api`，协议 v4 兼容）；飞行附属接入见 [Flight Control API](docs/wiki/Flight-Control-API.md)，地面附属接入见 [Ground Vehicle API](docs/wiki/Ground-Vehicle-API.md)。
  - 11 个本地载具包（8 架飞行器：天鹰、弗尔甘、日蚀、科曼奇、游侠、水滴、双翼机、竹跃机；3 辆地面车：福特野马 65、福特野马 65 赛道版、侏罗纪公园吉普）与 `载具包/` 本地副本保持可用；中文 ZIP 文件名已支持。
- **性能**：`26.65.128+26.2` 三场景 100 实例正式两轮 Avg：50/50 **0.491 / 0.446**、100 全 AIR **0.319 / 0.313**、100 全 GROUND **0.439 / 0.443 ms/tick**，全部满足 <1.0 ms/tick；证据见 [N01 性能复测](docs/evidence/N01-perf-recheck-26.65.128.md)。
- **下一规划阶段**：Phase 7 — 个性化与调校（已写入需求草案，待立项启动，详见 `REQUIREMENTS.md` FR-15 / FR-16 与 D18 / D19）。
- **下一阶段**：根据实体手柄、公网联机与玩家实测反馈继续优化地面驾驶手感与生态扩展。

---

## 2. 总体路线图

- [x] **Stage 0 — 前期技术验证**：IA / HiOre / MC 26.2 / Fabric 调研，G1–G5 与 T1–T5 全部通过，PoC 收口（2026-11-30 ~ 2026-12-10）。
- [x] **Phase 1 — 平台规格冻结**：`VEHICLE_PACK_SPEC.md` v1.0，五版本独立矩阵、1 包 1 载具、IA 26 键 schema、协议与 SavedData 规格。
- [x] **Phase 2 — 载具包引擎与资产分发**：`pack_format=1`、schema v3、安全上限、SHA-256 差量分发与单包隔离热加载。
- [x] **Phase 3 — IA 核心移植与多模型渲染**：纯 Java 物理求解器、SavedData 持久化/自愈、动画变量、LOD 与数据驱动相机。
- [x] **Phase 4 — 8 屏机库 GUI、经济与安全**：背包材料/燃料、限频与去重、OP 管理命令、HiOre GUI 与跨 Mod 切换。
- [x] **Phase 5 — 发布清理、兼容压测与合规收口**：零内置模型、压测、四端矩阵、GPL/LGPL 审计与正式发布。
- [x] **Phase 6 — 生态扩展**：`GROUND` 地面载具解析与操控物理、三款真实地面载具包、独立示例包与 schema 文件。
- [ ] **Phase 7 — 个性化与调校（规划中）**：
  - `Phase 7A`：飞行载具表演拉烟（24-bit RGB 底层、16 色预设 + RGB 自由染色、扩展 `WingWakeRenderer` 彩色几何条带、快捷键开关、仓库 `y=80` 调色盘弹窗；详见 `REQUIREMENTS.md` FR-15）。
  - `Phase 7B`：地面载具性能调教 MVP（`core` `TuningSpec`/`TuningResolver`/`TuningCodec`、`EffectivePhysics` 每实例缓存、服务端权威权衡校验、`.txt`/`.jsonc` 导入导出 + 自包含剪贴板分享码、扳手 L1 维护 → L2 单列滚动调教弹窗；详见 `REQUIREMENTS.md` FR-16）。
  - `Phase 7C`：航空载具性能调教扩展（接入固定翼/旋翼/飞船参数白名单与气动权衡曲线，核对 `flymetothemcoo-api` 兼容；详见 `REQUIREMENTS.md` FR-16）。

---

## 3. 关键里程碑记录

| 日期 | 里程碑 |
| :--- | :--- |
| 2026-12-19 | **26.65.133+26.2 / 地面车轮转速失稳与停车空转修复**：改造 `GroundTelemetrySmoother` 解耦客户端外推误差，改为基于服务端权威包间增量、同 tick TCP 合批累计、静止包立即归零与 6-tick 断包衰减，彻底消除 TCP 合批/抖动引起的转速失真与停车后数秒高速空转；新增 4 项回归用例，全量构建与单测通过。 |
| 2026-12-19 | **26.65.132+26.2 / 实机冒烟热修（MC 26.2 SavedData 备份路径）**：修复 `VehicleStoreManager.rotateBackupOnce` 未走 MC 26.2 `DimensionType.getStorageFolder` 导致实机不轮转 `dimensions/minecraft/overworld/data/flymetothemcoo/vehicles.dat.bak` 的缺陷，补齐 `VehicleStoreBackupTest` 路径断言并实机复验落地。 |
| 2026-12-19 | **26.65.131+26.2 / 健康度整改批次 C2（N-05 四大上帝类拆分与 N-01~N-14 全闭环）**：按职责拆分 `VehicleRuntime`（1,995→696）、`VehicleRuntimeRegistry`（990→569）、`VehicleNetworking`（1,605→634）与 `ClientProxyStateRegistry`（1,233→619）为 12 个包级协作者；全量默认单测 150 类 / 912 用例 + 3 benchmark 全绿、0 警告、`docsCheck` 13 项全绿；见 [健康审计](docs/evidence/health-audit-2026-12-19.md)。 |
| 2026-12-19 | **26.65.130+26.2 / 健康度整改批次 C1（N-08/N-11~N-14）**：`ClientModelCache` 新增 256 MiB 全局磁盘配额与旧 `serverKey` 优先 LRU 清理（`ClientCacheQuota` + 8 用例）；同步 HiOre 文档基线、`examples/README.md` 与 `NOTICE`（Polaris-Vehicle MIT 音频说明）；清理 `FlyMeToTheMcoo` 遗留常量、收口 D9 `destroy_confirm_seconds` 并删除 `DefinitionManager.allPackAssets()`；将 3 处墙钟微基准断言隔离至 `./gradlew benchmarkTest` 并为 `org.gradle.parallel=false` 补原因注释（R-19）；见 [健康审计](docs/evidence/health-audit-2026-12-19.md)。 |
| 2026-12-19 | **26.65.129+26.2 / 健康度整改批次 B（N-06/N-07/N-09/N-10）**：1,166 行纯逻辑下沉 `core`；`fabric-api 0.153.0` 45 类/40 成员兼容实证；N-09 补齐 `ClientProxyStateRegistry`/`VehicleInputSender`/`VehicleEngineSoundController`/`VehicleRuntime(+Registry)` 直接单测；N-10 `DeferredRenderBuffer` 扁平数组池化、延迟回放零串扰与 50/100 载具微基准；证据见 [N07](docs/evidence/N07-fabric-api-floor-check.md)、[N10](docs/evidence/N10-client-render-buffer-opt.md)、[健康审计](docs/evidence/health-audit-2026-12-19.md)。 |
| 2026-12-19 | **26.65.128+26.2 / N-01 性能收官与 4 项 P1 闭环**：三场景 100 实例正式两轮 Avg 0.491/0.446、0.319/0.313、0.439/0.443 ms/tick 全部 <1.0；同步 N-02 SavedData 版本校验/迁移/备份治理、N-03 规格事实源修正、N-04 Mixin 升级护栏；证据见 [N01 性能复测](docs/evidence/N01-perf-recheck-26.65.128.md)、[健康审计](docs/evidence/health-audit-2026-12-19.md)。 |
| 2026-12-18 | **26.64.126+26.2 / PR #7 合并后加固与 API 1.7**：地面绝对总距模式接入调速权限偏航；`CollectiveControl` 通道边界显式校验实例与全部轴；tracking 首帧补发旋翼遥测；`RotorDrive` 字段封装为只读访问器；真实倒飞姿态、包爬升/下降参数差异、RotorStatus clamp 与协议边界单测；公开 API 1.7（`collectiveAvailable`、旋翼遥测查询、`setCollectiveAxes`/`setRotorLook`）Javadoc 与 Wiki 同步；全量单测、`docsCheck` 与构件校验通过，证据见 [旋翼验证](docs/evidence/rotor-collective.md)。 |
| 2026-12-17 | **26.62.125+26.2 / PR #6 合并后加固与 API 1.6 收口**：航天器 `setShipLook` 增加 Provider 门禁、第一人称裁剪同步 ship look、尾焰 NaN 防护与单帧故障隔离、停船/无驾驶员清理撞墙切油锁存、`WheelMotion` 直接边界单测；公开 API 1.6（`ShipProgram`、`EngineStatus.Type.SPACESHIP`/`Nozzle.colorRgb()`、航天器输入与镜头扩展）Javadoc/契约测试与 README/规格/Wiki 同步；全量单测、`docsCheck` 与构件校验通过，证据见 [航天器验证](docs/evidence/starship-handling.md)。 |
| 2026-12-17 | **26.62.124+26.2 / PR #6 航天器飞控**：航天器自由视角环顾与机身姿态组合、起降动画逐帧插值、速度/加力动态镜头后拉、撞墙切油通知、喷口彩色尾焰与轮式转向联动收口；合并 PR #6，见 [航天器验证](docs/evidence/starship-handling.md)。 |
| 2026-12-17 | **26.57.112+26.2 / 普通地面驾驶反打过渡（PR #4）**：普通地面前进驾驶反向输入（`steerInput * smoothedSteer < 0`）采用包内平滑系数并设上限 `0.40`，先卸掉原有转势再建立反向转向（避免赛道/街道车首拍直接越过中线），直行入弯、松舵回中、特技漂移与轮式转向保持不变；三剖面双向单测（795 tests）、`docsCheck` 与发布构件校验通过并正式发布，见 [转向惯性](docs/evidence/steering-inertia.md)。 |
| 2026-12-17 | **26.57.111+26.2 / 地面转向响应与回中惯性（PR #3）**：修正高速小幅转向偏软与松舵立即停转问题——普通地面驾驶前进分离入弯（`1-(1-r)^2`）与回中（`0.70r`）响应；漂移/特技模式平顺过弯两轴基础侧向附着提升 18%、中小舵量响应曲线增强、松舵保留逐 tick 渐进衰减的偏航惯性（主动反打与手刹优先，低速平滑退化）；恢复存档与水平碰撞清除残余旋转记忆；全量单测、`docsCheck` 与发布构件校验通过并正式发布，见 [转向惯性](docs/evidence/steering-inertia.md)。 |
| 2026-12-16 | **26.57.110+26.2 / 合并后加固**：PR #2 审计收口——三条新输入通道统一回主线程、轮式偏好纳入控制限频、服务器停止清理运行时与偏好；静止无人载具跳过逐轮轮胎方块查询（滑行/有人/漂移不受影响）；`fly_exhausts` >16 项确定性保留前 16 项并输出结构化告警、喷口 `afterburnerActive` 与强度严格一致；地面 Provider 刹车压力与 `requestDrift()` 顺序无关；API 1.4/1.5 Javadoc、README/规格/Wiki 与证据同步；全量单测、`docsCheck` 与构件校验通过。 |
| 2026-12-16 | **26.57.109+26.2 / P6-15（PR #2）**：原生轮式转向（40° 前轮角、轴距弧线、高速渐进回中、烧胎前轴支点）、地面漂移物理（摩擦圆、轴荷、逐轮降雨、独立踏板、比例巡航）与 `ground.tire_type` 轮胎预设；API 1.4 固定喷口/加力尾焰与 API 1.5 漂移驾驶/跟随镜头；机库「设置 → 操作」轮式转向开关；见 [P6-15 验收记录](docs/evidence/P6-15-wheel-steering.md)、[漂移验证](docs/evidence/drift.md)、[轮胎验证](docs/evidence/tires.md)、[喷口联调](docs/evidence/engine-nozzles.md)。 |
| 2026-12-15 | **26.48.99+26.2 / P6-14**：吉普（`OFFROAD`，`step_height=1.0`）越过 2 格墙的越障上限修复（每列只认最高实心方块顶面，杜绝被上层方块覆盖的埋藏面被当成 1.0 台阶；低/中/满速与 30° 斜撞 1.5/2.0 墙及墙脚雪片/地毯/半砖全部阻挡，真 1.0 台阶与 1.0→2.0 阶梯保持通行）；越野悬挂柔化（新增 `suspension_stiffness`/`suspension_damping`、四轮弹簧-阻尼与地形姿态弹簧、OFFROAD 长行程软阻尼、10 Hz 悬挂遥测单独平滑，STREET 适中、RACE 紧致；新增纯视觉垂向吸震 `GroundVisualSuspension`，模型与第一/第三人称相机同步吸收跨台阶冲动，AIR/步行玩家零影响）；全量单测与 `docsCheck` 通过，见 [P6-14 吉普越障与软悬挂](docs/evidence/P6-14-offroad-wall-limit-and-soft-suspension.md)。 |
| 2026-12-15 | **26.48.98+26.2 / P6-13**：地面载具夹角倒车反复 A/D 挤入地下与入水不损坏修复（yaw 旋转护栏 + 严格 `escapeDepth` 防加深 + 路径/支撑校验推离 + 冻结兜底；GROUND 真实水方块底盘浸水判定、入水耐久归零 `ACTIVE_DISABLED`、切断动力与一次性反馈，AIR 浮力不变）；全量单测与 `docsCheck` 通过，见 [P6-13 夹角防穿模与入水即损](docs/evidence/P6-13-ground-corner-anti-clip-and-water-damage.md)。 |
| 2026-12-15 | **26.48.97+26.2 / P6-12**：高速撞墙/贴墙转向卡进方块边缘无法脱困修复（`lowStep` 低台阶分支增加上方高墙校验、静止/移动时最小平移自动推离、撞墙子步 3 次二分贴边、双向脱困不再仅限倒车）；全量单测与 `docsCheck` 通过，见 [P6-12 卡方块边缘脱困](docs/evidence/P6-12-ground-anti-wedge-depenetration.md)。 |
| 2026-12-15 | **26.48.96+26.2 / P6-11**：无越障车撞墙穿模与 0.5 越障上限修复（首子步 blocked 写回、`updateGroundContact` 禁止向上吸附、四轮 `maxRise`/轮高阈值收紧、`ground.body_length` + 按 yaw 多子盒纵列足迹）；三款地面包重建；全量单测与 `docsCheck` 通过，见 [P6-11 撞墙与越障上限](docs/evidence/P6-11-ground-wall-collision-and-step-limit.md)。 |
| 2026-12-15 | **26.48.95+26.2 / P6-10**：`flymetothemcoo-api` 1.3 地面载具客户端 API（`GroundVehicleStatus`/`GroundVehicleParams`/`GroundControlContext`/`GroundInputSink`/`GroundControlProvider`、`v4/proxy_ground_config`、Provider 采样回退与相机/HUD 协同）；全量单测与 `docsCheck` 通过，见 [P6-10 地面载具 API 1.3](docs/evidence/P6-10-ground-vehicle-api-1.3.md)。 |
| 2026-12-15 | **26.47.95+26.2 / P6-9**：修复全部/收藏载具列表弹窗底部搜索框、占位提示与类型筛选器被嵌套裁剪永久裁掉（原生 scissor 成对 push/pop）；三款地面包改为明确燃料数组并补充 `vanilla_furnace_fuel` 预设的图标/名称兜底；全量单测与 `docsCheck` 通过，见 [P6-9 弹窗裁剪与地面燃料](docs/evidence/P6-9-modal-scissor-and-ground-fuel.md)。 |
| 2026-12-15 | **26.47.94+26.2 / P6-8**：载具列表弹窗连续平滑滚动（滚轮/可拖拽滚动条/视口裁剪）与地面自动转向灯、低耐久自动双闪、吉普倒车灯挪至后杠外下角；全量单测与 `docsCheck` 通过，见 [P6-8 列表滚动与转向灯](docs/evidence/P6-8-list-scroll-and-turn-signals.md)。 |
| 2026-12-15 | **26.46.93+26.2 / P6-7**：三车实机复测 4 项问题闭环（PCA 法向方向盘/吉普灯位对调/服务端弹射起步/长按无缝动态轰鸣）；全量单测与 `docsCheck` 通过，见 [P6-7 地面打磨](docs/evidence/P6-7-ground-polish-batch13.md)。 |
| 2026-12-15 | **26.45.92+26.2 / 热修**：修复 `VehicleRuntime` 直接调用 `LevelChunk.getHeight` 漏 `+1`（`Level.getHeight = chunk.getHeight + 1`）导致 `GroundScan.findExactSupportTop` 多减 1 格、车辆半身陷地 1 格的恶性缺陷。 |
| 2026-12-15 | **26.45.91+26.2 / P6-6**：三车实机复测 4 项问题闭环（真实 Polaris-Vehicle MIT 引擎音频/高速子步进越障/野马尾灯与吉普倒车灯/赛道前铲净空）；全量单测与 `docsCheck` 通过，见 [P6-6 地面实机修复](docs/evidence/P6-6-ground-bugfix-batch12.md)。 |
| 2026-12-15 | **26.45.90+26.2 / P6-5**：三车实机 6 项问题闭环（矿车渲染偏移/灯罩几何/双层方向盘/放大与座位/小落差与半砖阶梯/引擎声浪 + Space rev）；全量单测与 `docsCheck` 通过，见 [P6-5 地面实机修复](docs/evidence/P6-5-ground-bugfix-batch11.md)。 |
| 2026-12-15 | **26.45.89+26.2 / P6-4**：三车实机 10 项问题闭环（破面/方向盘/音效/伤害/座位/挡风玻璃/台阶），BBMesh 环绕排序、无缝 OGG loop_profile 与 40 tick 台阶仿真；全量单测与 `docsCheck` 通过，见 [P6-4 地面实机修复](docs/evidence/P6-4-ground-bugfix-batch10.md)。 |
| 2026-12-15 | **26.45.88+26.2 / P6-3**：三款地面载具包（STREET/RACE/OFFROAD）、`vehicle.example.jsonc`、`schema/vehicle.schema.json`、真实包端到端测试与 BBModel 缺失 UV 容错；全量单测与 `docsCheck` 通过，见 [P6-3 地面载具包验证](docs/evidence/P6-3-ground-packs-verification.md)。 |
| 2026-12-15 | **P6-2**：地面键位重解释、`control_ground`/`horn`/`proxy_ground_telemetry` 协议、20 个地面动画变量、骨骼锚点车灯、原版轮胎粒子与 m/s+km/h 地面 HUD；全量单测与 `docsCheck` 通过，见 [P6-2 地面反馈验证](docs/evidence/P6-2-ground-feedback.md)。 |
| 2026-12-15 | **P6-1**：`GroundPhysicsSolver` 三剖面地面物理、`GroundStepResolver` 台阶跨越、4 点地形/摩擦采样与休眠快路径；100 实例核心基准 0.096 ms/tick，见 [P6-1 地面物理验证](docs/evidence/P6-1-ground-physics.md)。 |
| 2026-12-15 | **P6-0**：模型底座支持 Blockbench 5.0 `groups[]`、渲染一致包围盒、`model.yaw_offset`/`origin_offset` 与 `animation.name`/`speed`/`loop=once`；离线清洗脚本完成 3 个真实模型 6 份干跑与平台校验，见 [P6-0 模型底座验证](docs/evidence/P6-0-model-pipeline.md)。 |
| 2026-12-14 | **26.44.88+26.2**：将 `fabric.mod.json` 的 `fabric-api` 运行时最低版本放宽至 `>=0.153.0+26.2`，兼容仍在运行旧版 Fabric API 的 26.2 生存服。 |
| 2026-12-14 | **26.44.87+26.2**：修复 CA `translation` 灯光亮度语义（landing/taxi 按 AGL 自动灭，航行/防撞随总开关）并调近地滞回 15/20 格；修复 `lever_stick`/`lever_stick_z` 轴互换与不对称截断；精简开发文档并同步 `docs_check`。 |
| 2026-12-14 | **26.44.86+26.2**：R-03 性能修复达标（碰撞三段式快筛、store 缓存、代理 onGround 直写）；50/50 与 100 全 AIR 均 <1.0 ms/tick，见 [R03 性能修复](docs/evidence/R03-perf-fix-26.44.86.md)。 |
| 2026-12-14 | **26.44.85+26.2**：健康度批次 A/B（R-05..R-12、R-16）与 R-03 复测；`DefinitionLoader` 按段拆分，见 [健康度审计](docs/evidence/health-audit-2026-12-14.md)。 |
| 2026-12-14 | **26.44.84+26.2**：R-01 服务端 tick 单载具故障隔离、Gradle 10 弃用修复。 |
| 2026-12-12 | **26.40.78+26.2**：鼠标飞行回中峰值降至 24°/s、1 秒渐增，见 [鼠标回中](docs/evidence/mouse-flight-recenter.md)。 |
| 2026-12-12 | **26.40.73+26.2**：Aerobatics 机身轴、直升机独立横移与机身俯仰镜头，见 [Aerobatics](docs/evidence/aerobatics-body-controls.md)。 |
| 2026-12-12 | **26.37.68+26.2**：API 1.2 驾驶状态、HUD 数值面板与包线查询，见 [Flight Status API 1.2](docs/evidence/flight-status-api-1.2.md)。 |
| 2026-12-11 | **26.33.63+26.2**：`flymetothemcoo-api` 构件、Provider 契约与第一人称 Camera 姿态同步。 |

> 更早历史里程碑与阶段细节见 `git log` 与 `docs/evidence/`。
