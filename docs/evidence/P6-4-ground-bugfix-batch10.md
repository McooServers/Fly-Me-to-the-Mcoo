# P6-4 地面载具实机问题批次（26.45.89+26.2）

> 日期：2026-12-15。范围：用户对 `26.45.88+26.2` 三款地面载具实机试驾后汇总的 10 项问题，逐项修复源码、`tools/prepare_ground_bbmodel.py`、三款 `.zip` 与端到端测试。
> 边界：`C:\Users\Aliot\Downloads\车辆模型\*.bbmodel` 全程只读（SHA-256 与 P6-3 完全一致）；未触碰 `.research/live-test-server` 进程；未执行 `git commit` / `git push`；`载具包/` 仍由 `.gitignore` 排除，不进入任何 JAR。

## 1. 交付物

| 产物 | 位置 | 说明 |
| :--- | :--- | :--- |
| 福特野马 65（STREET） | `载具包/福特野马65.zip` | 92 820 B，19 条目；座位 `+0.25`，5 个 OGG，0.5 格跨障 |
| 福特野马 65 赛道版（RACE） | `载具包/福特野马65赛道版.zip` | 72 005 B，15 条目；旧 `福特野马65改装.zip` 已删除；座位 `+0.19`，5 个 OGG，0.0 格 |
| 侏罗纪公园吉普（OFFROAD） | `载具包/侏罗纪公园吉普.zip` | 114 740 B，14 条目；座位 `+0.72`，5 个 OGG，1.0 格跨障，挡风玻璃透明 |
| 模型清洗/音频/打包工具 | `tools/prepare_ground_bbmodel.py`、`tools/generate_ground_engine_audio.py`、`tools/rebuild_ground_packs.py`、`tools/verify_ground_bbmodel_math.py` | 全部可复现；源模型只读 |
| 端到端测试 | `GroundPacksEndToEndValidationTest` | 6 个测试覆盖包加载、模型/动画/灯光/纹理、座位、玻璃、OGG、合成包 |
| 物理/音频/伤害单测 | `GroundStepDriveSimulationTest`、`GroundEngineSoundStateTest`、`BBMeshTriangleFaceTest`、`ProxyTagsTest` | 见 §3 |

三个 ZIP 同步到 `flymetothemcoo-adapter-262/run/config/flymetothemcoo/packs/`；旧改装包已从两处删除。

## 2. 十项修复

### 2.1 模型在 GUI/大世界上下狂抖

- **现象**：仓库预览、全部模型列表、收藏列表与大世界停放状态，三车模型持续上下抖动。
- **根因**：`prepare_ground_bbmodel.py` 的 `bind_ground_vars` 把源模型 `running`/`driving` 的**车身弹跳关键帧**原样复制进 `ground_drive`：Mustang `mustang2` 的 position Y `0/±0.25` 6 帧、Jeep `jeep-body` 的 rotation X `±1°`。这些是行驶循环，不是怠速。
- **修复**：删除整段 body idle 复制逻辑；`ground_drive` 只保留车轮、前轮转向、方向盘、车门/引擎盖/后备箱与灯光变量。`renderModel` 预览路径本来就把所有动态变量清零，因此停放与 GUI 100% 静止。
- **验证**：三包新增 `groundDriveHasNoIdleBounceAndSteeringUsesTheCorrectSign`，断言 `ground_drive` 的每条关键帧 `channel` 都是 `rotation`（不存在 position 抖动轨）。

### 2.2 方向盘反向

- **现象**：按 D 往左打盘、按 A 往右打盘。
- **根因**：两条独立错误。Mustang `wheel5`/`wheel9` 自身带 `rotation X=20°`，脚本用 `+variable.steering_wheel * 180` 绕局部 Z 轴旋转，正角度使盘顶向 `-X`（驾驶员右侧），与 A=左相反；Jeep 的盘面在 `jeep-steering-wheel-head` 子骨骼（`rotation X=-60°`）下，脚本却把动画写在父组 `jeep-steeringwheel` 的世界 Y 轴上，方向盘会水平打横。
- **修复**：新增 `steering_binding`：在组内选择“带非零倾角且顶点最多”的骨骼作为真正转轴，用其**局部**最小范围轴；`steering_sign` 通过“盘顶绕轴正旋转后的模型 X 分量”几何推导符号，不按载具 ID 猜。Mustang/赛道 → `wheel5`/`wheel9`，轴 `z`，`-180`；Jeep → `jeep-steering-wheel-head`，轴 `z`，`-180`。前轮 `+variable.wheel_steer * 28` 经推导正确（+Y 把 +Z 转向 +X=驾驶员左侧），保持不变。
- **验证**：`GroundPacksEndToEndValidationTest` 对三包逐条断言 `variable.steering_wheel * -180` 且轴为 `z`；`variable.wheel_steer * 28` 保留。

### 2.3 点按 W/S/空格反复播放引擎发动音

- **现象**：控速时每次点油门都重新“点火”。
- **根因**：legacy 路径用 `state.engineTarget > 0.01` 作为“引擎已开”，该值松油门后约 1 秒衰减到 0；动态 loop 路径同样用 `power` 穿越 `0.02` 触发 `start_key`。
- **修复**：新增纯 Java `GroundEngineSoundState` 点火锁存：仅“静止 + 无点火 + 首次给油”返回一次冷启动；行驶中任意点按不重放；停稳且无油门 **60 tick（3 秒）** 才熄火；驾驶员下车/失去动力立即熄火。legacy 与 loop_profile 两条路径都接入；AIR 保持原有逻辑。
- **验证**：`GroundEngineSoundStateTest` 6 个用例覆盖“首次 1 次 → 5 m/s 行驶中点按 0 次 → 停稳 2 秒内点按 0 次 → 3 秒后重新冷启动 1 次 → 下车/断电立即熄火”。

### 2.4 行驶中“噗噗噗”

- **现象**：地面车行驶时是突兀的低频脉冲活塞声。
- **根因**：三款包没有 `sound.loop_profile`，回退到 IA 双翼机 `propeller_small` 的 4 tick 脉冲。
- **修复（双管）**：
  1. **平台兜底**：`VehicleEngineSoundController` 对 `GROUND` 无 loop_profile 时不再播放活塞脉冲；改用原版 `SoundEvents.MINECART_RIDING` 的**循环** `AbstractTickableSoundInstance`，音量 `0.05 + 0.17×速度比`、音高 `0.75 + 0.35×速度比`，随速度平滑、低音量，且仍走原版声音、零 `SoundEvent` 注册。
  2. **载具包**：新增 `tools/generate_ground_engine_audio.py`（NumPy + soundfile，Vorbis），为三包各生成 4 档（idle/low/mid/high）+ 1 个冷启动 OGG，全部 2 秒、22050 Hz、单声道，基频与全部谐波/AM 都是 0.5 Hz 整数倍（整数周期，无脉冲）。街道野马 48/66/88/116 Hz 温暖、赛道 58/82/112/148 Hz 偏高转、吉普 34/46/60/78 Hz 低沉厚重。`loop_profile` 四档重叠混音、`interior_mix=0.75`。
- **验证**：15 个 OGG 全部 `OggS` 头合法（4.5–7.0 KB，合计约 91 KB）；`GroundPacksEndToEndValidationTest` 断言 4 bands、5 assets、`PackSecurity.validateOggHeader`；循环接缝最大 0.046（相对 0.42 峰值 <12%，2 秒一次、低音量下不可闻）。

### 2.5 吉普模型破面

- **现象**：轮胎、引擎盖、中网、翼子板出现三角镂空、锯齿三角刺与对角线反面阴影。
- **根因**：`BBMesh` 直接按 `faces[].vertices` 数组顺序发 quad。Blockbench 社区网格常把四顶点存成 `v0,v1,v3,v2`（蝴蝶结），vanilla QUADS 管线会画成两个交叉三角形——一半被背面剔除、另一半扭曲成尖刺。对吉普实测 **1062 个 quad 中 525 个自交**（1252 个面）。`--rotate-y-180` 的顶点数学经逐点校验为 0 误差，不是本问题根因；渲染类型为无剔除的 `entityCutout`，也不是剔除导致。
- **修复**：`BBMesh.orderFaceVertices` 用 Newell 法线（蝴蝶结时退化则取最大非退化三角形）建立平面基，按质心极角做循环排序并保持作者首个顶点为起点；排序后按元素顶点质心做**外向法线归一**（明显朝内的面反转环，薄片因质心在面内不反转）。三角形仍发退化 quad，>4 面先排序再扇形三角化。
- **验证**：Python 复刻同一算法对吉普实测：自交面 **525 → 6**（剩余 6 为共线/近退化），外向面 1243/1252；新增 `BBMeshTriangleFaceTest` 蝴蝶结 quad、乱序五边形、内向面翻转 3 个用例。

### 2.6 地面载具被玩家一拳打掉

- **现象**：矿车代理可被玩家（含创造模式）一拳打掉。
- **根因**：`AbstractMinecart` 继承 `VehicleEntity`；`VehicleEntity#hurtServer` 在创造玩家 `instabuild` 且累计伤害 ≤40 时直接 `discard()`，超过 40 或 `shouldSourceDestroy` 时 `destroy()`；`Entity#isInvulnerableToBase` 又刻意放行创造玩家，因此 `setInvulnerable(true)` 无效。
- **修复**：新增 `VehicleEntityDamageMixin`（HEAD，cancellable）与 `LivingEntityDamageMixin`（覆盖 AIR 的 HappyGhast），对所有带 `flymetothemcoo:proxy` 标签的托管代理取消玩家/武器/投射物/爆炸伤害；`generic_kill`（`/kill`）与平台自身 `discard()` 保留。判定抽到纯 Java `ProxyTags.shouldIgnoreDamage` 以便单测。
- **验证**：`ProxyTagsTest` 断言 GROUND/AIR 代理在普通伤害源下忽略、`generic_kill` 不忽略、普通原版载具不受影响；两个 mixin 已在 `flymetothemcoo.mixins.json` 注册，`compileJava`/`compileClientJava` 通过。

### 2.7 座位高度

- **修复**：`passengerPositions[0][0].y`：野马 `-0.10 → +0.25`（+0.35）、赛道 `-0.16 → +0.19`（+0.35）、吉普 `-0.03 → +0.72`（+0.75）。
- **相机**：座位抬高已经把玩家（以及第一人称相机基准眼位）整体抬高同样的量；`camera.first_person.y` 保持 `0`，避免二次叠加把视线抬到车顶以上。`eye_height` 提高到各自 `hitbox.height` 上限（野马 1.58、赛道 1.52、吉普 1.88），解析器本身也会 clamp 到 hitbox。
- **验证**：端到端测试逐包断言 `seatY` 与 `eyeHeight`。

### 2.8 吉普前挡风玻璃透明

- **现象**：第一人称几乎看不见，窗框边缘 Z-fighting。
- **根因**：`jeep-front-glass` 下第 4 个 mesh（uuid `0d271632-…`）是零厚度、仅 2 个面（正反双面）的玻璃填充片，与红框/雨刷同组。
- **修复**：清洗脚本新增通用 `--hide-glass-panes`：在名称含 glass/windshield/windscreen/window 的组内，仅删除“所有顶点共面且 ≤2 面”的薄片；A 柱、雨刷、车体完全保留，不按载具 ID 分支。
- **验证**：吉普元素 44 → 43、面 1254 → 1252；`jeep-front-glass` 骨骼仍存在且保留 3 个子元素（左右 A 柱 + 雨刷）；端到端测试 `jeepWindshieldGlassPaneIsGoneButTheFrameStays` 断言。

### 2.9/2.10 0.5 与 1.0 格障碍

- **现象**：`STREET` 跨不过半砖，`OFFROAD` 只能跨 0.5、跨不过 1.0 整格。
- **根因（三层）**：
  1. `GroundPhysicsSolver.updateGroundContact` 用四轮**平均值**作为支撑高度。前轮刚上台阶时平均值只有台阶的 1/4（0.5 格 → 0.125），车体底部 `y+0.15` 始终低于台阶顶，`SweptBlockCollision` 下一 tick 返回 `OVERLAPPING` 而不是 `BLOCKED`，`GroundStepResolver` 根本不被调用，车只能穿模/卡住。
  2. `sanitizeWheelHeights` 用“中间两个的平均”做离群参考。撞 2.0 墙时前轮列为 `NO_SUPPORT(-64)`、后轮为 0，median=-32，连真实地面轮也被判离群并替换为 -32，车辆被拉入地下。
  3. 即使 `GroundStepResolver` 允许，垂直目标只按 `climbSpeed=0.28` 缓升，多 tick 内车体仍与方块重叠，无法稳定完成 1.0 格。
- **修复**：
  - 新增 `resolveSupportHeight`：四轮中**最高**轮在 `stepHeight + 0.15` 内即作为权威支撑面（vanilla step-up 语义）；否则取四轮**较低中位数**，单轮蹭高墙不会被当成地面。
  - `sanitizeWheelHeights` 的离群参考改为**较高中位数**（`sorted[2]`），2.0 墙的 -64 被替换为真实地面 0。
  - `updateGroundContact` 对已验证台阶（rise ≤ `stepHeight + CLIMB_MARGIN`）在同一 tick 直接置 `y = supportY`；`GroundStepResolver` allowed 时 `GroundPhysicsSolver.snapToStepTop(stepTopY)` 并在同一 tick 以 stepTopY 写回权威位置。客户端仍用现有 Y 插值平滑。
- **结果**：`RACE`(0.0) 被 0.5 挡；`STREET`(0.5) 跨 0.5、被 1.0 挡；`OFFROAD`(1.0) 跨 0.5 与 1.0、被 2.0 挡。
- **验证**：新增 `GroundStepDriveSimulationTest`，真实串联 `GroundPhysicsSolver + SweptBlockCollision + GroundStepResolver` 连续 40 tick 撞墙，5 个用例全部通过。

## 3. 回归与构建门禁

| 检查 | 结果 |
| :--- | :--- |
| `GroundStepDriveSimulationTest` | 5/5 通过 |
| `GroundEngineSoundStateTest` | 6/6 通过 |
| `BBMeshTriangleFaceTest` | 6/6 通过 |
| `ProxyTagsTest` | 2/2 通过 |
| `GroundPacksEndToEndValidationTest` | 6/6 通过（真实三包 + 合成包） |
| 模型 180° 数学等价 | 野马 197 元素/1576 顶点、赛道 212/1696、吉普 43/1239，`max_error=0.000001 < 1e-4` |
| 源模型 SHA-256 | 三份与 P6-3 完全一致（`628724f9…`、`97f6db7b…`、`6231cfe2…`） |
| `./gradlew clean test compileJava compileClientJava` | BUILD SUCCESSFUL；633 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew build` | BUILD SUCCESSFUL；`flymetothemcoo-26.45.89+26.2-standalone.jar` 1 764 024 B |
| `python tools/docs_check.py` | `docsCheck OK (version=26.45.89+26.2, active_docs=6)` |
| Mod JAR 审计 | 0 个 `.bbmodel`、0 个车辆纹理、0 个地面包 OGG/zip；仅 9 个平台自有无害 OGG；两个伤害 mixin 已注册；`fabric.mod.json` 版本 `26.45.89+26.2` |

## 4. 构建收口（实测）

- `./gradlew clean test compileJava compileClientJava`：BUILD SUCCESSFUL，633 tests / 0 failures / 0 errors / 0 skipped（三个真实包测试本地执行，未走 `assumeTrue` 跳过）。
- `./gradlew build`：BUILD SUCCESSFUL，产物 `flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.45.89+26.2-standalone.jar`（1 764 024 B）；嵌套 `flymetothemcoo-core-26.45.89+26.2.jar` 含 `GroundEngineSoundState`。
- `python tools/docs_check.py`：`docsCheck OK (version=26.45.89+26.2, active_docs=6)`。
- JAR 审计：`unzip -l` 对 `mustang|wrangler|jurassic|ford_|jeep_|\.bbmodel` 命中 0；仅平台自有 9 个 OGG 与 `wing_wake.png`/GUI 图标；`flymetothemcoo.mixins.json` 含 `LivingEntityDamageMixin`/`VehicleEntityDamageMixin`；`fabric.mod.json` 版本为 `26.45.89+26.2`。
- 源模型 SHA-256：`628724f9fae9e3aec9667f61c636dc1f70edef72ea722def3b60b04d7741556a`、`97f6db7b330527c5835ef7372de7ccb9f08c92e44871b5fbaec57ab8cce37ffa`、`6231cfe22ef756fca425938dc658002e57393762db9ade13b81016678241390d`，与 P6-3 逐字一致。
- `git status`：仅源码/文档/工具改动；`载具包/`、`build/`、`.arts/` 均被 `.gitignore` 排除；未执行 commit/push，未触碰 live-test-server。