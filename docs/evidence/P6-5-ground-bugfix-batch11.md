# P6-5 地面载具实机问题批次（26.45.90+26.2）

> 日期：2026-12-15。范围：用户对 `26.45.89+26.2` 三款地面载具实机试驾后汇总的 6 项问题，逐项修复源码、`tools/prepare_ground_bbmodel.py`、`tools/generate_ground_engine_audio.py`、`tools/rebuild_ground_packs.py`、三款 `.zip` 与单测。
> 边界：`C:\Users\Aliot\Downloads\车辆模型\*.bbmodel` 全程只读；未触碰 `.research/live-test-server` 进程；未执行 `git commit` / `git push`；`载具包/` 仍由 `.gitignore` 排除，不进入任何 JAR。

## 1. 交付物

| 产物 | 位置 | 说明 |
| :--- | :--- | :--- |
| 福特野马 65（STREET） | `载具包/福特野马65.zip` | 109 812 B，15 条目；`scale 1.06`，座位 `(0.32, 0.30, -0.13)`，6 个 OGG（含 `rev`），0.5 格阶梯 |
| 福特野马 65 赛道版（RACE） | `载具包/福特野马65赛道版.zip` | 121 286 B，16 条目；`scale 1.06`，座位 `(0.32, 0.23, -0.15)`，6 个 OGG（含 `rev`），0.0 格 |
| 侏罗纪公园吉普（OFFROAD） | `载具包/侏罗纪公园吉普.zip` | 139 692 B，14 条目；`scale 1.95`，座位 `(0.25, 0.94, -0.49)`，5 个 OGG（无 `rev`），1.0 格阶梯 |
| 清洗/音频/打包工具 | `tools/prepare_ground_bbmodel.py`、`tools/generate_ground_engine_audio.py`、`tools/rebuild_ground_packs.py` | 全部可复现；源模型只读；灯位按真实灯罩几何计算 |
| 新增单测 | `ProxyRenderOffsetTest`、`GroundImpactRulesTest`、`GroundStepDriveSimulationTest`（扩展）、`GroundRevTriggerTest`、`GroundPayloadTest`（扩展）、`GroundPackLampAndSteeringTest`、`GroundPacksEndToEndValidationTest`（扩展） | 见 §3 |

三个 ZIP 同步到 `flymetothemcoo-adapter-262/run/config/flymetothemcoo/packs/`。

## 2. 六项修复

### 2.1 轮胎陷入地面 0.10–0.18 格

- **现象**：三车在平坦冰面上轮胎统一陷入约 0.10–0.18 格，野马前铲插入地面。
- **根因**：MC 26.2 的 `EntityRenderer.extractRenderState` 对 `AbstractMinecart` 计算 `EntityRenderState.passengerOffset`（`NewMinecartBehavior.getCartLerpPosition` 与普通实体姿态之差），`EntityRenderDispatcher.submit` 再把该向量加到 `state.x/y/z`。平台已经用 10 Hz replay 时间线覆盖 `state.y`，两个插值器叠加后整车统一下移。
- **修复**：`ProxyModelRenderer` 在代理状态分支调用 `clearPassengerRenderOffset(state)`，把 vanilla 专用偏移置空；`model.origin_offset y=-0.02` 作为唯一有意的抓地微陷。
- **验证**：`ProxyRenderOffsetTest` 断言偏移被清空；`GroundPackLampAndSteeringTest.packedGroundModelsTouchTheGroundWithAGripTrim` 断言三包模型 `minY=0` 且 `minY + (-0.02) ∈ [-0.03, 0]`。

### 2.2 大灯/尾灯锚点偏移

- **现象**：两款福特大灯光晕位于引擎盖上沿（高约 0.35–0.55 格），横向偏宽；吉普偏差较小。
- **根因**：`BBModelRenderer` 在 `translate(-object.origin)` **之前**调用 `onBone`，所以 `pos` 必须是骨骼局部坐标；旧灯光 JSON 的 y 混用了模型世界坐标。`mustang2`/`mustang` 骨骼世界原点分别为 `y=0.2812`、`y=0.2188`，导致灯光整体抬高约 0.22–0.28（乘模型缩放后 0.25–0.30 世界格，加光晕半径视觉约 0.35–0.55）。
- **修复**：用几何扫描定位真实灯罩中心（mustang 前灯 `(±0.844, 0.719, 2.46)`，赛道 `(±0.844, 0.656, 2.44)`，吉普 `(±0.438, 0.347, 1.17)`；尾灯/刹车/倒车同理），重写 `tools/rebuild_ground_packs.py` 的灯位生成器：`local = R^T · (worldLamp − boneOrigin)`。头灯从错误的 4 个（含引擎盖沿一对）收敛为真实左右 2 个。
- **验证**：`GroundPackLampAndSteeringTest.lampAnchorsMatchTheAuthoredLampGeometry` 重建骨骼静态矩阵并把每个 `pos` 变换回模型空间，与真实灯罩中心误差 `< 0.05`；端到端测试断言灯光资产/骨骼存在。

### 2.3 方向盘转向时翻倒

- **现象**：打方向时方向盘顶部猛朝仪表盘翻转，辐条倒立。
- **根因**：Mustang `wheel5`/`wheel9` 静态 `rotation X=±20°`、Jeep `jeep-steering-wheel-head` `rotation X=-60°`，旧动画把 `rotation.z` 直接写在同一根带静态倾角的骨骼上；`Rz · Rx` 的复合在 180° 附近把盘面翻转 2×tilt（40°–120°）。
- **修复**：`tools/prepare_ground_bbmodel.py` 新增 `wrap_steering_pivot`：外层 `*_column` 保留原 `origin` 与静态倾角、不挂动画；内层原 pivot 静态旋转清零，只接收局部 `rotation.z = variable.steering_wheel * -180`。渲染顺序变为 `Rstatic · Rspin`，盘面法线恒定。
- **验证**：`GroundPackLampAndSteeringTest.steeringWheelKeepsItsDiscNormalWhileItSpins` 在 `steer=-1,-0.5,0,0.5,1` 求值 shipped animator，断言法向量点积 `> 0.9999`，并断言 A/D 半舵时盘顶世界 X 符号相反。清洗报告：mustang `wheel5_column`、赛道 `wheel9_column`、吉普 `jeep-steering-wheel-head_column`。

### 2.4 模型偏小与人物穿模

- **现象**：吉普玩家手臂穿出车门、头露出防滚架；野马手臂略穿出车门。
- **修复（包驱动）**：
  - 野马/赛道：`model.scale 0.90 → 1.06`，`hitbox 2.53×1.86 / 2.53×1.79`，座位 `x 0.45 → 0.32`（向车内 0.13），座位 `y 0.25 → 0.30 / 0.19 → 0.23`，第三相机 `6.4`；
  - 吉普：`model.scale 1.50 → 1.95`，`hitbox 2.26×2.44`，座位 `x 0.375 → 0.25`（向车内 0.125），`y 0.72 → 0.94`，第三相机 `7.2`；
  - 同步按比例重算 `wheel_radius`、`wheelbase`、`track_width`、`wheel_positions`（含 `origin_offset` 保持接地）。
- **验证**：端到端测试逐包断言 scale/hitbox/seat/eye；`GroundStepDriveSimulationTest` 使用新轮距/轴距参数仍通过连续阶梯；模型/包加载与 BBModel 校验通过。

### 2.5a 下小台阶掉血

- **现象**：从 0.5/1.0 格自可跨越落差开下会扣血。
- **根因**：碰撞公式把落地竖直冲击（0.5 格约 5.6 m/s、1.0 格约 8.0 m/s、2.0 格约 11.3 m/s）按飞机坠毁阈值处理；同时只记录了最后一 tick 的位移，无法判断总落差。
- **修复**：新增 core `GroundImpactRules`：GROUND 下落高度 `≤ max(2.5, stepHeight × 2.5)` 或竖直冲击 `< 11 m/s` 时竖直伤害为 0；`VehicleRuntime` 用 `groundFallStartY` 跟踪离地高度，只对真正的悬崖保留伤害。水平撞墙仍按包 `collision_safe_speed` 处理；成功 step-up 的 tick 直接 return。
- **验证**：`GroundImpactRulesTest`；`GroundStepDriveSimulationTest.shortDropsDealNoFallDamage` 实测 STREET 0.5、OFFROAD 1.0/2.0 落差 0 伤害；`tenBlockCliffStillDamages` 实测 10 格落差 24 m/s 仍扣血。

### 2.5b 半砖 → 整砖上不去

- **现象**：STREET 能从 0.0 上 0.5，但 0.5→1.0（同样高差 0.5）上不去。
- **根因（两层）**：
  1. `MOTION_BLOCKING_NO_LEAVES` heightmap 返回整数列顶，半砖列返回 `blockY+1`，四轮采样把 0.5 台阶误当整格；
  2. 车体在半砖上时底部 `y+0.15` 已和相邻整砖侧面重叠，`SweptBlockCollision` 返回 `OVERLAPPING` 而不是 `BLOCKED`，运行时的 step-up 只处理 `BLOCKED`，永远不抬升。
- **修复**：新增 `GroundScan.findExactSupportTop`（先探测 heightmap 顶部方块真实碰撞顶面，必要时向下扫描），`VehicleRuntime` 四轮/中心采样改用它；`resolveBlockCollision` 在 `OVERLAPPING` 且有水平位移时同样调用 `GroundStepResolver`，抬高后的净空检查仍由精确碰撞探针把关。
- **验证**：`GroundStepDriveSimulationTest` 新增 `0.0→0.5→1.0→1.5→2.0` 连续半砖阶梯（1/2/4 格宽三种带宽）全部通过、直接 `0.0→1.0` 挡住；OFFROAD `0.0→1.0→2.0` 通过、`0.0→2.0` 挡住；`GroundScanTest` 新增半砖精确顶面用例。

### 2.6 引擎声浪重做 + `Space` 轰油门

- **现象**：旧 OGG 是 0.5 Hz 慢速正弦包络的“嗡——呜——呜——”，无力量且三车同质。
- **修复**：
  - 重写 `tools/generate_ground_engine_audio.py`：点火脉冲傅里叶级数 + `tanh` 饱和 + FFT 排气共振峰 + 周期宽带噪声 + 8 ms 重叠交叉淡化；V8 跨平面不均匀点火（street）、高转赛道（race）、均匀直六（offroad）参数分离。生成 4 档循环 + `start`，两款福特额外生成 `rev`。
  - `LoopSoundProfile` 新增 `revKey`/`revVolume`/`revCooldownTicks`（默认 24 tick），`MediaActuatorSectionReader` 解析 `loop_profile.rev`/`rev_volume`/`rev_cooldown_ticks`；`sound.assets` 按 SHA-256 同步，零 `SoundEvent` 注册。
  - 新 `ProxySoundRevPayload` 独立通道（不改变严格 `proxy_config` 帧），服务端仅对 `canSend` 的新客户端发送；客户端 `VehicleEngineSoundController` 在驾驶员 `Space` 上升沿、资产就绪且冷却结束时播放一次。`W`/`Space` 物理推进完全一致；未配置 `rev` 的吉普不轰油门。可选“附近客户端广播”本批次未启用（当前只给驾驶员本地播放），避免额外每 tick 网络通道与冷却竞态；包字段已预留，后续可在不改配置的前提下增加。
- **验证**：`GroundRevTriggerTest`（开启/关闭/冷却/资产缺失/按住不重复）、`GroundPayloadTest`（rev codec 往返与非法 key/音量/冷却清洗）、端到端 rev 字段/资产断言。17 个 OGG 全部 `OggS` 合法（4.9–15.0 KB）；循环接缝 0.000000、峰值 0.92、RMS 0.49–0.54；`start/rev` 峰值 0.90/0.95。

## 3. 回归与构建门禁

| 检查 | 结果 |
| :--- | :--- |
| 全量 `./gradlew clean test` | BUILD SUCCESSFUL；656 tests / 0 failures / 0 errors / 0 skipped |
| `GroundStepDriveSimulationTest` | 10/10（含 5 个新增阶梯/落差用例） |
| `GroundImpactRulesTest` | 5/5 |
| `GroundRevTriggerTest` | 4/4 |
| `GroundPackLampAndSteeringTest` | 3/3（灯位/方向盘/接地） |
| `GroundPacksEndToEndValidationTest` | 通过（真实三包 + 合成包） |
| `ProxyRenderOffsetTest` | 2/2 |
| `GroundScanTest` | 7/7 |
| 源模型 SHA-256 | `628724f9…`、`97f6db7b…`、`6231cfe2…` 与 P6-4 逐字一致 |
| `python tools/docs_check.py` | `docsCheck OK (version=26.45.90+26.2, active_docs=6)` |
| Mod JAR 审计 | 0 个 `.bbmodel`、0 个车辆纹理、0 个地面包 OGG/zip |
| `git status` | 仅源码/文档/工具改动；`载具包/`、`build/`、`.arts/` 均被 `.gitignore` 排除；未执行 commit/push，未触碰 live-test-server |

## 4. 构建收口（实测）

- `./gradlew clean test compileJava compileClientJava`：BUILD SUCCESSFUL；**656 tests / 0 failures / 0 errors / 0 skipped**（P6-4 为 633，新增 23 个用例：渲染偏移 2、伤害规则 5、阶梯/落差 5、rev 触发 4、rev 协议 2、灯位/方向盘/接地 3、半砖精确扫描 2）。
- `./gradlew build`：BUILD SUCCESSFUL；`flymetothemcoo-26.45.90+26.2-standalone.jar` **1 770 317 B**；嵌套 core/api 均为 `26.45.90+26.2`。
- `python tools/docs_check.py`：`docsCheck OK (version=26.45.90+26.2, active_docs=6)`。
- JAR 审计：`unzip -l` 对 `mustang|wrangler|jurassic|ford_|jeep_|\.bbmodel|\.zip` 命中 0；仅平台自有 9 个 OGG（`engine_start*`、`propeller*`、`warship`、`woosh`）与 `wing_wake.png`/GUI 图标；`flymetothemcoo.mixins.json` 注册未变；`fabric.mod.json` 版本 `26.45.90+26.2`。
- 源模型 SHA-256：`628724f9…`、`97f6db7b…`、`6231cfe2…`，与 P6-3/P6-4 逐字一致。
- 三个 ZIP：109 812 / 121 286 / 139 692 B；17 个 OGG 全部 `OggS` 合法；已同步 `run/config/flymetothemcoo/packs/`。
- `git status`：未执行 `git commit` / `git push`；未触碰运行中的 `.research/live-test-server`。