# P6-11 地面撞墙穿模与 0.5 越障上限修复（26.48.96+26.2）

- **日期**：2026-12-15
- **版本**：`26.48.96+26.2`（修复数 +1）
- **范围**：`flymetothemcoo-core` 地面物理、`flymetothemcoo-adapter-262` 代理实体地面碰撞路径、三款地面载具包重建、schema/spec/示例同步。
- **报告来源**：真实服务器实机截图与试驾反馈（RACE 赛道版野马无越障能力却直插 1 格草方块；STREET 野马 65 反而能爬上 1 格整块）。

## 现象

1. **无越障车扎进方块**：`RACE` 赛道版野马（`step_height = 0.0`）靠近 1 格高草方块边缘时直接开进去一半，前轮与车头插入方块内部，驾驶舱脚坑被草方块填满，而不是被挡在方块外侧。
2. **0.5 越障车跨 1 格墙**：福特野马 65（`STREET`，`step_height = 0.5`）能直接跨上 1 格高整块草方块，车头翘起压进 1 格台阶并爬上去。

## 根因（四处联锁缺陷）

### A. `VehicleRuntime.resolveGroundMove` 漏写回碰撞位置

`flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleRuntime.java` 原逻辑只在 `groundMoveResult.moved` 时调用 `solver.resolveCollision(...)`。当载具在第一个子步就撞到不可跨越方块时，`cursorX/cursorZ` 仍等于起始位置，`moved=false`，但 `solver.step(...)` 已经把 `solver.x/solver.z` 推进到 `nextX/nextZ` 且保留全部速度。结果：碰撞结果从未写回，车辆直接穿入方块；下一 tick 因 `OUTCOME_OVERLAPPING` 继续跳过写回，整台车越钻越深。

### B. `GroundPhysicsSolver.updateGroundContact` 向上瞬移爬墙

`flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/GroundPhysicsSolver.java` 的 `heightAboveSupport < -(stepHeight + CLIMB_MARGIN)` 分支中，`y <= supportY` 恒为真（车辆本来就低于支撑面），于是无条件执行 `y = supportY`，把低于墙顶的车直接瞬移到 1 格甚至 10 格高墙顶。同时 `CLIMB_MARGIN = 0.15` 过宽，使 `step_height = 0` 的车也能通过接触路径抬升 0.15 格。

### C. 四轮地形采样 `maxRise` 与轮高阈值过宽

`VehicleRuntime.sampleFourWheelTerrain` 使用 `maxRise = stepHeight + 0.6`；`GroundPhysicsSolver.sanitizeWheelHeights` 使用 `threshold = stepHeight + 0.6`。`RACE`（0.0）向上扫到 0.6，把半砖当可行车面；`STREET`（0.5）向上扫到 1.1，把 1 格整块当成前轮支撑面，导致车头提前翘成仰角、前轮高度被报成 `y + 1.0`，最终整车爬上 1 格墙。

### D. 方形实体 AABB 远短于车身

野马 `hitbox.width = 2.53`（缩进后半宽 1.215），而车身渲染长度 5.48（前保险杠 +2.74，前轮中心 +1.69）。只测中心方形 AABB 时，即使完全挡住，车头与整个前轮仍会先插进方块约 1.52 格，正好插到方向盘/脚坑位置。

## 修复

1. **碰撞写回（A）**：`resolveGroundMove` 在 `moved || blocked || stepped || 位置与 solver 目标存在偏差` 任一成立时调用 `solver.resolveCollision(...)`，首子步即被挡时也把车精确拉回未穿模坐标并按 `blockedX/blockedZ` 清零被阻挡轴速度。
2. **接触吸附（B）**：`CLIMB_MARGIN` 收紧为 `0.03`；当支撑面高于 `y + stepHeight + 0.03` 时绝不把 `y` 向上拉（保持当前高度并交给水平扫掠）；`resolveSupportHeight` 在所有轮位都超出 `stepHeight + 0.03` 时返回当前 `y`；`sanitizeWheelHeights` 阈值改为 `stepHeight + 0.03`。
3. **四轮采样（C）**：`sampleFourWheelTerrain` 的 `maxRise` 改为 `stepHeight + 0.05`：`RACE = 0.05`、`STREET = 0.55`、`OFFROAD = 1.05`；半砖/楼梯与整格仍可探测，超过越障高度的墙顶不会被当成轮下地面。
4. **多子盒纵列足迹（D）**：
   - `GroundPhysicsConfig` 新增 `body_length`（JSON `body_length`，`[0, 16]`，`0` = 自动推导 `max(|wheel.z|) × 2 + 2 × wheel_radius`）；`GroundSectionReader` 解析并在缺省时按包自身轮位推导。
   - 新增 `GroundFootprint`：按 yaw 沿前后轴展开最多 5 个重叠方形子盒（`span = bodyLength - width`，`N = min(5, max(2, ceil(span / (width × 0.75)) + 1))`）；`bodyLength <= width + 0.05` 退化为单中心盒，旧重载 100% 兼容。
   - `GroundMoveResolver` / `GroundStepResolver` 新增带 `yawDeg, bodyLength` 的重载：整 tick 先对所有子盒 union 做一次 `sweepProbe.isSweptClear` 与一次 `blockProbe.prepare`；目标位要求全部子盒 `isFree`；越障在联合足迹上找最高可越支撑面并检查所有子盒抬高后自由；受阻时逐轴贴墙滑行；起始位轻微重叠时允许倒车/减少重叠子盒数脱困，继续钻墙则严格阻挡并清零速度。
   - `GroundMoveResolver` 以 solver 已解析的 `nextY` 作为子步碰撞高度，避免四轮采样已把车抬到下一阶顶后仍用 `previousY` 拒绝下一阶。
   - 低台阶（`0 < stepTop - y <= stepHeight + tolerance`）的离开/悬空过渡按低台阶扫掠放行，不再把长车身尾部与台阶侧面的正常重叠计为全速撞墙伤害。
5. **三款地面包**：`tools/rebuild_ground_packs.py` 从 `report["world_bbox"]["size"][2] × scale` 写入精确车长：福特野马 65 = `5.48`、福特野马 65 赛道版 = `5.87`、侏罗纪公园吉普 = `4.75`；保留 `@9greenworks` CC-BY-4.0 署名、灯位、燃料表与居中 `seat.x`，同步安装至 `载具包/` 与 `flymetothemcoo-adapter-262/run/config/flymetothemcoo/packs/`。

## 验证

### 自动化测试

- `GroundMoveResolverTest`：长车身 5.40 在 1.0 墙/0.5 半砖前停住；旧单盒重载仍按 2.53 方形盒夹紧；STREET 0.5 台阶与 OFFROAD 1.0 整格可通过；STREET 1.0 墙不通过；45° 墙命中只挡 Z、X 轴切向滑行；轻微重叠倒车可脱困。
- `GroundStepResolverTest`：多子盒台阶必须所有子盒在抬高后自由，单个后方子盒受阻即拒绝。
- `GroundPhysicsSolverTest`：`supportY = y + 1.0` 且 `stepHeight = 0.5/0.0` 时 tick 后 `y` 不向上瞬移；RACE 对 0.5 半砖也不抬升。
- `GroundStepDriveSimulationTest`：RACE 40 tick 冲 1.0/0.5 障碍保持 `y = 0`、前保险杠不进入墙外 `+0.10`；STREET 低速 2 m/s 与全速 28 m/s 冲 1.0 墙不爬升；STREET 28 m/s 冲半砖与连续半砖阶梯 0 伤害；OFFROAD 21 m/s 冲 1.0 整格 0 伤害、2.0 墙被挡；45° 滑墙；撞墙后倒车 40 tick 退出。
- `GroundPhysicsBenchmarkTest`：100 实例 + 多子盒 `GroundMoveResolver` 稳态实测 **avg 0.181 ms/tick（p95 0.246 ms，n=200）**，远低于 `1.0 ms/tick` 预算。
- `GroundPacksEndToEndValidationTest`：三款真实包解析出 `bodyLength`（野马 > 5.0、吉普 > 4.3），燃料/署名/灯位/模型验证保持通过。
- `GroundPhysicsConfigTest` / `DefinitionLoaderGroundTest`：`body_length` 显式值、缺省自动推导、越界/负值 `GROUND_INVALID` 拒绝。

### 构建检查

```powershell
.\gradlew.bat test docsCheck build --offline --console=plain
```

结果：全模块测试 0 失败、0 跳过；`docsCheck OK (version=26.48.96+26.2, active_docs=6)`；`verifyApiJar OK`、`verifyReleaseJar OK`。
