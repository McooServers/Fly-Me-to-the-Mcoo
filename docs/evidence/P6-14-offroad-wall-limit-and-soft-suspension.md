# P6-14 吉普 2 格墙越障上限与柔和长行程悬挂（26.48.99+26.2）

- **日期**：2026-12-15
- **版本**：`26.48.99+26.2`（修复数 +1）
- **范围**：`flymetothemcoo-core` 地面支撑面扫描/悬挂动力学/纯视觉垂向吸震、`flymetothemcoo-adapter-262` 服务端台阶采样与客户端悬挂遥测/模型/相机平滑、`ground` pack schema/spec/示例、`gradle.properties`、`PLAN.md`、`README.md`、`REQUIREMENTS.md`。
- **报告来源**：真实服务器试驾反馈——“吉普车能爬上 2 格高的墙，按 step_height=1.0 应该只能上 1 格”；“吉普车的悬挂有点硬，越野的时候看上去非常颠簸，把手感调软一点”。

## 现象

1. `OFFROAD` 剖面（`step_height = 1.0`，如侏罗纪公园吉普）正撞或斜撞 2 格高实心墙时，车辆会爬上墙顶；1.5 格墙同样越界。
2. 跨越 0.5/1.0 格台阶、连续起伏地形时车身俯仰/横滚与垂向冲击生硬，越野观感颠簸。

## 根因

- 服务端台阶支撑采样 `VehicleRuntime.probeStepSurface` 对每一列自 `floor(maxY)` 向下逐格查找，**只有** 当某个方块顶面落在 `[minY, maxY]` 时才 `break`。遇到 2 格墙（y=0、y=1 两块实心方块）时，`maxY = cursorY + stepHeight + 0.02 = 1.02`：上方 y=1 方块顶面 `2.0 > 1.02` 被跳过，继续向下看到 y=0 方块的顶面 `1.0`，把它当成了合法 1.0 台阶。该顶面实际上被上方方块完全覆盖，是埋藏面。
- `GroundScan.findExactSupportTop` / `findSupportTop` 存在同样的“越过最高实心方块继续向下”语义：四轮采样与中心采样会把 2 格墙的低层顶面 `1.0` 当成前轮支撑（`maxRise = stepHeight + 0.05 = 1.05`），先把车身抬到 1.0。
- `GroundMoveResolver.lowTop` 二次重试随后从 1.0 再看到墙顶 `2.0`（`rise = 1.0 <= stepHeight + tol`），在一个 tick 内完成 `0 → 1 → 2`。任何一处 probe 不修，bug 都会从另一条路径复现，因此本次同时修复服务端台阶 probe、core 支撑扫描和四轮采样共用逻辑。
- 悬挂链路：`GroundPhysicsSolver` 的 `suspensionFl/Fr/Rl/Rr` 只是 `wheelHeight - (y + wheel.y())` 的瞬时截断，地形姿态用 `7°/tick` 线性逼近，均无弹簧-阻尼吸收；`GroundTelemetrySmoother` 又用与速度通道相同的 0.45 系数平滑悬挂行程，越野时台阶/起伏被直接传给姿态与轮组动画。
- 复审补充根因：吉普 `.bbmodel` 未绑定 `suspension_fl/fr/rl/rr` 骨骼表达式，服务端弹簧只影响 `pitch/roll`，无法吸收整车垂向位移；跨 1.0 格台阶时 `GroundMoveResolver` 在单 tick 内把权威 `y` 推进 `+1.0`，`VehiclePoseBuffer` 仅线性重放，模型与第一/第三人称相机仍会 50 ms 垂直硬跳 1 格。

## 修复

- `VehicleRuntime.probeStepSurface`：每列只取**最高的非空气碰撞方块**；其顶面在允许区间内才记录，否则该列无支撑。扫描逻辑下沉为纯 Java 的 `GroundScan.highestExposedSupportTop`，服务端与单测共用同一实现，彻底禁止跳过上方实心方块去接受埋藏面。
- `GroundScan.findSupportTop` / `findExactSupportTop`：遇到列内第一个实心方块后不再向下穿柱体；仅当该方块层完全位于 ceiling 之上（真正的头顶屋顶/桥）才允许继续向下寻找下方地面。2.0/1.5 格墙、墙脚雪片/地毯/半砖不再产生伪台阶；真正的 1.0 暴露台阶与“站在 1.0 台阶上看相邻 2.0 阶梯列”仍返回正确顶面。
- 新增 `GroundSuspensionDynamics`（纯 Java）：
  - 四轮独立弹簧-阻尼行程，`wheelOmega = 0.50 + 0.60 × stiffness`、`wheelZeta = 0.62 + 0.38 × damping`，4 个子步半隐式积分，严格限制在 `suspension_travel`；
  - 地形 pitch/roll 用二阶弹簧，`attitudeOmega = 0.25 + 0.85 × stiffness`，保留历史 `7°/tick` 硬上限；
  - 台阶 snap/落地垂直跳变按 `gain = 0.12 + 0.38 × (1 - stiffness)` 注入行程冲量，仅影响视觉悬挂通道，不移动权威碰撞位置。
- `ground` 新增可选字段 `suspension_stiffness`、`suspension_damping`（旧包缺省继承 profile 默认值，不破坏反序列化或既有 pack）；`GroundSectionReader` / `schema/vehicle.schema.json` / `VEHICLE_PACK_SPEC.md` / 示例同步。
- profile 默认值：`OFFROAD` 行程 `0.24 → 0.36`、刚度/阻尼 `0.28/0.66`、`body_pitch_factor 0.65 → 0.36`、`body_roll_factor 0.75 → 0.42`；`STREET` 刚度/阻尼 `0.55/0.78`、`RACE` `0.85/0.92`，保持街道适中、赛道紧致。
- `GroundPhysicsSolver.updateWheelAndBodyDynamics` 的动态载荷平滑系数改为 `0.12 + 0.18 × stiffness`；`snapToStepTop`、`resolveCollision`、`updateGroundContact` 的垂直跳变注入悬挂冲量；`restore` 清空弹簧状态。
- 客户端：检查了 `VehiclePoseBuffer`（150 ms 延迟重放 + partial tick 插值）、`ClientProxyState.pitch/roll/posY` 与相机 `CameraMixin`，三者共用同一 replay 时钟，不存在直接硬切；`GroundTelemetrySmoother` 新增独立 `SUSPENSION_ALPHA = 0.26`，只对四条悬挂行程通道使用更柔的 20 Hz 逼近，速度/转向通道保持原响应。
- 补充纯视觉垂向吸震：新增 `GroundVisualSuspension`（客户端热路径零分配），维护相对权威 `y` 的视觉偏移；重放高度每 tick 上跳 1.0 格时按剖面行程吸收（`OFFROAD` `maxDrop 0.65 / maxRise 0.35`、`omega 0.36`、`zeta 0.80`；`STREET` `0.28/0.16`、`0.58/0.88`；`RACE` `0.08/0.06`、`0.85/0.95`；未收到 `groundConfig` 时按 `STREET`），再用 4 子步二阶弹簧回 0；平地严格为 `0.0`，首帧/`|deltaY| > 2.5` 瞬移直接归零。`ClientProxyState` 每客户端 tick 用重放 `posY` 更新、定义切换时 `reset()`；`ProxyModelRenderer` 在模型旋转前叠加世界 Y 偏移，`CameraMixin` 在第一/第三人称相机锚点叠加同一偏移，仅对 GROUND 代理生效，AIR 与步行玩家恒为 0。服务端权威位置、碰撞盒与 AI 路径完全不变。

## 验证

新增/更新测试：

- `GroundScanTest`：2.0 格与 1.5 格墙的埋藏面不再成为支撑；1.0 暴露台阶与站在 1.0 台阶上看 2.0 阶梯列仍返回正确顶面；`highestExposedSupportTop`（服务端 probe 实际调用的 helper）同样拒绝埋藏面、保留相邻暴露台阶与真阶梯。
- `GroundStepDriveSimulationTest`：`OFFROAD` 在 2.0/1.5 格墙、墙脚 0.0625/0.125/0.5 台层、低/中/满速、0°/30° 斜撞全部被阻挡且 `maxY <= 1.02`；真正的 1.0 台阶与 1.0→2.0 水平阶梯在低速/满速下仍无伤害通过。
- `GroundSuspensionDynamicsTest`：1.0 台阶 snap 产生明显压缩且不越过行程、平顺回弹收敛；`OFFROAD` 每 tick 行程变化占自身行程比例低于 `STREET`，`STREET` 低于 `RACE`；姿态弹簧带 7°/tick 上限、无发散；3 cm 常规贴地不触发冲量。
- `GroundPhysicsSolverTest`：地形 attitude 弹簧 20 tick 内收敛到真实坡度，逐 tick 增量 ≤ 7°；`RACE` 姿态跟随比例高于 `STREET`，`STREET` 高于 `OFFROAD`。
- `GroundTelemetrySmootherTest`：悬挂行程首 tick 仅按 `0.26` 逼近，速度通道仍为 `0.45`，持续 tick 后稳定收敛。
- `GroundVisualSuspensionTest`：平地 60 tick 严格 `0.0`；跨 1.0 台阶首帧渲染跳变仅 0.35 格（远小于 1.0）且 60 tick 内收敛、不越行程；`OFFROAD` 首帧吸收量大于 `STREET` 大于 `RACE`，回弹时间从长到短；1.0 下落上抬不超过 `maxRise`；`|deltaY| > 2.5` 瞬移立即归零；partial tick 线性插值；profile 切换与缺失 `groundConfig` 的 `STREET` 兜底不发散。
- 既有 P6-11/P6-12/P6-13 全量回归保持通过。

性能与构建：

```text
[p6-1-ground-bench] GroundPhysicsSolver x100 n=200 min=0.087 avg=0.127 p50=0.103 p95=0.219 p99=0.452 max=1.330 ms/tick
[p6-1-ground-bench] per-instance avg=0.0013 ms/tick
```

```text
docsCheck OK (version=26.48.99+26.2, active_docs=6)
verifyReleaseJar OK: flymetothemcoo-26.48.99+26.2-standalone.jar (28 required entries, no HiOre/models/retired probes)
verifyApiJar OK: flymetothemcoo-api-26.48.99+26.2.jar (42868 bytes, pure Java, licenses bundled)
BUILD SUCCESSFUL
```

全量 `test docsCheck build --offline` 通过（`--rerun-tasks` 强制重跑，131 个测试套件 / 777 个用例，0 failure / 0 error / 0 skipped）。未运行 `runClient`（本轮不接受实机截图验收；行为由上述端到端 40–160 tick 仿真与弹簧动力学/纯视觉吸震单测覆盖）。