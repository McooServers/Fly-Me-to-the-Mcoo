# P6-12 高速撞墙/贴墙转向卡进方块边缘无法脱困修复（26.48.97+26.2）

- **日期**：2026-12-15
- **版本**：`26.48.97+26.2`（修复数 +1）
- **范围**：`flymetothemcoo-core` 地面水平移动求解（`GroundMoveResolver`）及其回归测试。
- **报告来源**：真实服务器试驾反馈——“速度太快貌似会把碰撞箱卡进方块一点，导致车被卡住开不出来，要收纳之后重新召唤”。

## 现象

1. 高速撞上半砖/雪片/草路紧邻的 1–2 格高墙时，车头会先扫进方块内部一点，下一 tick 起无法前进。
2. 紧贴墙面转向（原地微调、漂移甩尾）后，长车身前/后子盒被扫进墙体 0.02–0.25 格；随后按 `W` 或 `S` 都被双轴锁死，速度反复归零。
3. 撞击后速度被清零的静止载具即使按住油门也不再移动：求解器把“无位移”直接早退，卡在方块里的车永远不会被推出。
4. 只能通过收纳再重新召唤摆脱，属于明确的不可恢复状态。

## 根因（四处联锁缺陷）

### A. `lowTop` 低台阶分支未校验上方高墙

`GroundMoveResolver` 的低台阶尾悬扫掠分支只要目标足迹内存在任意高度在
`(cursorY, cursorY + stepHeight + 0.02]` 的低面（半砖、雪片、地毯、草路），就直接接受整段子步位移，完全没有检查上方 `(cursorY + stepHeight + 0.02, boxMaxY]` 是否被 1–2 格高墙占据。高速撞向“墙脚带低面”的障碍时，车身因此被推进墙内。

### B. 贴墙转向把长车身扫进方块

`GroundPhysicsSolver.step(...)` 在 `GroundMoveResolver.resolve(...)` 之前更新 `yaw`。4.75–5.87 格长的车身紧贴墙面转动 2°–5° 即可让前/后子盒与墙体产生 `0.02–0.25` 格重叠；下一 tick 的起始碰撞盒已不自由。

### C. 缺少自动最小平移推离，且脱困只允许倒车

起始碰撞盒与方块重叠时，逐轴滑墙因 `allFree == false` 同时锁死 X/Z；原有脱困分支仅允许 `targetOverlap < startOverlap` 或“同重叠数且倒车方向”，车尾/侧向卡住时前进与倒车都不被接受，形成双轴死锁。静止且速度被撞墙清零的载具又被 `horizontalDistance < MOVE_EPSILON` 早退挡在脱困逻辑之外。

### D. 高速子步缺乏二分贴边停靠

36 m/s（1.8 格/tick）在 0.35 格子步上撞墙时，直接停在上一子步可能距墙近 0.35 格；低速蹭墙又可能留下亚毫米级穿透，与转向抖动叠加后形成边界卡死。

## 修复

`flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/GroundMoveResolver.java`：

1. **低台阶分支增加上方高墙校验（A）**：只有目标足迹在
   `cursorY + stepHeight + STEP_TOLERANCE .. boxMaxY` 区间内全部 `allFree`，才允许整段低台阶扫掠放行；若上方存在高墙，则先把碰撞盒抬到低台阶顶并重试一次 `GroundStepResolver`（保证 28 m/s 的 0.5→1.0 连续阶梯仍同 tick 通过），再退回二分贴边，绝不再借低面穿墙。
2. **最小平移自动推离（C）**：起始碰撞盒与方块重叠、且本 tick 位移不能自行减少重叠时，按 8 个世界方向（`±X`、`±Z`、四组 45° 对角）+ 车身局部 `±forward`、`±right` 共 12 个方向，在 `0.04 / 0.10 / 0.20 / 0.35 / 0.55 / 0.80` 格半径阶梯上搜索最近自由位置（最大 0.85 格，附加 0.01 格余量），推离速度不计入 `blockedSpeedMps`，不造成碰撞伤害；推离后本 tick 继续解析玩家输入。静止分支先用 Stage 0 扫掠快路径排除正常平地，仅对“静止但卡墙”的载具执行推离，未重叠行驶零额外开销。
3. **撞墙子步 3 次二分贴边（D）**：受阻子步在逐轴滑墙前，从自由游标向受阻目标做 3 次二分（精度约 0.35 / 8 ≈ 0.04 格），推进到紧贴墙外侧的安全点再执行 X/Z 滑墙。
4. **双向脱困回退（C）**：既有重叠子步的放行条件改为“目标重叠子盒数不增加”（`targetOverlap <= startOverlap`），不再只允许倒车；前端卡住可倒车、后端卡住可前进、侧面卡住可侧滑，任何方向都不会双轴死锁。
5. `flymetothemcoo-adapter-262` 的 `VehicleRuntime.resolveGroundMove` 无需改契约：既有 `moved || blocked || stepped || positionDiffers` 写回条件已覆盖静止推离结果。

## 验证

### 自动化测试

- `GroundMoveResolverTest`（新增 4 个、共 11 个）：
  - `lowStepBranchNeverSweepsThroughARealWall`：0.125 雪片 + 1.0/2.0 墙，车头始终停在墙外且 `y` 不抬升；
  - `halfSlabLadderStillClimbsTheWallOneStepAbove`：0.5 半砖紧邻 1.0 墙时仍在本 tick 爬到 1.0 顶；
  - `minimumPushOutFreesAnEmbeddedNoseAtEveryDepth`：前保险杠嵌入 0.08/0.25/0.50 格，单 tick 推离至完全自由、`blocked=false`、`blockedSpeedMps=0`，随后可正常倒车；
  - `minimumPushOutFreesEmbeddedTailAndSide`：车尾/车侧嵌入墙体可推离并继续前进/沿墙滑行。
- `GroundStepDriveSimulationTest`（新增 2 个、共 26 个）：
  - `fullSpeedWallHitsStopFlushAndReverseAway`：RACE 36 m/s 与 STREET 28 m/s 正面/30° 撞击 1.0/2.0 墙 20 tick，车头不进入墙外 `+0.10` 格，撞击仍计伤害；紧接 15 tick 带转向倒车全部退出墙体；
  - `streetFullSpeedNeverSweepsThroughAWallBehindASnowLayer`：28 m/s 冲“雪片 + 1.0/2.0 墙”，车身停在墙外，`y` 不超过雪片高度；
  - 既有 RACE/STREET/OFFROAD 半砖、连续半砖阶梯、整格、2.0 墙、45° 滑墙与低速/全速越障场景全部保持 0 伤害通过。
- `GroundPhysicsBenchmarkTest`：100 实例 + 多子盒 `GroundMoveResolver` 稳态三轮实测 **avg 0.112 / 0.126 / 0.140 ms/tick（p95 0.184–0.268 ms，n=200）**，低于 `1.0 ms/tick` 预算（上一轮 P6-11 为 0.181 ms/tick）。
- 全模块合计 **736 tests，0 failures / 0 errors / 0 skipped**。

### 构建检查

```powershell
.\gradlew.bat test docsCheck build --offline --console=plain
```

结果：`docsCheck OK (version=26.48.97+26.2, active_docs=6)`；`verifyReleaseJar OK: flymetothemcoo-26.48.97+26.2-standalone.jar`；`verifyApiJar OK: flymetothemcoo-api-26.48.97+26.2.jar`。