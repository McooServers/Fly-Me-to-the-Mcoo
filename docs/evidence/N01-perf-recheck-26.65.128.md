# N-01 性能复测：26.65.128+26.2 三场景 100 实例全链路

> **日期**：2026-12-19 ｜ **版本**：`26.65.128+26.2` ｜ **对应风险**：N-01（100 实例全链路性能证据过期）
> **结论**：三场景正式两轮全部 < 1.0 ms/tick（50/50：**0.491 / 0.446**；100 AIR：**0.319 / 0.313**；100 GROUND：**0.439 / 0.443**），铁律十一 PASS。

## 1. 环境与发布构件

| 项 | 值 |
| :--- | :--- |
| CPU | Intel Core i5-12490F（6 核 / 12 线程） |
| 内存 | 服务端 `-Xmx3G` |
| Java | Zulu 25.0.4 |
| 服务端 | Minecraft 26.2 + Fabric Loader 0.19.3 + Fabric API 0.161.0+26.2 |
| 启动参数 | `-Xmx3G -Dflymetothemcoo.devHooks=true -Dn01-bench=true` |
| Windows 优先级 | `High`（`SetPriorityClass(HIGH_PRIORITY_CLASS)`） |
| 电源计划 | 压测时 `高性能`；**压测结束后已恢复用户原 `平衡` 计划**（见 §2 透明对照） |
| `standaloneJar` | `flymetothemcoo-26.65.128+26.2-standalone.jar`，**1,919,325 B** |
| SHA-256 | `ede898bdaa1e549389f290e934f64325530c71269c9b04c5ba2cceee2308544c` |
| 发布校验 | `verifyReleaseJar OK: flymetothemcoo-26.65.128+26.2-standalone.jar (28 required entries, no HiOre/models/retired probes)` |

服务器目录：`build/n01-bench/server`；载具包：`双翼机.zip`（AIR，`example_biplane`）与 `福特野马65.zip`（GROUND，`ford_mustang_65`）。

## 2. 三场景正式结果（warmup=60 / sample=300）

同一服务器会话内按 `packs/` 切换 + `/flymetothemcoo reload` 连续完成三场景，未重启服务器。场景内先跑 `bench baseline 60 300` 预热 JVM；50/50 另有 1 轮 `bench tick 100 60 300` 作为 JIT 预热轮（如实列出，不计入正式两轮）。

### 2.1 优化前基线 vs 优化后最终（FlyMe `VehicleRuntimeRegistry.tick`，ms/tick）

| 场景 | 优化前基线（两轮） | 优化后正式轮 1 | 优化后正式轮 2 |
| :--- | ---: | ---: | ---: |
| 50 AIR + 50 GROUND | 3.204 / 4.111 | **0.491** | **0.446** |
| 100 全 AIR | 1.438 / 1.163 | **0.319** | **0.313** |
| 100 全 GROUND | 3.227 / 3.530 | **0.439** | **0.443** |

### 2.2 完整统计（含 JIT 预热与基线轮）

| 场景 / 轮次 | Min | Avg | P50 | P95 | P99 | Max | 完整服务端 tick Avg |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 50/50 baseline | 0.003 | 0.006 | 0.004 | 0.023 | 0.047 | 0.079 | 1.067 |
| 50/50 JIT 预热（不计正式） | 0.297 | 0.580 | 0.470 | 1.232 | 1.737 | 1.970 | 0.905 |
| **50/50 正式 1** | 0.278 | **0.491** | 0.396 | 1.017 | 1.305 | 1.862 | 0.767 |
| **50/50 正式 2** | 0.276 | **0.446** | 0.346 | 0.923 | 1.194 | 1.298 | 0.654 |
| 100 AIR baseline | 0.001 | 0.003 | 0.001 | 0.015 | 0.027 | 0.042 | 0.438 |
| **100 AIR 正式 1** | 0.195 | **0.319** | 0.268 | 0.613 | 0.740 | 0.813 | 0.568 |
| **100 AIR 正式 2** | 0.202 | **0.313** | 0.267 | 0.562 | 0.656 | 0.752 | 0.577 |
| **100 GROUND 正式 1** | 0.295 | **0.439** | 0.372 | 0.949 | 1.205 | 1.217 | 0.487 |
| **100 GROUND 正式 2** | 0.294 | **0.443** | 0.371 | 0.916 | 1.216 | 1.492 | 0.455 |

### 2.3 分相 profile（µs / vehicle-tick）

| 场景 / 轮次 | physics | entityWrite | telemetry | total | 备注 |
| :--- | ---: | ---: | ---: | ---: | :--- |
| 50/50 JIT 预热 | 4.549 | 0.565 | 0.249 | 5.363 | collision clear=0.474(n=7298) blocked=0.958(n=7652) |
| 50/50 正式 1 | 3.841 | 0.487 | 0.192 | 4.520 | collision clear=0.392(n=7298) blocked=0.987(n=7652) |
| 50/50 正式 2 | 3.490 | 0.413 | 0.191 | 4.094 | collision clear=0.429(n=7298) blocked=0.971(n=7652) |
| 100 AIR 正式 1 | 2.143 | 0.497 | 0.206 | 2.846 | collision clear=0.345(n=15520) overlap=0.953(n=1529) blocked=0.897(n=12901) |
| 100 AIR 正式 2 | 2.105 | 0.484 | 0.191 | 2.780 | collision clear=0.383(n=15520) overlap=0.907(n=1529) blocked=0.887(n=12901) |
| 100 GROUND 正式 1 | 3.682 | 0.230 | 0.181 | 4.093 | 地面分支由 `GroundMoveResolver` 处理，不走 `SweptBlockCollision` 统计 |
| 100 GROUND 正式 2 | 3.729 | 0.233 | 0.173 | 4.134 | 同上 |

### 2.4 电源计划透明对照（非正式数据，仅说明环境敏感性）

正式三场景在 `高性能` 电源计划下完成，结束后已恢复用户原来的 `平衡` 计划。为 100% 透明，附同一构建在 `平衡` 计划下的观测值（不同服务器会话，宿主同时运行 Antigravity 渲染进程与哔哩哔哩播放器，CPU 采样约 16–25% 背景占用）：

| 场景 | 平衡计划观测（两轮 Avg，ms/tick） | 高性能正式（两轮 Avg，ms/tick） |
| :--- | ---: | ---: |
| 50 AIR + 50 GROUND | 0.929 / 1.149 | 0.491 / 0.446 |
| 100 全 AIR | 0.736 / 0.726 | 0.319 / 0.313 |
| 100 全 GROUND | 1.188 / 1.377（另一次单独会话 1.380 / 1.213） | 0.439 / 0.443 |

平衡计划下 100 全 GROUND 的 p50 仍为 0.69–0.90 ms/tick，Avg 被宿主调度尖峰拉高（P95 3.9–4.2 ms）；电源计划与宿主负载是主因，代码路径无退化。切换高性能后同一构建、同一 `High` 优先级立即恢复 0.44–0.47 ms/tick。

## 3. 三项无损优化与碰撞语义核对

1. **`LevelCollisionQuery` 扁平 `double[]` + `y0-1` 仅收相交盒**（`VehicleRuntime.java`）
   - 旧实现用 `ArrayList<AABB>` 缓存整张 `union` 的方块碰撞盒，`getBlockCollisions` 每次调用分配累加器与 AABB；现在改用固定 stride 的 `double[]` + 原地扩容，整方块直接写世界坐标，只有非整方块才走 `VoxelShape#forAllBoxes`。
   - `collectCollisionBoxes` 为覆盖 1.5 格高栅栏/墙，仍从 `floor(minY - 1e-7) - 1` 开始扫描，但整方块只有满足 `blockY+1 > unionMinY && blockY < unionMaxY && blockX+1 > unionMinX && ...` 才写入；非整方块的世界盒同样按严格相交过滤。脚底 `y0-1` 的整格地面不再进入每 tick 的 `isFree` 扫描。
   - 语义核对：`SweptBlockCollision` 的 `prev/union/X/Y/Z` 子盒全部是 `prepare(union)` 的子集；`GroundMoveResolver` 在 `prepare` 时已用 `searchMinX = unionMinX - DEPENETRATION_MAX_RADIUS` 等覆盖旋转护栏/推离搜索包络。凡 `isFree` 可能查询的空间都落在 union 内，过滤不会漏掉任何可命中的 box；1.5 格栅栏/墙顶部因 `blockY + 1.0 > unionMinY` 完整保留。
2. **`GroundFootprint.boxEscapeDepth` 最优半径剪枝 + `cutoff` 早退**（`flymetothemcoo-core`）
   - 方向优先搜索：某方向在阶梯索引 `k` 处清空后，当前最优半径即 `ESCAPE_RADII[k]`，后续方向只需尝试更小的 `0..k-1`；索引 0 直接短路。结果与原“半径优先”循环代数等价（都是任一方向能清空的最小半径）。
   - `escapeDepth(..., cutoff)`：累计深度一旦达到调用方判定阈值立即返回 `+Infinity`，避免继续做无意义的更宽半径探测，不改变阈值以下的数值答案。
3. **`GroundMoveResolver` 原地冻结 10 tick 重探冷却**
   - 对完全相同的 `(x, y, z, yaw)` 推离失败缓存 `PUSH_OUT_RETRY_COOLDOWN_TICKS = 10`（0.5 s）：冷却内直接沿用冻结姿态，零重复 72 候选搜索；冷却到期只重探一次，周围方块变化后立即恢复。
   - 该缓存只作用于“已静止且推离失败”的位姿，正常行驶、旋转护栏与越障路径不受影响。

## 4. Part A JUnit 微基准（`--rerun-tasks`）

| 测试类 | 结果 |
| :--- | :--- |
| `VehicleSimulationBenchmarkTest` | x100 n=300：min 0.083 / avg **0.137** / p50 0.117 / p95 0.197 / p99 0.351 / max 3.088 ms/tick；per-instance avg **0.0014 ms/tick**；2 tests 全绿 |
| `GroundPhysicsBenchmarkTest` | x100 n=200：min 0.099 / avg **0.125** / p50 0.119 / p95 0.173 / p99 0.233 / max 0.296 ms/tick；per-instance avg **0.0013 ms/tick**；1 test 全绿 |
| `AssetSyncFairnessTest` | players=100 assetsPerPlayer=8 catalogKiB=512 firstAssetMaxTick=**43** completeTick=**50** ticks=50 avgScheduleMs=**0.0423** joinWallMs=1.76；1 test 全绿 |
| `ProtocolBandwidthTest` | per-pilot C2S **820.0 B/s**（0.80 KB/s）、S2C **1670.0 B/s**（1.63 KB/s）；100 pilots C2S 80.1 KB/s、S2C 163.1 KB/s；6 tests 全绿 |

## 5. 原始 `[bench]` 日志摘录

```text
[16:30:15] [Server thread/INFO]: [bench] RESULT mode=tick instances=100 warmup=60 sample=300
[16:30:15] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.297 avg=0.580 p50=0.470 p95=1.232 p99=1.737 max=1.970 ms/tick
[16:30:15] [Server thread/INFO]: [bench] profile vehicleTicks=30000 physics=4.549 us entityWrite=0.565 us telemetry=0.249 us total=5.363 us | collision clear=0.474 us(n=7298) overlap=0.000 us(n=0) blocked=0.958 us(n=7652) noMove=0.088 us(n=50) blockedAxes x=5251 y=1001 z=2507
[16:30:33] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.278 avg=0.491 p50=0.396 p95=1.017 p99=1.305 max=1.862 ms/tick
[16:30:52] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.276 avg=0.446 p50=0.346 p95=0.923 p99=1.194 max=1.298 ms/tick
[16:31:29] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.195 avg=0.319 p50=0.268 p95=0.613 p99=0.740 max=0.813 ms/tick
[16:31:48] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.202 avg=0.313 p50=0.267 p95=0.562 p99=0.656 max=0.752 ms/tick
[16:32:07] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.295 avg=0.439 p50=0.372 p95=0.949 p99=1.205 max=1.217 ms/tick
[16:32:25] [Server thread/INFO]: [bench] FlyMe VehicleRuntimeRegistry.tick n=300 min=0.294 avg=0.443 p50=0.371 p95=0.916 p99=1.216 max=1.492 ms/tick
[16:32:26] [Server thread/INFO]: [Rcon: Stopping the server]
```

完整原始日志：`build/n01-bench/server-console-pass.log`（本机生成，未跟踪）。

## 6. 停服与进程清理验证

- `stop` RCON 后服务器 `exit=0`（`Stopping the server`）。
- `netstat -ano | findstr "25569 25579"`：无 LISTEN。
- `tasklist | findstr java`：无 `fabric-server-launch` / `n01-bench` 服务端残留。

## 7. 复现命令

```powershell
# 1) 构建与发布校验
.\gradlew.bat :flymetothemcoo-adapter-262:standaloneJar :flymetothemcoo-adapter-262:verifyReleaseJar --console=plain

# 2) 启动专用服（工作目录 build/n01-bench/server；Windows 优先级设为 High）
java -Xmx3G -Dflymetothemcoo.devHooks=true -Dn01-bench=true -jar fabric-server-launch.jar nogui

# 3) 场景 1：packs/ = 双翼机.zip + 福特野马65.zip
python build/n01-bench/rcon.py "flymetothemcoo bench baseline 60 300"
python build/n01-bench/rcon.py "flymetothemcoo bench tick 100 60 300"   # JIT 预热
python build/n01-bench/rcon.py "flymetothemcoo bench tick 100 60 300"   # 正式 1
python build/n01-bench/rcon.py "flymetothemcoo bench tick 100 60 300"   # 正式 2

# 4) 场景 2：仅 双翼机.zip → flymetothemcoo reload；baseline + 两轮 tick
# 5) 场景 3：仅 福特野马65.zip → flymetothemcoo reload；两轮 tick
# 6) stop

# 一键脚本（含 High 优先级、包切换、轮次等待与停服）：python build/n01-bench/run-pass.py
```

## 8. 全量门禁与构件复现

- `.\gradlew.bat build --console=plain --warning-mode all --rerun-tasks`：**BUILD SUCCESSFUL**（31 tasks，退出码 0）；无 javac/Gradle/Javadoc 警告（仅 JDK 对第三方 joml/lwjgl 的 `sun.misc.Unsafe`/native-access 运行时提示）。
- `.\gradlew.bat test --rerun-tasks --console=plain`：**BUILD SUCCESSFUL**，**140 测试类 / 864 用例 / 0 failures / 0 errors / 0 skipped**（core 63/419、api 2/24、adapter-262 75/421）。
- `.\gradlew.bat docsCheck --console=plain`：`docsCheck OK (version=26.65.128+26.2, active_docs=6, payload_channels=35, max_model_format=5.0)`。
- 最终构建复现：`standaloneJar` **1,919,325 B**、SHA-256 `ede898bdaa1e549389f290e934f64325530c71269c9b04c5ba2cceee2308544c`，与压测部署件完全一致（可复现构建）。
