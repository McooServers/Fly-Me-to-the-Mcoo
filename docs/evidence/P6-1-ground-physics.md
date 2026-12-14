# P6-1 — 三剖面地面物理与台阶/地形贴合验证

- **日期**：2026-12-15
- **阶段**：Phase 6 / P6-1（`GroundPhysicsSolver` + `GroundStepResolver`）
- **版本**：`26.44.88+26.2`（本批次未提升 `mod_version`）
- **范围**：`flymetothemcoo-core` 纯 Java 地面物理；`flymetothemcoo-adapter-262` 的 `ground` 配置解析、四轮地形/摩擦/涉水采样与台阶碰撞集成。

## 1. 实现摘要

- 新增 `GroundProfile`、`GroundPhysicsConfig`、`GroundTerrainSample`、`GroundStateSnapshot`、`GroundPhysicsSolver`、`GroundStepResolver`。
- `VehicleInput` 增加 `handbrake`（旧构造器/工厂全部保留默认 `false`）；`VehiclePhysicsInput` 增加可选 `groundSample`（旧构造器缺省 `GroundTerrainSample.flat(groundY)`）。
- `VehicleDefinition` 增加 `groundPhysics()`；旧 GROUND 包无 `ground` 节自动回落 `STREET`，AIR 保持 `null`。
- `DefinitionLoader` 根键白名单增加 `"ground"`，由 `GroundSectionReader` 解析三剖面模板与逐字段覆盖；非法值抛 `GROUND_INVALID`，单包隔离。
- `VehiclePhysicsSolverRegistry` 以 `GroundPhysicsSolver` 替代 `GroundPlaceholderSolver`；旧占位实现与旧测试已移除，原有 AIR/控制/基准测试同步升级到新求解器。
- `VehicleRuntime`：`GROUND` 每 tick 采样脚下方块 `getFriction()` 与涉水状态；按 `wheelPositions` 变换到世界坐标做 4 点支撑高度采样；无人静止休眠复用采样（20 tick 复检），距最近玩家 >96 格回落单点采样；碰撞阶段对 `blockedX||blockedZ` 调用 `GroundStepResolver`。

## 2. 单元测试与验收矩阵

命令：

```text
./gradlew test
./gradlew compileJava compileClientJava
python tools/docs_check.py
```

新增/更新测试：

| 测试类 | 覆盖 |
| :--- | :--- |
| `GroundPhysicsConfigTest` | STREET/RACE/OFFROAD 全部默认值、4 轮默认位置、自定义覆盖、NaN/Infinity/越界/轮位数量拒绝 |
| `GroundPhysicsSolverTest` | 三剖面极速/加速度排序、脚刹、停稳切倒车、倒车反向转向、手刹漂移与松手无提速、冰面 vs 石头、OFFROAD 抗滑优于 RACE、四轮 Pitch/Roll 与 ≤7°/tick、动态俯仰/横滚符号、悬崖重力着陆、车轮积分与停车恒定、无驾驶员/无燃料切断驱动、手刹驻车 |
| `GroundStepResolverTest` | RACE 0.0 拒 0.5 格；STREET 0.5 过 0.5/拒 1.0；OFFROAD 1.0 过 1.0/拒 2.0；天花板净空拒绝；余弦弧限速到顶 |
| `GroundPhysicsBenchmarkTest` | 100 个活跃地面求解器 + 4 点地形 + 台阶逻辑，40 warmup + 200 采样 tick |
| `DefinitionLoaderGroundTest` | 旧 GROUND 无 `ground` 回落 STREET、AIR 为 null、三剖面、自定义字段/轮位、`GROUND_INVALID` 拒绝 |
| `AirPhysicsSolverTest` / `AdvancedControlsTest` / `VehicleSimulationBenchmarkTest` | 升级为 `GroundPhysicsSolver` 断言，原 AIR 行为与注册表选择不变 |

全仓库 `./gradlew test` 通过（含 api/core/adapter/mod 全部测试源集）。

## 3. 100 实例地面物理微基准

环境：Windows 11 Pro for Workstations，Java 25.0.4，Gradle 9.8.2 测试 JVM，`GroundPhysicsBenchmarkTest`，100 个 `GroundPhysicsSolver`（STREET/RACE/OFFROAD 轮换）各带 4 点坡面样本并每 tick 调用一次 `GroundStepResolver`，40 tick warmup + 200 tick 采样。

```text
[p6-1-ground-bench] GroundPhysicsSolver x100 n=200 min=0.050 avg=0.096 p50=0.094 p95=0.146 p99=0.207 max=0.310 ms/tick
[p6-1-ground-bench] per-instance avg=0.0010 ms/tick
```

结论：核心地面物理 + 4 点地形 + 台阶逻辑总计平均 **0.096 ms/tick**（100 实例），远低于任务预算 `1.0 ms/tick`；该数值不含真实世界的方块碰撞扫描，后者仅在 `VehicleRuntime` 碰撞/台阶路径按需触发。

## 4. 边界与后续

- 本批只验证纯核心与离线解析；`handbrake` 的网络按键映射、HUD/动画消费与实机驾驶手感受 P6-2 约定，尚未宣称实机通过。
- `GroundStepResolver` 依赖运行时的碰撞 `BlockProbe`；单测使用确定性测试双验证几何与净空判断。
- 未执行 `git commit` / `git push`。
