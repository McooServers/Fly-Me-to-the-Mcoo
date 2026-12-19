# Fly Me to the Mcoo 全面健康度、目标达成与升级风险审计报告

> **审计日期**：2026-12-19 ｜ **目标版本**：`26.65.127+26.2`（整改后 `26.65.128+26.2`） ｜ **对比基线**：[health-audit-2026-12-14.md](health-audit-2026-12-14.md)（`26.44.83~26.44.86+26.2`）
> **审计性质**：严格只读审计。仓库工作区零修改（`git status --short` 为空），所有构建/单测均用 `--rerun-tasks` 强制重跑排除缓存假绿。

---

## 1. 执行摘要

### 1.1 总体健康度评分

**总体评分：75 / 100（B，较 2026-12-14 的 72/100 提升 +3 分）**

| 维度 | 2026-12-14 | 2026-12-19 | 变化 | 核心结论 |
| :--- | :---: | :---: | :---: | :--- |
| A 构建与测试 | 8.0 / 10 | **9.0 / 10** | +1.0 | `build --rerun-tasks` 0 Java/Gradle/Javadoc 警告；**137 类 / 842 用例全绿**（+62.7%）；仍缺运行时/客户端主类单测 |
| B 铁律合规 | 7.0 / 10 | **8.0 / 10** | +1.0 | 零 registry 污染、100% S2C `canSend` 门控、0 无界 `readUtf()`、tick/渲染异常均隔离；铁律九（SavedData）与铁律十一（性能证据）有缺口 |
| C 代码质量 | 7.0 / 10 | **6.0 / 10** | −1.0 | 非测试源码 `37,395 → 50,814` 行（+35.9%）；`VehicleRuntime`（+117%）、`VehicleRuntimeRegistry`（+95%）、`VehicleNetworking`（+60%）显著膨胀 |
| D 依赖与版本迁移 | 6.0 / 10 | **5.5 / 10** | −0.5 | MC import `411 → 465`（133 类）、Mixin `21 → 23`（35 注入）、`CameraMixin` 5 天改 7 次；`fabric-api >=0.153` 未经验证 |
| E 文档与事实源 | 5.0 / 10 | **6.0 / 10** | +1.0 | `AGENTS.md`/`REQUIREMENTS.md` 已同步 v4；但 `VEHICLE_PACK_SPEC.md` 出现字段级内部矛盾（模型格式、Payload 总表、SavedData） |
| F 仓库卫生 | 8.5 / 10 | **8.5 / 10** | 0 | `.gitignore` 完整、无密钥/个人路径、无 >1 MB 跟踪文件；`.git` 48 MB（loose 6,392 objects，可择机 `git gc`） |

### 1.2 项目目标达成总体结论

| 目标域 | 达成度 | 关键证据与缺口 |
| :--- | :---: | :--- |
| FR-01 ~ FR-14 功能需求 | **14 / 14 已实现** | 全部可追踪到代码；仅 FR-11（SavedData 版本/备份治理）与 FR-13（Sodium/Iris 为历史证据）存在工程缺口 |
| D1 ~ D17 架构决策 | **17 / 17 功能合规** | 全部满足；仅 D9 遗留无用解析字段 `destroy_confirm_seconds`，D12 按规范已作废 |
| Stage 0 ~ Phase 6 路线图 | **7 / 7 阶段完成** | P6-0 ~ P6-15、11 个本地载具包均齐备；`examples/` 仓库内仅 `droplet` 源码化（其余 3 个示例包仅 Release 附件） |
| API 1.0 ~ 1.7 生态目标 | **已完成并同步** | `FlyMeApi.API_VERSION = "1.7"`，Javadoc 0 警告，Flight/Ground 两篇 Wiki 均同步至 1.7 |
| 工程与长期维护目标 | **约 80%** | 存在 **4 项 P1 级风险**（性能证据过期、SavedData 漂移、规格内部矛盾、MC 26.x 升级面扩大）需在下一大阶段前收敛 |

### 1.3 最关键的 7 个风险

1. **N-01（P1）当前版本 100 实例全链路性能证据再次过期**：唯一全链路数据停留在 `26.44.86`（[R03-perf-fix-26.44.86.md](R03-perf-fix-26.44.86.md)），当前 `26.65.127` 新增了 P6-15 轮式转向/漂移、逐轮地形/轮胎采样、水损探测、旋翼总距与航天器起降程序，尚未重跑同口径专用服 100 实例压测。
2. **N-02（P1）SavedData 规格与实现字段级漂移 + 缺失版本校验与备份**：[VEHICLE_PACK_SPEC.md](../../VEHICLE_PACK_SPEC.md#L1513-L1527) 声称 `submittedCraft` 为 `list<string>`、v2 迁移记录 `event=store.migrate_craft_promoted` 且保存前轮转 `vehicles.dat.bak`；实际 [VehicleStore.java](../../flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/store/VehicleStore.java#L152-L291) 仍写 `craft` 材料数量表、`load()` 完全忽略 `schema_version`、且全仓零 `.bak` 备份逻辑。
3. **N-03（P1）`VEHICLE_PACK_SPEC.md` 存在多处内部与代码矛盾**：V5 矩阵（L32/L47）写“仅支持 4.0–4.10”，同文件 L211 与代码 `MAX_MODEL_FORMAT="5.0"`（[FlyMeToTheMcoo.java](../../flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/FlyMeToTheMcoo.java#L29)）却支持至 `5.0`；§6.2 Payload 总表仅记录 **23 / 35** 个通道（`proxy_model_render` 全文 0 命中）；页眉/页脚日期自相矛盾（`2026-12-18` vs `2026-12-15`）。
4. **N-04（P1）MC 26.x 升级冲击面持续扩大**：`net.minecraft.*` import 升至 **465 行 / 133 个独立类**、Mixin **23 个 / 35 处注入**；最脆弱的 `CameraMixin` 在 12-14 至 12-19 间被修改 **7 次**；`GuiRenderStateAccess` 仍靠反射读取 MC 私有字段 `guiRenderState`/`scissorStack`。
5. **N-05（P2）核心运行时与协议类快速膨胀**：`VehicleRuntime` 达 **1,647 行**（+117%）、`VehicleNetworking` **1,604 行**（+60%）、`ClientProxyStateRegistry` **1,216 行**（+44%）、`VehicleRuntimeRegistry` **967 行**（+95%），另新增 `GroundPhysicsSolver`（1,063 行）与 `GroundMoveResolver`（925 行）。
6. **N-06（P2）4,450 行纯业务逻辑滞留在 `adapter-262`**：41 个零 MC/Fabric 依赖的文件（如 `NativeShipProcedure`、`VehicleControlBuffer`、`VehicleRequestGate`、`CameraAttitudeMath`、`GarageViewLogic`）仍放在 `adapter-262`，未来新建 `adapter-263` 将面临双份维护与行为漂移。
7. **N-07（P2）`fabric-api` 最低版本下限 `>=0.153.0+26.2` 未经验证**：编译基线与本机缓存均为 `0.161.0+26.2`，项目使用 31 个 Fabric API 类（含 `PayloadTypeRegistry.registerLarge`、`HudElementRegistry`、`PictureInPictureRendererRegistry`、`FabricSoundInstance`），离线无法证明 0.153.0 具备全部符号。

---

## 2. 上轮审计（2026-12-14）R-01 ~ R-20 闭环复盘

- **完全闭环（9 项）**：R-01（服务端 tick 单载具异常隔离）、R-02（AGENTS/REQUIREMENTS 同步 v4）、R-05（目标生命周期类单测补齐）、R-06（HiOre 语义版本校验）、R-08（协议字符串上限，全仓 0 无界 `readUtf()`）、R-09（代理位姿收口至 `ProxyEntityController.applyPose`）、R-11（FR-13 IA 共存告警）、R-12（`ClientHello` 5 s 限频）、R-15（Gradle 10 `Task.project` 弃用清零）。
- **部分闭环 / 状态演变（4 项）**：
  - **R-03（性能实测）**：26.44.86 修复达标，但历经 21 个功能版本后证据再次过期（转为 **N-01**）。
  - **R-07（客户端渲染隔离与分配）**：异常隔离已通过 `RenderFailureGate` 完成；但 `DeferredRenderBuffer.submit` 每帧仍 `List.copyOf` + `new PoseStack()`，且无客户端 FPS/帧时间证据（转为 **N-10**）。
  - **R-10（上帝类拆分）**：`DefinitionLoader` 已拆降至 324 行；但 `AirPhysicsSolver` 升至 1,705 行，且 `VehicleRuntime`/`VehicleNetworking` 等成为新上帝类（转为 **N-05**）。
  - **R-16（`fabric-api` 下限）**：由 `*` 改为 `>=0.153.0+26.2` 并加了 `verifyReleaseJar` 断言，但与编译基线 `0.161.0` 脱节且未验证下限兼容（转为 **N-07**）。
- **仍未闭环（7 项）**：R-04（MC 升级面反而扩大，转为 **N-04**）、R-13（客户端缓存无全局配额，**N-08**）、R-14（D9 死字段与 legacy 版本常量，**N-13**）、R-17（示例包未全源码化，**N-11**）、R-18（HiOre 文档基线停留在 26.45.52，**N-11**）、R-19（`org.gradle.parallel=false` 无注释）、R-20（缺物理 golden-value 数值快照回归测试）。

---

## 3. 构建、单测与门禁检查

### 3.1 实跑结果

| 检查项 | 命令 | 结果 |
| :--- | :--- | :--- |
| 完整构建（禁缓存假绿） | `.\gradlew.bat build --console=plain --warning-mode all --rerun-tasks` | **BUILD SUCCESSFUL in 22s**（31/31 tasks）；**0 javac 警告**（`-Werror`）、**0 Gradle 弃用**、**0 Javadoc 警告** |
| 全量单测 | `.\gradlew.bat test --rerun-tasks --console=plain` | **BUILD SUCCESSFUL in 15s**；**137 测试类 / 842 用例 / 0 failures / 0 errors / 0 skipped**（4.63 s） |
| 文档门禁 | `.\gradlew.bat docsCheck --console=plain` | `docsCheck OK (version=26.65.127+26.2, active_docs=6)`（1 s） |
| 发布包校验 | `verifyReleaseJar` / `verifyApiJar` | standalone JAR **1,909,084 B**（+15.7%）、28 项必含条目通过；API JAR **54,033 B**（+67.4%）、纯 Java 合规 |

> 分模块测试统计：`core` 62 类 / 412 项（1.08 s）、`api` 2 类 / 24 项（0.08 s）、`adapter-262` 73 类 / 406 项（3.47 s）。源码 `@Test` 832 个，XML 842 个（差异来自参数化/动态测试展开）。全仓 0 `@Disabled`/`@Ignore`、0 `Thread.sleep`、0 `TODO/FIXME`、0 `printStackTrace`。

### 3.2 新增代码测试盲区与质量提示

- **Phase 6 & PR #2~#8 充分覆盖域**：`GroundPhysicsSolverTest`（33）、`GroundStepDriveSimulationTest`（31）、`AirPhysicsSolverTest`（27）、`CameraAttitudeMathTest`（22）、`ProtocolV3CodecTest`（22）、`LightEvaluatorTest`（21）、`GroundMoveResolverTest`（14）、`GroundControlProviderBridgeTest`（13）、`NativeShipProcedureTest`（9）等表现扎实。
- **核心高风险无同名测试盲区**：
  1. `VehicleRuntime`（1,647 行）— 航天/旋翼/地面运行时编排全汇聚于此，缺主路径集成单测。
  2. `VehicleRuntimeRegistry`（967 行）— C2S 输入路由、喇叭、轮式偏好、`scan` 自愈缺直接单测。
  3. `ClientProxyStateRegistry`（1,216 行）— 客户端状态/插值/音效/门/灯热点（近 60 提交 14 次），缺直接单测。
  4. `VehicleInputSender`（434 行）与 `VehicleEngineSoundController`（674 行）— 通道切换与 OGG 分层状态机缺单测。
- **慢机抖动风险（N-14）**：`GroundPhysicsBenchmarkTest`（`avgMs < 1.0`）、`AssetSyncFairnessTest`（`< 5.0 ms`）、`VehicleSimulationBenchmarkTest`（`< 5.0 ms`）在默认 `test` 任务中执行，低配 CI 可能偶发假红。

---

## 4. 12 条铁律合规与全量 Payload 安全审计

### 4.1 铁律合规速览

| 铁律 | 状态 | 关键结论 |
| :--- | :---: | :--- |
| 一 禁止污染同步 registry | ✅ | 全仓 0 服务端注册；代理仅原版 `HAPPY_GHAST`/`MINECART`；`SoundEvent.createVariableRangeEvent` 不注册 |
| 二 服务端权威 | ✅ | 17/17 C2S receiver 均 `context.server().execute(...)` 主线程执行 |
| 三 配置与载具包驱动 | ✅ | 主源码 0 硬编码载具 ID 分支；地面/灯光/音效全部包字段驱动 |
| 四 热加载隔离与原子切换 | ✅ | 逐包解析 + `PackReloadPlanner` 合并 + D13 清理；4 个 volatile 字段顺序写入存在极微读窗口（P3） |
| 五 版本隔离与模块边界 | ✅ | `core`/`api` 零 MC/Fabric/Gson/AWT/Swing，`api` 零 `core` 依赖 |
| 六 网络与安全 | ✅ | 35 个 `v4/*` 通道全部合规；**100% S2C（32 处 send）均位于 `canSend`（37 处）门控内**；0 处无界 `readUtf()` |
| 七 代理实体隔离与统一碰撞箱 | ✅ | 6 项代理锁完整；服务端位姿写入口收口在 `ProxyEntityController.applyPose` |
| 八 渲染兼容 | ✅ | 0 raw OpenGL；`VehicleLightRenderer`/`ShipPlumeRenderer`/`WingWakeRenderer` 均在 `RenderFailureGate` 兜底内 |
| 九 持久化单一事实源 | ⚠️ | `VehicleStore.load` 忽略 `schema_version`、无 `.bak` 备份、与规格字段漂移（**N-02**） |
| 十 故障隔离与可观测 | ✅ | `RuntimeTickIsolation`、`RenderFailureGate`、API Provider `RuntimeException\|LinkageError` 捕获均到位 |
| 十一 性能预算 | ⚠️ | 实测停留在 `26.44.86`，缺 `26.65.127` 全链路 100 实例与客户端帧时间数据（**N-01 / N-10**） |
| 十二 许可与文档边界 | ⚠️ | GPL/LGPL 边界干净；仅仓库根 `NOTICE` 未提及示例地面包所用 Polaris-Vehicle MIT 音频（包内 `CREDITS.txt` 有署名，P3） |

### 4.2 全量 Payload 盘点（35 个 = 17 C2S + 18 S2C）

较 2026-12-14 基线（20 个）新增 **15 个通道**（★）：
- **C2S（17 个）**：`client_hello`、`sync_request`、`gui_request`、`control`、`control_axes`、`control_rotor_axes`★、`control_rotor_collective`★、`control_spaceship_axes`、`control_spaceship_boost`★、`control_ship_program`★、`dismount`、`actuator_action`、`control_ground`★、`horn`★、`wheel_steering`★、`control_drift`★、`control_drift_pedals`★。
  - 安全审计全部通过：主线程执行、owner/pilot 校验、25 包/s 控制预算与 GUI/Actuator 令牌桶+去重、`Float.isFinite` 范围校验、`ProtocolStrings.readBounded` 有界读取。
- **S2C（18 个）**：`server_hello_ack`、`gui_state`、`manifest`、`asset_data`、`proxy_config`、`proxy_ground_config`★、`proxy_remove`、`proxy_telemetry`、`hud`、`pilot_telemetry`、`proxy_flight_limits`、`proxy_flight_params`★、`proxy_model_render`★、`proxy_sound_rev`★、`proxy_ground_telemetry`★、`rotor_status`★、`ship_program`★、`ship_throttle_cut`★。
  - 安全审计全部通过：100% `canSend` 门控；资产 `registerLarge` ≤ 8 MiB、Manifest ≤ 512 KiB。
- **文档缺口**：[VEHICLE_PACK_SPEC.md](../../VEHICLE_PACK_SPEC.md) §6.2 总表仅列 23 条、缺 12 条，其中 `proxy_model_render` 在全文 0 次提及。

---

## 5. 项目目标达成与事实源漂移检查

### 5.1 FR-01 ~ FR-14 & D1 ~ D17 核验摘要

- **FR-01 ~ FR-14**：全部 14 项已实现。重点偏差仅 2 项：
  - **FR-11（持久化）**：功能正常，但缺 `schema_version` 迁移分发与 `.bak` 保护（N-02）。
  - **FR-13（兼容与降级）**：IA 共存检测与降级已落地；Sodium/Iris 兼容仅有 Phase 5 历史日志，未在 26.65 复验。
- **D1 ~ D17**：17/17 功能合规（D12 已作废；D9 留有 `destroy_confirm_seconds` 遗留字段待清理）。
- **路线图**：Stage 0 + Phase 1 ~ Phase 6（含 P6-0 ~ P6-15）与 API 1.0 ~ 1.7 全部完成；11 个本地包齐备；仅仓库 `examples/` 尚未收录全部 4 个示例包源码（目前仅 `droplet`）。

### 5.2 文档事实源漂移清单（`docsCheck` 盲区）

| 严重度 | 文档与位置 | 漂移事实 |
| :---: | :--- | :--- |
| **P1** | [VEHICLE_PACK_SPEC.md](../../VEHICLE_PACK_SPEC.md#L32) / L47 vs L211 | V5 矩阵称模型格式上限 `4.10`，同文件 L211 与代码 `MAX_MODEL_FORMAT="5.0"` 矛盾 |
| **P1** | [VEHICLE_PACK_SPEC.md](../../VEHICLE_PACK_SPEC.md#L1513-L1517) | 规格写 `submittedCraft`（`list<string>`）与 `migrate_craft_promoted`；代码写 `craft` 材料数量表且无该迁移事件 |
| **P1** | [VEHICLE_PACK_SPEC.md](../../VEHICLE_PACK_SPEC.md#L1527) | 规格承诺 `vehicles.dat.bak` 轮转与损坏禁覆盖；代码零实现 |
| **P2** | [VEHICLE_PACK_SPEC.md](../../VEHICLE_PACK_SPEC.md) §6.2 | Payload 总表仅 23/35 条；`proxy_model_render` 全文未提及 |
| **P2** | [GUI_DESIGN_MAPPING.md](../../GUI_DESIGN_MAPPING.md#L3) / [HIORE_MODEL_PREVIEW.md](../../HIORE_MODEL_PREVIEW.md#L3) | 头部仍以 HiOre `26.45.52+26.2` 为基线（实际依赖 `26.53.62+26.2`） |
| **P2** | `fabric.mod.json` / `README.md` vs `build.gradle` | 声明最低 `fabric-api >=0.153.0+26.2`，编译基线 `0.161.0+26.2` 未验证下限 |
| **P3** | `VEHICLE_PACK_SPEC.md:3,1707` / `DefinitionLoader.java:40` / `FlyMeToTheMcoo.java:23,32` | 页眉 `2026-12-18` vs 页脚 `2026-12-15`；注释写 `v1/v2/v3` 漏 `v4`；legacy 版本常量未删 |


---

## 6. 代码质量、架构膨胀与仓库卫生

### 6.1 模块代码规模对比（非测试 Java）

| 模块 | 2026-12-14（文件/行） | 2026-12-19（文件/行） | 增幅 |
| :--- | ---: | ---: | :--- |
| `flymetothemcoo-core` | 84 / 10,150 | **109 / 15,229** | +25 文件 / +5,079 行（+50.0%） |
| `flymetothemcoo-api` | 15 / 1,408 | **24 / 3,245** | +9 文件 / +1,837 行（+130.5%） |
| `flymetothemcoo-adapter-262` | 139 / 25,837 | **157 / 32,340**（main 15,264 + client 17,076） | +18 文件 / +6,503 行（+25.2%） |
| **合计（非测试）** | **238 / 37,395** | **290 / 50,814** | **+52 文件 / +13,419 行（+35.9%）** |
| **测试代码** | 85 类 / 12,255 行 | **137 类 / 23,374 行** | +52 类 / +11,119 行（+90.7%） |

### 6.2 膨胀最严重的源文件（Top 12）

| 排名 | 文件 | 当前行数 | 对比 12-14 |
| ---: | :--- | ---: | :--- |
| 1 | `core/.../physics/AirPhysicsSolver.java` | **1,705** | 1,588（+7.4%） |
| 2 | `adapter-262/.../server/VehicleRuntime.java` | **1,647** | 758（**+117.3%**，近 60 提交改 25 次，第一代码热点） |
| 3 | `adapter-262/.../VehicleNetworking.java` | **1,604** | 1,004（**+59.8%**，承载 28 个 payload/codec） |
| 4 | `adapter-262/.../client/state/ClientProxyStateRegistry.java` | **1,216** | 844（**+44.1%**，近 60 提交改 14 次） |
| 5 | `core/.../physics/GroundPhysicsSolver.java` | **1,063** | 新增（P6-1 ~ P6-15） |
| 6 | `adapter-262/.../server/VehicleRuntimeRegistry.java` | **967** | 496（**+95.0%**） |
| 7 | `core/.../physics/GroundMoveResolver.java` | **925** | 新增（P6-6 ~ P6-14） |
| 8 | `adapter-262/.../server/VehicleService.java` | 814 | 790（+3.0%） |
| 9 | `adapter-262/.../net/VehicleProtocol.java` | 813 | 786（+3.4%） |
| 10 | `adapter-262/.../client/net/ClientModelCache.java` | 766 | 766（0%） |
| 11 | `adapter-262/.../server/ProxyEntityController.java` | 726 | 705（+3.0%） |
| 12 | `adapter-262/.../client/state/VehicleEngineSoundController.java` | **674** | 新增/膨胀（多档 OGG + rev 轰鸣） |

> 其余亮点：`FlyMeApi.java` 达 **653 行**（47 个 public 静态方法）；`TODO/FIXME` 与 `printStackTrace` 均为 0；近 60 次提交中 `fix` 占比由 40% 降至 **28.3%**。

### 6.3 仓库卫生

- `git ls-files`：**640** 个文件；`.gitignore` 完整覆盖 `build/`、`run/`、`logs/`、`.gradle/`、`.arts/`、`.codeartsdoer/`、`.research/`、`.security/`、`载具包/`；无密钥/个人绝对路径泄漏；跟踪文件无 >1 MB 项（最大 656 KB 证据截图）。
- `.git` 体积 **48 MB**（loose objects 6,392 个 / 33.96 MiB），建议择机执行 `git gc` 收敛。

---

## 7. 长期维护与版本升级风险深度排查

### 7.1 Minecraft 26.x 升级与未来 `adapter-<ver>` 跨版本风险

| 指标 | 2026-12-14 | 2026-12-19 | 趋势 |
| :--- | ---: | ---: | :--- |
| `import net.minecraft.*` | 411 行 / 120 类 | **465 行 / 133 类** | +13.1% / +10.8% |
| `import net.fabricmc.*` | 58 行 | **66 行（31 类）** | +13.8% |
| Mixin 类 / 注入注解 | 21 / 33 | **23 / 35** | 新增 `LivingEntityDamageMixin`、`VehicleEntityDamageMixin`（P6-4） |
| `import dev.hiore.*` | ~100+ | **175 行（26 文件）** | 全为公开包 |
| 反射与 AccessWidener | 1 处反射 / 3 条 AW | **同前** | `GuiRenderStateAccess` 反射私有 `guiRenderState`/`scissorStack`；AW 开放 `RenderType.create`、`RenderPipelines.MATRICES_FOG_SNIPPET`/`register` |

**最脆弱的 5 个 MC 升级单点**：
1. `CameraMixin`（5 处注入、**12-14 后修改 7 次**）— MC 相机内部实现细节；
2. `GameRendererMixin`（`bobHurt` 长签名，12-14 后改 2 次）；
3. `EntityDimensionsMixin`（`getDimensions`/`positionRider` 座位计算）；
4. `LivingEntityRendererMixin`（`extractRenderState`/`setupRotations`）；
5. `EntityOldPosMixin` / `EntityInterpolationMixin`（26.2 新增插值与双旧位置字段语义）+ `GuiRenderStateAccess`（反射 MC 私有 GUI 栈）。

**跨版本双份维护隐患（N-06）**：
- `adapter-262` 中有 **41 个完全不 import MC/Fabric/slf4j 的纯逻辑文件（共 4,450 行）**，典型包括 `NativeShipProcedure`（178）、`VehicleControlBuffer`（136）、`VehicleRequestGate`（112）、`CameraAttitudeMath`（274）、`GarageViewLogic`（314）以及部分 `bbmodel` 数学与 GUI 布局计算。未来新建 `adapter-263` 时，若不提前下沉 `core`，将导致严重双份维护与行为分叉。

### 7.2 Fabric API 下限与 HiOre 耦合风险

- **Fabric API（N-07）**：`fabric.mod.json` 与 `verifyReleaseJar` 强制声明 `>=0.153.0+26.2`，但编译与本机缓存都是 `0.161.0+26.2`。代码依赖 `PayloadTypeRegistry.registerLarge`、`HudElementRegistry`、`KeyMappingHelper`、`PictureInPictureRendererRegistry`、`FabricSoundInstance`、`ResourceLoader`/`SimpleReloadListener` 等 31 个类，**无法证明 0.153.0 真正具备这些 API**。建议直接收紧为 `>=0.161.0+26.2` 或建立 0.153 编译矩阵。
- **HiOre 依赖与 P6-9 scissor 绕过**：`HiOreSupport` 已完成语义版本校验（`>=26.53.62+26.2`）与安全降级；全部 175 条 `dev.hiore.*` 引用均属公开 API。P6-9 为绕过 HiOre `popClip()` 嵌套裁剪锁死，在 `GarageGameObjectRenderer` / `VehicleListModal` 改用 MC 原生 `enableScissor/disableScissor` 并结合 `GuiRenderStateAccess` 反射读取 `scissorStack`——这没有耦合 HiOre 私有 API，但**加深了对 MC 26.2 `GuiGraphicsExtractor` 内部 scissor 栈实现的依赖**（P2）。

### 7.3 公开 API (`flymetothemcoo-api` 1.0 → 1.7) 演进风险

- **健康点**：36 个 `default` 方法保证了 1.0→1.7 的向后兼容；Javadoc 0 警告；老服/缺通道返回 `Optional.empty()` 安全降级。
- **潜在雷区**：
  1. **record 构造器演进**：8 个公开 record（`VehicleStatus`/`VehicleAttitude`/`EngineStatus`/`Nozzle`/`FlightControlCapabilities`/`RotorStatus`/`ShipProgram` 等）若新增组件会破坏 canonical constructor 兼容性；目前仅 `Nozzle` 保留了旧参构造器，建议为全部公开 record 建立同样规范。
  2. **单 Facade 膨胀**：`FlyMeApi` 已达 653 行 / 47 个静态方法，5 天内迭代了 7 个小版本；建议规划 API 2.0 按域拆分（Flight/Ground/Rotor/Ship）或能力查询接口。
  3. **`internal` 包公开**：`ClientQueryBackend`/`GroundProviderEntry`/`ProviderEntry` 当前为 `public`，可被外部误用。

### 7.4 载具包生态（Schema / 协议 v4 / SavedData）与工具链风险

- **Schema**：`schema/vehicle.schema.json`（48 顶层属性 / 180 递归属性）已完整覆盖 Phase 6 新增字段；但仍保留 D9 遗留 `destroy_confirm_seconds` 及未实现占位字段（`inventorySlots`/`weaponMounts`/`upgrades`）。
- **协议 v4 容量**：35 个通道全部在 `v4/*` 下。`FEATURE_*` 已用 10/32 位、`CAPABILITY_*` 已用 8/32 位、`ProxyGroundTelemetryPayload.flags` 低 16 位已占满（高 16 位空闲），尚有扩展余量，但 `VehicleProtocol` + `VehicleNetworking` 已达 2,417 行，升级 v5 前亟需先补齐 §6.2 总表并按域拆分 codec。
- **SavedData（N-02）**：当前 `SCHEMA_VERSION=3`，但 `load()` 未校验版本号、无迁移框架、无 `.bak` 备份；且 `craft` 材料表与规格 `submittedCraft` 集合语义漂移，未来若直接改结构将引发旧档兼容事故。
- **工具链**：Gradle 9.8.2 → 10 的 `Task.project` 弃用已清零，但未验证 Configuration Cache；`build.gradle` 中 `mavenLocal()` 排在首位可能引入本机未发布构件污染；`FLYME_MINECRAFT_METADATA` 离线元数据变量需在 CI 中固化。

---

## 8. 风险登记表（N-01 ~ N-14）与分阶段整改路线

### 8.1 风险登记表

| ID | 风险标题 | 严重度 | 工作量 | 建议阶段 |
| :--- | :--- | :---: | :---: | :--- |
| **N-01** | `26.65.127` 缺 100 实例全链路性能实测（证据停留在 `26.44.86`） | **P1** | M | **立即（批次 A）** |
| **N-02** | SavedData 规格/实现字段漂移 + 缺 `schema_version` 迁移与 `.bak` 备份 | **P1** | M | **立即（批次 A）** |
| **N-03** | `VEHICLE_PACK_SPEC.md` 内部矛盾（4.10 vs 5.0、23/35 Payload、日期）+ `docsCheck` 盲区 | **P1** | M | **立即（批次 A）** |
| **N-04** | MC 26.x 升级面扩大（23 Mixin/35 注入、`CameraMixin` 改 7 次、GUI 反射） | **P1** | M | **立即（批次 A）** |
| **N-05** | 上帝类持续膨胀（`VehicleRuntime` 1,647、`VehicleNetworking` 1,604 等） | **P2** | L | 长期（批次 C） |
| **N-06** | 4,450 行纯业务逻辑滞留 `adapter-262`（阻碍未来 `adapter-263`） | **P2** | M | 短期（批次 B） |
| **N-07** | `fabric-api >=0.153.0+26.2` 最低声明未经真实编译/运行验证 | **P2** | S | 短期（批次 B） |
| **N-08** | 客户端模型磁盘缓存无总配额与旧服务器 LRU 清理（延续 R-13） | **P2** | S | 长期（批次 C） |
| **N-09** | `VehicleRuntime`/`VehicleRuntimeRegistry`/`ClientProxyStateRegistry`/`VehicleInputSender`/`VehicleEngineSoundController` 缺直接单测 | **P2** | M | 短期（批次 B） |
| **N-10** | `DeferredRenderBuffer` 每帧 `List.copyOf`+`new PoseStack()` 且缺客户端 FPS 证据（延续 R-07） | **P2** | M | 短期（批次 B） |
| **N-11** | HiOre 文档停留在 `26.45.52`；`examples/` 仅含 `droplet` 源码（延续 R-17/R-18） | **P3** | S/M | 长期（批次 C） |
| **N-12** | 仓库根 `NOTICE` 未说明示例地面包内 Polaris-Vehicle MIT 音频来源 | **P3** | S | 长期（批次 C） |
| **N-13** | D9 死字段 `destroy_confirm_seconds` 与 legacy 版本常量未清理（延续 R-14） | **P3** | S | 长期（批次 C） |
| **N-14** | 性能微基准断言在默认 `test` 任务中运行，慢 CI 可能偶发抖动 | **P3** | S | 长期（批次 C） |

### 8.2 推荐执行路线

- **批次 A（P1 止血与事实源收口，预计 2–4 天）**：
  1. 在 `26.65.127+26.2` 上复测 50 AIR + 50 GROUND 与 100 全 AIR 两轮基准并更新 `docs/evidence/` 与 `PLAN.md`（N-01）。
  2. 对齐 SavedData 规格与代码（明确采用 `craft` 或迁移至集合），在 `VehicleStore` 补齐 `schema_version` 显式迁移、`.bak` 轮转与 v1/v2/v3 迁移单测（N-02）。
  3. 修正 `VEHICLE_PACK_SPEC.md` 的 V5 模型格式（`4.0–5.0`）、补全 35 通道总表与位空间表，并将关键一致性断言接入 `tools/docs_check.py`（N-03）。
  4. 为 23 个 Mixin 与 1 处 GUI 反射建立升级回归清单与目标方法签名核验脚本（N-04）。
- **批次 B（跨版本铺路与测试/兼容补强，预计 1–2 周）**：
  - 将 `NativeShipProcedure` / `VehicleControlBuffer` / `VehicleRequestGate` / `CameraAttitudeMath` / `GarageViewLogic` 下沉 `core`（N-06）；
  - 收紧 `fabric-api` 下限为 `>=0.161.0+26.2` 或补 0.153 矩阵验证（N-07）；
  - 补齐 `VehicleRuntime`/`VehicleInputSender`/`ClientProxyStateRegistry` 核心路径单测（N-09）；
  - 消除 `DeferredRenderBuffer` 热路径分配并补客户端帧时间实测（N-10）。
- **批次 C（长期债务清理）**：拆分 `VehicleRuntime` / `VehicleNetworking` / `ClientProxyStateRegistry`（N-05），落地客户端缓存配额（N-08）与 P3 文档/常量/基准隔离（N-11 ~ N-14）。

---

## 9. 整改记录（2026-12-19，版本 26.65.128+26.2，4 项 P1 风险闭环）

### 9.1 N-01 性能证据（P1 → 已闭环）

- 在 `26.65.128+26.2` 上完成专用服全链路压测：`50 AIR + 50 GROUND`、`100 全 AIR`、`100 全 GROUND` 三场景，每场景 `warmup=60 / sample=300`；正式两轮 `FlyMe VehicleRuntimeRegistry.tick` Avg 分别为 **0.491 / 0.446**、**0.319 / 0.313**、**0.439 / 0.443 ms/tick**，全部 < 1.0 ms/tick（高性能电源计划，`High` 优先级）。压测后已恢复用户原 `平衡` 电源计划，并在证据中如实附平衡计划对照观测。
- 无损优化 3 项：`LevelCollisionQuery` 扁平 `double[]` + `y0-1` 仅收与 union 严格相交的盒；`GroundFootprint.boxEscapeDepth` 最优半径剪枝与 `cutoff` 早退；`GroundMoveResolver` 原地冻结 10 tick 重探冷却。
- 证据：[N01 性能复测](N01-perf-recheck-26.65.128.md)。

### 9.2 N-02 SavedData 治理（P1 → 已闭环）

- `VehicleStore`：`SCHEMA_VERSION=3` 显式校验；未来版本只读（`event=store.future_schema_version`，本会话禁止保存覆盖）；损坏根/条目隔离（`event=store.corrupt_root`、`store.corrupt_entry`）；v1/v2 → v3 迁移与 `store.migrate_submitted_craft` 事件。
- 新增 `VehicleStoreBackup`：每会话首次加载前将非空 `vehicles.dat` 原子轮转为 `vehicles.dat.bak`（临时文件 + `ATOMIC_MOVE`，失败仅告警不阻断启动）；`VehicleStoreManager` 接入只读状态查询与备份轮转。
- `VEHICLE_PACK_SPEC.md` SavedData 章节对齐 `craft` 材料数量表语义、`.bak` 轮转与未来版本只读行为。
- 单测：`VehicleStoreTest` 增补版本/损坏/只读用例；新增 `VehicleStoreBackupTest`（原子轮转、只轮转一次、空文件跳过、失败隔离）。

### 9.3 N-03 规格事实源（P1 → 已闭环）

- `VEHICLE_PACK_SPEC.md` 升级为 v1.24（2026-12-19）：模型格式统一为 `4.0–5.0`（一等支持 `4.9`/`4.10`/`5.0`）；§6.2 Payload 总表补全 **35 通道（17 C2S + 18 S2C）**；页眉/页脚日期统一。
- `tools/docs_check.py` 新增版本/日期/模型格式上限/Payload 通道数断言，纳入 `docsCheck` 门禁防回归。

### 9.4 N-04 MC 26.x 升级护栏（P1 → 已闭环）

- 新增 `MixinUpgradeContractTest`：校验 `flymetothemcoo.mixins.json` 与 `flymetothemcoo.client.mixins.json` 的注册类与源码目录一一对应；以 `Class.forName(..., false, ...)` 反射校验 23 个 Mixin 的目标方法/字段签名，不初始化 MC 类。
- 新增 `docs/evidence/mixin-upgrade-checklist-26.2.md`：23 Mixin / 35 处注入与 `GuiRenderStateAccess` 反射的逐项升级核对清单。
- 单测：`MixinUpgradeContractTest` 新增。

### 9.5 单测增量与门禁

- 审计基线为 **137 类 / 842 用例**；本版本全量 `--rerun-tasks` 结果为 **140 类 / 864 用例、0 failures / 0 errors / 0 skipped**（core 63 类 / 419 项、api 2 类 / 24 项、adapter-262 75 类 / 421 项；新增 3 类 / 22 用例）。
- 新增测试类：`VehicleStoreBackupTest`、`MixinUpgradeContractTest`、`GroundFootprintTest`；并扩充 `VehicleStoreTest`、`GroundMoveResolverTest`、`SweptBlockCollisionTest`。

---

## 10. 整改记录（2026-12-19，版本 26.65.129+26.2，批次 B：4 项 P2 闭环）

### 10.1 N-06 纯逻辑下沉 `core`（P2 → 已闭环）

- 将 **1,166 行**零 MC/Fabric 依赖的纯业务逻辑从 `adapter-262` 下沉到 `flymetothemcoo-core`（含 `NativeShipProcedure`、`VehicleControlBuffer`、`VehicleRequestGate`、`CameraAttitudeMath`、`GarageViewLogic` 等 41 个文件族），并补齐 **43 项**迁移回归用例；`core` 保持零外部依赖（0 MC/Fabric/Gson/AWT/Swing import）。

### 10.2 N-07 `fabric-api` 下限兼容实证（P2 → 已闭环）

- 对 `fabric-api 0.153.0+26.2` 与编译基线 `0.161.0+26.2` 做逐类型/逐成员字节码对照：项目使用的 **45 个类型 / 40 个成员 100% 兼容**，最低声明 `>=0.153.0+26.2` 获得可复核证据；详见 [N07-fabric-api-floor-check.md](N07-fabric-api-floor-check.md)。

### 10.3 N-09 运行时/客户端核心类单测（P2 → 已闭环）

新增 4 个测试类、**28 个用例**（全部通过）：

| 测试类 | 用例数 | 覆盖重点 |
| :--- | ---: | :--- |
| `ClientProxyStateRegistryTest` | 7 | 配置注册/非法实例 UUID 容错、遥测位姿与 partialTick 插值、地面遥测转向灯/低耐久双闪/弹射电量、车门/灯光/起落架状态位、`remove`/`clear` 无残留、未知 entityId 安全忽略 |
| `VehicleInputSenderTest` | 6 | 输入序列号单调递增、AIR/HELICOPTER/SPACESHIP/GROUND 通道能力分发、Provider 回退前提、鼠标飞行/自由视角路由、下车/切换载具状态复位 |
| `VehicleEngineSoundControllerTest` | 7 | 音频分层键选择、重复层最大权重合并/最弱层淘汰、rev 请求门控与增益数学、0.62 s 最短拉转/3.5 s 红线呼吸/0.3 s 收放、地面引擎 3 s 怠速熄火锁存、OGG 哈希可用性、未知代理移除安全清理 |
| `VehicleRuntimeRoutingTest` | 8 | 轮式转向 per-player 隔离与停服清理、压力/漂移/喇叭/起降程序前置门控、低油/低耐久边界、航天器油门显示、旋翼/起降程序清零帧、追踪首帧快照契约 |

### 10.4 N-10 `DeferredRenderBuffer` 零分配重构（P2 → 已闭环）

- 扁平原始数组录制：**8 float + 3 int / 顶点**，彻底移除逐顶点 `new Vertex(...)`；`submit` 不再 `List.copyOf`、不再 `new PoseStack()`。
- 延迟回放安全：`submit` 时把数组封装为轻量 `Batch` 并立即切换 `RecordingVertexConsumer` 到新空槽位；每线程有界 `ArrayDeque` 池（≤16 块、单块 ≤4,096 顶点）在回调回放后归还；同帧多载具/多 RenderType 反序回放零串扰。
- `SubmitNodeCollector.submitCustomGeometry` 的 `poseStack.last().copy()` 已用 `javap -c` 核实为提交时同步复制，因此共享只读恒等 `PoseStack` 安全。
- `DeferredRenderBufferTest` **7 个用例**：与旧实现逐位一致（float raw bits/int 精确）、A→submit→B→submit→反序回放、独立 buffer 反序、池复用无新分配/上限约束、超大块丢弃、多 RenderType、空 buffer 不提交。
- 微基准（JUnit JVM，2,000 顶点/车，多次运行范围）：50 车 **1.30–1.53 ms / 6.05 MB per frame**（旧实现 4.17–4.89 ms / 9.72 MB，耗时约 −63%~−73%、分配 −37.8%）；100 车 **3.12–3.57 ms / 14.93 MB per frame**（旧实现 4.30–5.18 ms / 19.43 MB，耗时约 −21%~−37%、分配 −23.1%）；无图形桌面 `runClient` 实机 FPS 采样留待实机复验。证据见 [N10-client-render-buffer-opt.md](N10-client-render-buffer-opt.md)。

### 10.5 批次 B 门禁

- 全量 `test --rerun-tasks`：**148 类 / 903 用例、0 failures / 0 errors / 0 skipped**（core 69 类 / 462 项、api 2 类 / 24 项、adapter-262 77 类 / 417 项）。
- `build --rerun-tasks`：0 javac 警告（`-Xlint:all,-classfile -Werror`）、0 Gradle 弃用、0 Javadoc 警告；`verifyReleaseJar` / `verifyApiJar` 通过（详见最终批次回复与构建日志）。
- `docsCheck`：`docsCheck OK (version=26.65.129+26.2, active_docs=6, payload_channels=35, max_model_format=5.0)`。

---

## 11. 整改记录（2026-12-19，版本 26.65.130+26.2，批次 C1：N-08 + N-11~N-14 闭环）

### 11.1 N-08 客户端磁盘缓存全局配额与 LRU 清理（P2 → 已闭环）

- 新增纯 NIO2 辅助类 `ClientCacheQuota` 并接入 `ClientModelCache`：全局默认配额 **256 MiB**（`DEFAULT_DISK_QUOTA_BYTES`），覆盖全部 `serverKey` 子目录；在 join、manifest、写入资产与扫描时刷新文件与 `serverKey` 活跃时间戳。
- 淘汰策略：优先按 `serverKey` 最近活跃时间升序淘汰旧服务器缓存并清理空目录，仍超配额时再淘汰当前服务器内最旧未固定（非当前 manifest 引用）文件；严格路径边界校验、跳过符号链接、单文件/I/O 异常隔离并输出 `event=client_cache.evict` 结构化日志。
- 新增 `ClientModelCacheTest`（8 个 `@TempDir` 用例）：未超配额、多 `serverKey` 淘汰与空目录回收、访问旧 `serverKey` 刷新 LRU、单服务器未固定文件淘汰、固定文件保留与告警、非法路径/I/O 容错。

### 11.2 N-11 ~ N-14 与 R-19 收口（P3 → 已闭环）

- **N-11**：`GUI_DESIGN_MAPPING.md` 与 `HIORE_MODEL_PREVIEW.md` 保留历史基线 `HiOre 26.45.52+26.2` 并标注当前运行时依赖基线 `26.53.62+26.2`；`examples/README.md` 明确源码示例定位并修正本地地面包文件名（`福特野马65赛道版.zip`）。
- **N-12**：仓库根 `NOTICE` 新增 Polaris-Vehicle（MIT License）第三方说明，明确主 Mod JAR 不打包其音频、仅独立示例地面包使用并保留各包 `CREDITS.txt`。
- **N-13**：删除 `FlyMeToTheMcoo` 遗留常量 `DEFINITION_SCHEMA_VERSION` / `MODEL_FORMAT_VERSION`；移除 `VehicleDefinition.destroyConfirmSeconds` 死字段（`DefinitionLoader`/`PhysicsSectionReader` 保留旧包解析兼容与弃用告警，`schema/vehicle.schema.json` 标注 `deprecated: true`）；测试迁移至 `allAssets()` 后删除 `DefinitionManager.allPackAssets()`。
- **N-14 + R-19**：将 `GroundPhysicsBenchmarkTest`、`VehicleSimulationBenchmarkTest`、`AssetSyncFairnessTest` 中的墙钟耗时阈值断言隔离至 JUnit 5 `@Tag("benchmark")`（确定性功能/公平性断言留在默认 `test`），根 `build.gradle` 配置 `test` 排除 `benchmark` 并新增独立 `./gradlew benchmarkTest`；`gradle.properties` 为 `org.gradle.parallel=false` 补齐 Loom 多项目共享管线原因注释。

### 11.3 批次 C1 门禁

- 默认全量 `test --rerun-tasks`：**149 类 / 910 用例、0 failures / 0 errors / 0 skipped**（core 69/461、api 2/24、adapter-262 78/425）。
- 独立 `benchmarkTest --rerun-tasks`：**3 个微基准用例全绿**。
- `build --warning-mode all`：0 javac 警告、0 Gradle 弃用、0 Javadoc 警告；`verifyReleaseJar` / `verifyApiJar` 通过。
- `docsCheck`：`docsCheck OK (version=26.65.130+26.2, active_docs=6, payload_channels=35, max_model_format=5.0)`。

---

## 12. 整改记录（2026-12-19，版本 26.65.131+26.2，批次 C2：N-05 上帝类拆分与全量 N-01~N-14 收官）

### 12.1 N-05 四大上帝类按职责安全拆分（P2 → 已闭环）

| 源文件 | 拆分前行数 | 拆分后行数 | 降幅 | 抽离的包级协作者（行数） |
| :--- | ---: | ---: | ---: | :--- |
| `server/VehicleRuntime.java` | 1,995 | **696** | −65.1% | `VehicleGroundRuntime`（568）、`VehicleCollisionQuery`（404）、`VehicleRuntimePayloads`（292）、`VehicleCollisionResolver`（187）、`VehicleRuntimeActuators`（131）、`VehicleRuntimeProfiler`（125） |
| `server/VehicleRuntimeRegistry.java` | 990 | **569** | −42.5% | `VehicleRuntimeReconciler`（308）、`VehicleRuntimeTransport`（231） |
| `VehicleNetworking.java` | 1,605 | **634** | −60.5% | `ProxyConfigCodec`（435）、`VehicleControlCodec`（246）、`ProxyTelemetryCodec`（216）、`ProxyConfigNormalizer`（60） |
| `client/state/ClientProxyStateRegistry.java` | 1,233 | **619** | −49.8% | `ClientProxyApiMapper`（369）、`ClientProxyPacketApplier`（257）、`ClientProxyTickSupport`（118） |

- **零破坏与性能守护**：
  - 服务端热路径所有协作者为构造期一次性创建或无状态 `static` 辅助，复用轮位数组、`GroundMoveResolver.Context`、`MutableBlockPos` 与扁平碰撞缓冲，零每 tick 额外分配；`ProxyEntityController.applyPose` 单写入入口、100% S2C `ServerPlayNetworking.canSend` 门控与共享 `FAILURE_LOG_GATE` / `RuntimeTickIsolation` 语义原样保留。
  - `VehicleNetworking` 保留全部 34 个公开 `record` 声明与 28 个 `v4("...")` 通道（40+ 调用方与 `docsCheck` 零扰动）；组合帧编解码改为同类私有 `writeXxx`/`readXxx` 直调，避免 `record.CODEC` 与外部 Codec 静态初始化循环；全仓 0 处无界 `readUtf()`。
  - `ClientProxyStateRegistry` 保留全部公开/包级查询签名与 `ClientProxyState` 类型路径，客户端新类全部留在 `src/client/java`。
  - 新增 `VehicleRuntimeProfilerTest`（2 用例）。

### 12.2 批次 C2 终审门禁与审计总收官

- 全量 `build --rerun-tasks --warning-mode all`：**BUILD SUCCESSFUL**；默认 `test` **150 类 / 912 用例、0 failures / 0 errors / 0 skipped**（core 69/461、api 2/24、adapter-262 79/427）；**0 javac 警告、0 Gradle 弃用、0 Javadoc 警告**；`verifyReleaseJar` / `verifyApiJar` 通过。
- 独立 `benchmarkTest --rerun-tasks`：**3 个微基准用例全绿**。
- `docsCheck`：`docsCheck OK (version=26.65.131+26.2, active_docs=6, payload_channels=35, max_model_format=5.0)`。
- **审计收官状态**：本报告 §8 登记的 **N-01 ~ N-14 全部 14 项风险（4 P1 + 6 P2 + 4 P3）及遗留项 R-19 已全部闭环**。
- **实机冒烟热修（`26.65.132+26.2`）**：实机专用服复测 N-02 时发现 `VehicleStoreManager.rotateBackupOnce` 误用 MC 1.21 扁平 `world/data/flymetothemcoo/vehicles.dat`，已改为 `DimensionType.getStorageFolder(overworld.dimension(), worldRoot)` 解析 MC 26.2 真实路径 `dimensions/minecraft/overworld/data/flymetothemcoo/vehicles.dat` 并补单测（全量默认单测增至 150 类 / 913 用例）。
