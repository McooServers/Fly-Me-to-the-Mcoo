# P6-7 地面打磨（批次 13，26.46.93+26.2）

> 日期：2026-12-15。范围：`FMM 问题统计 12.md` 的 4 项需求——吉普方向盘 90° 侧立、`W/Space + Shift` 弹射起步、吉普刹车灯/倒车灯对调、Space/W+Shift 长按持续动态轰鸣。目标版本 `26.46.93+26.2`。

## 1. 变更清单

| 层面 | 文件 | 说明 |
| :--- | :--- | :--- |
| 模型工具 | `tools/prepare_ground_bbmodel.py` | 方向盘改为真实顶点 PCA 盘面法向；把对齐旋转抽到 `*_column`，内层 pivot 仅保留逆对齐与盘面轴旋转；转向符号按世界法向 Z 分量推导。 |
| 物理/配置 | `flymetothemcoo-core/.../GroundPhysicsConfig.java`、`GroundPhysicsSolver.java`、`GroundSectionReader.java` | 新增 `launch_control_enabled` / `launch_charge_seconds` / `launch_speed_ratio`；服务端蓄力、锁车、松开 Shift 弹射与安全取消。 |
| 遥测/客户端 | `VehicleNetworking.java`、`VehicleRuntime.java`、`GroundStateSnapshot.java`、`GroundTelemetrySmoother.java`、`ClientProxyStateRegistry.java`、`VehicleGroundEffectsController.java`、`VehicleHud.java` | `launchCharge` 进入地面遥测；HUD `LAUNCH n%` / `LAUNCH READY`；后轮原地烧胎粒子。 |
| 音效 | `GroundRevTrigger.java`、`VehicleEngineSoundController.java`、`tools/generate_ground_engine_audio.py` | 纯 Java 点按/长按 rev 状态机；循环 OGG 动态 pitch/volume；rev 改为真实 high-RPM 无缝循环（8 ms 交叉淡化，seam 0.000000）。 |
| 包/灯 | `tools/rebuild_ground_packs.py`、`载具包/`、`run/config/flymetothemcoo/packs/` | 吉普 `tail/brake` 移到下层 y=0.570、`reverse` 移到上层 y=0.692；三包重生成并同步。 |
| 文档 | `VEHICLE_PACK_SPEC.md`、`schema/vehicle.schema.json`、`PLAN.md`、`README.md`、本文件 | 地面 `launch_*` 字段、`launchCharge` 遥测、版本号与验收证据。 |

## 2. 四项根因与修复

### 2.1 吉普方向盘侧立 90°

- **现象**：第一人称按 A/D，吉普盘面绕竖直/车轴甩动 90° 侧立；两款野马正常。
- **根因**：`bone_local_vertices` 把元素顶点当作模型绝对坐标后只逆变换 pivot 世界矩阵，缺少中间父骨骼链，点云被额外旋转；旧 `pick_rotation_axis_from_points` 再用 AABB 最小跨度轴，吉普的倾斜盘面把真实盘面法向（y）误判为 z，动画于是绕盘面内的 z 轴旋转。
- **修复**：从 pivot 的 children 坐标系重建点云（元素自身 `origin`/`rotation` + 中间骨骼 `T(o) R T(-o)`），PCA 最小特征值求盘面法向；把“法向 → 最近正向坐标轴”的 `R_align` 放到外层 `*_column`（`R_p · R_align⁻¹`），内层 pivot 保留 `R_align` 静态逆对齐，动画只绕对齐后的盘面轴；符号由世界法向 Z 分量决定（吉普 y 轴 +90°，野马 z 轴 -90°）。
- **验证**：`GroundPackLampAndSteeringTest` 用真实 `BBModel` 与渲染同款矩阵链计算方向盘全部顶点，三车在 `steering_wheel = 0, ±0.5, ±1.0` 的 PCA 法向与静止态点积均 **1.000000**（>0.999）；`+1` 顶部相对盘心 X > 0（左）、`-1` X < 0（右）；盘面法向 |Z| 明显大于 |X|。

### 2.2 `W + Shift` / `Space + Shift` 弹射起步

- **修复**：服务端 `GroundPhysicsSolver` 在 `onGround && hasControl && powered && handbrake && throttle > 0.5 && |forwardSpeed| < 1.2` 时锁车蓄力；`launchCharge` 以 `dt / launchChargeSeconds` 线性到 1，并把 `engineTarget` 推高到 `max(0.55, 0.45 + 0.55 × charge)`、推进后轮 `wheelSpinDeg`；松开 Shift 且仍给正油门且 charge ≥ 0.20 时以 `maxForwardSpeed × launchSpeedRatio × charge` 作为首 tick 初速并施加抬头姿态；提前松油门/离地/断油/下车则以 0.15 s 快速衰减取消。
- **配置默认**：STREET 0.38、RACE 0.48、OFFROAD 0.30；`launch_charge_seconds` 1.5 s；范围校验 `[0.3,5.0]`、`[0,0.7]`。
- **验证**：`GroundPhysicsSolverTest` 三类断言全部通过——蓄力 30 tick 速度恒 0、charge=1.0；释放首 tick 显著高于普通 W 首 tick 且 ≤ 极速；先松 W 再松 Shift 安全取消；`launchControlEnabled=false` 不蓄力不弹射。`GroundPayloadTest` 验证 `launchCharge` 在 0..1 归一化并完整往返；为兼容旧客户端，charge 量化进既有 `flags` 的 bit 5..12（`0..255`），`proxy_ground_telemetry` 仍是 11 个 float + 1 个 varint，旧客户端解码后仅忽略未知高位。

### 2.3 吉普刹车灯/倒车灯对调

- **修复**：`rebuild_ground_packs.py` 吉普 `tail`/`brake` 世界锚点由 y=0.692 移到下层 y=0.570；`reverse` 由 y=0.570 移到上层 y=0.692。灯色保持不变（刹车/尾灯红、倒车白）。
- **验证**：`GroundPackLampAndSteeringTest` 断言吉普尾灯/刹车灯落在红色下层灯罩、倒车灯落在白色上层灯罩，二者 X/Z 相同、垂直差 0.122 格（0.09–0.13），且远离尾门中线。

### 2.4 长按持续轰油门与动态声浪

- **修复**：`GroundRevTrigger` 变为纯 Java 状态机，每 tick 接收 `revRequested`、`revConfigured`、`dt`，输出 `active/holdSeconds/targetPitch/targetVolume/justStarted`。点按至少完成 0.62 s 拉转，松开 0.30 s 平滑淡出（pitch→0.88、volume→0）；长按 0–0.45 s pitch 0.94→1.12、0.45–2.2 s 1.12→1.28（±0.025 自然喘息）、2.2–3.5 s 1.26–1.31 脉冲、超过 3.5 s 进入红线呼吸；24 tick 冷却防刷屏，空 rev key（吉普）完全静音。客户端通过 `DynamicOggSoundEngine.playLoop` 循环播放包内 OGG，并每 tick 更新 pitch/volume/位置。
- **音频**：`generate_ground_engine_audio.py` 的 `rev` 改为真实 `rally_car_high` / `formula_car_high` 的无缝循环（8 ms 交叉淡化、首尾样本强制一致），三车各档 loop 的生成 seam 均为 **0.000000**，无咔哒、无放炮噪声。
- **验证**：`GroundRevTriggerTest` 覆盖点按自动收尾、长按 1→2→3 s pitch 持续攀升且有呼吸变化、释放平滑淡出、冷却阻断、未配置 rev 静音、reset。

## 3. 构建与门禁

- 三包重建大小：`福特野马65.zip` 178,464 B（15 条目）、`福特野马65赛道版.zip` 212,945 B（16 条目）、`侏罗纪公园吉普.zip` 150,641 B（14 条目），均远低于 16 MiB / 128 条目上限；已同步到 `载具包/` 与 `flymetothemcoo-adapter-262/run/config/flymetothemcoo/packs/`。
- `./gradlew test`：全量 673 项通过（core 322 + adapter 341 + API 10），0 失败、0 跳过。
- `./gradlew build`：产出 `flymetothemcoo-26.46.93+26.2-standalone.jar`（1,778,207 B，347 entries）；审计 0 个 `.bbmodel`，仅有平台自研 9 个飞行 OGG 与 11 个 GUI PNG，无第三方载具模型/音频。
- `python tools/docs_check.py`：版本与 PLAN/README/规格一致。
- 原始模型 `C:\Users\Aliot\Downloads\车辆模型\*.bbmodel` 仅被读取，SHA-256 与历史记录逐字节一致：`ford-mustang-65-69.bbmodel` `628724f9…1556a`、`ford-mustang-65-69-modified.bbmodel` `97f6db7b…7ffa`、`jurassic-park-jeep.bbmodel` `6231cfe2…390d`。
- 未执行 `git commit` / `git push`；未触碰运行中的 `.research/live-test-server`。

## 4. 踩坑与非平凡技术细节

### 4.1 方向盘点云少算父骨骼旋转

- **现象**：吉普/野马新测试在某些转角法向点积 <0.999，方向盘仍可能侧翻。
- **根因**：`bone_local_vertices` 只对 pivot 的世界矩阵求逆，元素顶点却只含自身 `origin/rotation`；中间骨骼（或 pivot 自身倾角）没有进入点云，PCA 把盘面内轴当成法向。
- **修复**：从 pivot 的 children 坐标系递归应用中间骨骼 `T(o) R T(-o)`，元素使用自身局部顶点；PCA 取代 AABB 最小跨度轴。
- **验证**：三车全转角法向点积 1.000000，测试 `steeringWheelSpinsInItsDiscPlaneAndFollowsTheLeftPositiveConvention` 通过。

### 4.2 符号必须按“父坐标系”与真实渲染链求

- **现象**：同一法向轴下，吉普 `+1` 向左、野马 `+1` 向右；简单把 `rotation.z` 改 `rotation.y` 仍有一辆车反向。
- **根因**：`BBModelRenderer` 顺序是 `T(origin) R_anim R_static T(-origin)`，动画轴在父坐标系；倾斜 pivot 的解析切线与 post-static 点云坐标系不一致。
- **修复**：符号直接由世界盘面法向 Z 分量决定（法向朝驾驶员 -Z → +1，朝车头 +Z → -1），并按包生成 ±90° 动画；pivot 保留 ≤1.06° 的逆对齐。
- **验证**：吉普 `y × +90`、两款野马 `z × -90`；`GroundPacksEndToEndValidationTest` 与矩阵链测试均通过。

### 4.3 循环 rev 与点按短轰共用一份资产

- **现象**：原 `rev.ogg` 是 1.05 s 拉转 one-shot，`LoopingAudioStream` 循环时首尾静音接缝会造成断续/咔哒。
- **根因**：把“拉转包络”烘焙进资产，客户端就无法既点按短轰又长按持续。
- **修复**：资产改为真实 high-RPM 无缝循环（首尾强制相同、8 ms 交叉淡化），拉转/淡出全部交给 `GroundRevTrigger` 动态 pitch/volume；点按完成最短 0.62 s 拉转，长按持续到 3.5 s 后红线呼吸。
- **验证**：生成日志 `seam=0.000000`；`GroundRevTriggerTest` 全绿。

### 4.4 旧客户端线格式兼容

- **现象**：直接在地面遥测 record 末尾追加 `float launchCharge` 会让旧版 v4 客户端按旧 codec 把新 float 当 flags 读取，字段错位甚至断连。
- **根因**：`proxy_ground_telemetry` 是固定 11×float + varint 的 v4 帧，appending 字段不是向后兼容变更。
- **修复**：把 charge 量化为 8 bit 放进 `flags` 高位的 `FLAG_LAUNCH_MASK`（bit 5..12），旧客户端仍按原长度解码并忽略未知位；新 reader 的 `launchCharge()` 从 flags 解码。
- **验证**：`GroundPayloadTest` 往返 0.65 量化值并验证 legacy `FLAG_MASK` 仍在低位；线格式长度未变。

### 4.5 行尾与包内配置

- **现象**：批量 Python 改写 `VehicleHud.java` 后整文件 diff 达 705 行。
- **根因**：编辑器写入统一用 LF，而该文件 HEAD 为 CRLF。
- **修复**：按 HEAD 行尾恢复为 CRLF；其余文件保持原行尾。
- **验证**：`git diff --stat` 该文件仅 9 行新增。三包 `vehicle.jsonc` 的 `ground` 段已包含 `launch_*`，运行目录与 `载具包/` 同步。