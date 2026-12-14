# 项目健康度审计报告（2026-12-14，版本 26.44.83+26.2）

> 审计性质：**只读审计**。本轮未修改任何源码、构建脚本、`gradle.properties`、`fabric.mod.json`、`LICENSE`/`NOTICE`、`PLAN.md`/`REQUIREMENTS.md`/`AGENTS.md` 等现有文件；唯一新增文件为本报告。
> 审计依据：`AGENTS.md`（开发宪法）、`PLAN.md`（阶段进度）、`REQUIREMENTS.md`（D1–D17 与 FR）、`VEHICLE_PACK_SPEC.md` v1.17、`HIORE_MODEL_PREVIEW.md`、`GUI_DESIGN_MAPPING.md`、`HIORE_GUI_EXTENSION_REQUIREMENTS.md`、各模块 `build.gradle`、`gradle.properties`、`tools/docs_check.py`。
> 证据口径：文件路径均相对仓库根；命令输出见附录 A。

---

## 1. 执行摘要

### 1.1 总体评分

**总体健康度：72 / 100（B-，可维护但需在 Phase 6 前完成若干收敛）**

结论先行：
- 构建、全量单测、`docsCheck` 与发布审计全部通过；零同步 registry 污染、零 raw OpenGL、S2C `canSend` 门控完整、载具包安全上限齐全，**没有 P0 阻断项**。
- 最大风险不在“能不能跑”，而在**长期维护**：文档事实源与代码已明显漂移；服务端 tick 缺少单载具异常隔离；性能实测证据停留在 `26.20.7`/`26.14.5` 旧版本；21 个 Mixin 使 MC 26.x 升级面较大；adapter 生命周期类缺少单测。
- 若不做收敛，Phase 6（GROUND 解析器与示例包生态）会同时放大“文档误导 + 测试空白 + 物理热点回归”三类风险。

### 1.2 各维度评分

| 维度 | 评分 | 一句话结论 |
| :--- | :---: | :--- |
| A 构建与测试 | **8 / 10** | 构建/测试/文档检查全绿，`-Werror` 零 Java 警告；测试集中在 core，adapter 生命周期类无单测。 |
| B 铁律合规 | **7 / 10** | 12 条铁律多数满足；铁律十（tick 故障隔离）存在实质缺口，铁律七/十一为偏差或证据陈旧。 |
| C 代码质量 | **7 / 10** | 分层清晰、命名规范、异常处理总体良好；存在 1727 行解析上帝类与少量 D9 遗留死字段。 |
| D 依赖与版本迁移 | **6 / 10** | 依赖全部锁定，但 21 Mixin/33 注入点、120 个 MC 类引用，Camera/GameRenderer/实体尺寸注入脆弱。 |
| E 文档与事实源 | **5 / 10** | `docsCheck` 通过，但 `AGENTS.md` 阶段描述、模块边界与 `REQUIREMENTS.md` §5/§6 仍停留在 schema v2/协议 v2。 |
| F 仓库卫生 | **8.5 / 10** | `.gitignore` 覆盖完整、无密钥/个人路径、无超大文件；`.git` loose objects 偏多可 gc。 |

### 1.3 最关键的 5 个风险（一句话各一条）

1. **R-01（P1）服务端 tick 无单载具异常隔离**：`VehicleRuntimeRegistry.tickServer` 对每个 runtime 的 `tick()` 没有 try/catch，任一载具运行时异常都可能中断整个服务器 tick（`VehicleRuntimeRegistry.java:349-374`）。
2. **R-02（P1）文档事实源严重滞后**：`AGENTS.md:11` 仍称“PoC 收尾阶段”、`AGENTS.md:36-44` 模块表缺 `flymetothemcoo-api`，`REQUIREMENTS.md:194-229` 仍以 schema v2/协议 v2/v3 为目标，和已落地的 schema v4/协议 v4 冲突。
3. **R-03（P1）性能实测证据陈旧**：唯一 100 实例 tick 数据来自 `26.14.5`（T5）与 `26.20.7`（Phase 5），当前 `26.44.83` 经历 15 次 `AirPhysicsSolver` 变更后没有复测，铁律十一缺当前版本可复核数据。
4. **R-04（P1）MC 26.x 升级冲击面大**：`adapter-262` 有 411 条 `net.minecraft` import（120 个独立类）、21 个 Mixin、33 个注入注解；`CameraMixin`（`alignWithEntity` 5 处）与 `GameRendererMixin`（`bobHurt`）最脆弱。
5. **R-05（P1）adapter 关键生命周期缺单测**：`VehicleService`、`VehicleRuntime`、`VehicleRuntimeRegistry`、`VehicleCleanup`、`DefinitionManager`、`PackSyncManager` 无同名测试；`GroundPlaceholderSolver` 完全无测试，Phase 6 前回归保护不足。

---

## 2. 构建与测试

### 2.1 构建

| 项 | 结果 |
| :--- | :--- |
| 命令 | `./gradlew.bat build --console=plain`（Windows，Gradle 9.8.2，Java 25.0.4） |
| 结果 | **BUILD SUCCESSFUL in 11s**；31 actionable tasks：3 executed，28 up-to-date |
| Java 编译警告 | **0**（`options.compilerArgs += ['-Xlint:all,-classfile', '-Werror']`，`build.gradle:34-39`；任何警告会失败） |
| Gradle 弃用警告 | **2 条**：`Invocation of Task.project at execution time has been deprecated`（Gradle 10 将变为错误）；来源于 `verifyApiJar`/`verifyReleaseJar` 执行期访问 `project.version`/`rootProject.file(...)`（`flymetothemcoo-api/build.gradle:19-22,99-101`、`flymetothemcoo-adapter-262/build.gradle:60-63,99-101`） |
| 发布审计 | `:flymetothemcoo-adapter-262:verifyReleaseJar` 与 `:flymetothemcoo-api:verifyApiJar` 在 `build` 中执行并通过（见附录 A） |
| 产物 | `flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.44.83+26.2-standalone.jar` 存在（1,650,384 B，2026-12-13 11:51） |

### 2.2 单测

| 项 | 结果 |
| :--- | :--- |
| 命令 | `./gradlew.bat test --console=plain`（增量）与 `./gradlew.bat test --rerun-tasks --console=plain`（强制重跑） |
| 结果 | 两者均 **BUILD SUCCESSFUL**；强制重跑 **19s**，16 tasks executed |
| JUnit 报告 | **85 个测试类，447 个测试项，0 failures / 0 errors / 0 skipped**；XML 累计执行时间约 **2.81 s**（85 个 XML 去重汇总） |
| 源码 `@Test` 标注 | **437 个**（447 与 437 的差异为参数化/动态测试展开，属正常） |
| 分模块 | core：39 个测试类、4,673 行测试代码；api：1 个测试类、325 行；adapter-262：45 个测试类、7,257 行；mod：无 Java |

### 2.3 单测覆盖面

有充分直接测试的核心对象（按测试类）：
- 物理：`AirPhysicsSolverTest`（27 项）、`AdvancedControlsTest`（16）、`HelicopterAssistTest`（8）、`SpaceshipPhysicsTest`、`VehicleSimulationTest`、`VehicleSimulationBenchmarkTest`。
- 载具包解析/安全：`DefinitionLoaderTest`（20）、`DefinitionLoaderMigrationTest`、`DefinitionLoaderPhysicsWarningTest`、`PackZipLoaderTest`（12）、`PackSecurityTest`（9）、`PackReloadPlannerTest`、`PackLangAndCooldownTest`、`JsoncStripperTest`、`AssetDiffAndCleanupTest`、`AssetTransferSchedulerTest`。
- 状态/持久化/经济：`VehicleStoreTest`、`CraftSlotPersistenceTest`、`VehicleInstanceTest`、`PlayerProfileTest`、`InventoryEconomyTest`、`MaterialReservationTest`。
- 网络编解码/安全：`ProtocolV3CodecTest`（16）、`ProtocolBandwidthTest`、`ProxyFlightParamsPayloadTest`、`TokenBucketRateLimiterTest`、`RequestDeduplicatorTest`、`ControlRateLimiterTest`。
- 客户端规则/渲染数学：`CameraAttitudeMathTest`（21）、`CameraPolicyResolverTest`、`CameraRollInterpolationTest`、`GarageLayoutTest`、`ClientSettingsTest`、`BBModel*Test`、`VehicleHudAlertTest` 等。

**核心但无同名测试的类（风险）**：
- 服务端生命周期：`VehicleService`、`VehicleRuntime`、`VehicleRuntimeRegistry`、`VehicleCleanup`、`DefinitionManager`、`PackSyncManager`、`ActuatorRequestHandler`。
- 客户端：`ClientModelCache`、`ClientProxyStateRegistry`、`VehicleInputSender`、`VehicleEngineSoundController`、`ProxyModelRenderer`/`BBModelRenderer`。
- **`GroundPlaceholderSolver` 无任何测试**（Phase 6 将替换它，当前 GROUND 物理只有占位行为）。
- 说明：`VehicleControlBufferTest`（9 项）覆盖输入状态机；`ProxyEntityControllerSpawnTest` 仅覆盖召唤位置；`AdminCommandArgumentsTest` 仅覆盖命令参数；这些不等于生命周期/网络集成测试。

### 2.4 测试质量

| 检查项 | 结果 |
| :--- | :--- |
| `@Disabled` / `@Ignore` | **0**（全仓测试源码无匹配） |
| 空测试 / 注释掉的 `@Test` | **0** |
| `Thread.sleep` | **0** |
| 随机/时序依赖 | `PackSecurityTest.java:262` 使用固定种子 `Random(42)`（可复现）；`AssetSyncFairnessTest` 与 `VehicleSimulationBenchmarkTest` 使用 `System.nanoTime()` |
| 性能断言脆弱点 | `AssetSyncFairnessTest.java:108-112` 断言首包 ≤ N tick、全部完成 ≤ N tick、平均调度 < 5.0 ms；`VehicleSimulationBenchmarkTest.java:75` 断言 avg < 5.0 ms/tick。阈值宽松，但 CI 慢机仍可能抖动 |
| 测试隔离 | 测试直接构造 `VehicleStore`/`PackZipLoader`/`DefinitionLoader`，大量使用真实临时目录与真实 ZIP 字节，集成度较高；未发现跨测试共享可变单例导致顺序依赖 |

### 2.5 Gradle 配置

| 项 | 值/结论 |
| :--- | :--- |
| Gradle Wrapper | **9.8.2 固定**（`gradle/wrapper/gradle-wrapper.properties:3`） |
| Java toolchain | **25 固定**（`gradle.properties:6`，`build.gradle:27-32`） |
| 依赖版本 | 全部硬编码锁定（`gradle.properties`、`build.gradle`、`flymetothemcoo-adapter-262/build.gradle`） |
| `org.gradle.parallel=false` | `gradle.properties:2`，**无注释说明原因**；推测为避免 Loom 多项目并行/内存竞争（标注：推测） |
| `org.gradle.caching=true` | `gradle.properties:3` |
| Loom 多项目优化 | `fabric.loom.multiProjectOptimisation=true`（`gradle.properties:20`） |
| 可复现性 | 依赖全部锁定；但 `build.gradle:10-19` 允许 `mavenLocal()` 优先，可能引入本机未发布构件，削弱可复现性（P3，推测） |
| 弃用 API | 2 条 `Task.project at execution time`（见 2.1），Gradle 10 阻断 |

---

## 3. 铁律合规矩阵

| 铁律 | 状态 | 证据 | 备注 |
| :--- | :---: | :--- | :--- |
| 一 禁止污染同步 registry | ✅ 健康 | `grep` 全仓无 `Registry.register`/`EntityType.Builder`/`new Item(`/`ParticleType` 注册；`Registries.ITEM`/`BuiltInRegistries.ITEM` 仅只读查询（`InventoryEconomy.java:102,113,167,359`）；`SoundEvent.createVariableRangeEvent` 不注册（`VehicleEngineSoundController.java:421`）；代理为原版 `EntityTypes.HAPPY_GHAST`/`MINECART`（`ProxyEntityAdapter.java:70,122`） | 客户端 `PictureInPictureRendererRegistry.register`、`HiOreScreenRegistry.register` 属渲染/GUI 注册，不参与同步 registry |
| 二 服务端权威 | ✅ 健康 | 所有 C2S handler 均 `context.server().execute(...)`（`VehicleRuntimeRegistry.java:53-77`、`PackSyncManager.java:81-84`、`VehicleService.java:74-76`）；GUI 动作在 `VehicleService.dispatch` 服务端执行（`:121-137`）；`lookup` 强制 owner（`:604-617`） | 客户端仅发送输入/请求 |
| 三 配置与载具包驱动 | ✅ 健康 | 无硬编码载具 ID（`"biplane"`/`"bamboo_hopper"`/`"droplet"` 等 grep 无匹配）；`DefinitionLoader` 全字段解析；`ProxyEntityAdapter.forType` 按类型选择；`GroundPlaceholderSolver` 是明确标注的 Phase 6 占位 | `GroundPlaceholderSolver.java:14-19` 常量硬编码，属占位实现，Phase 6 需替换 |
| 四 热加载隔离与原子切换 | ✅ 健康 | `DefinitionManager.reloadWithReport` 先 `PackZipLoader.loadZip` 逐包完整解析，再 `PackReloadPlanner.merge`，成功后一次性替换 4 个 volatile 快照（`DefinitionManager.java:64-135`）；失败包保留旧快照/跳过（`PackReloadPlanner`）；D13 由 `VehicleCleanup.cleanupRemovedDefinitions` 执行（`ProxyEntityController.java:604-611`） | 快照写入顺序为 packsBySource → packsByDefId → assets → registry，存在极短“映射已换、registry 未换”窗口（同一线程 synchronized，读线程无锁），可忽略但可收敛（P3） |
| 五 版本隔离 | ✅ 健康 | `core`/`api` 无 `net.minecraft`/`net.fabricmc`/Gson/AWT/Swing 引用（grep 空）；五版本常量集中 `FlyMeToTheMcoo.java:11-32`；不匹配矩阵见 `VEHICLE_PACK_SPEC.md:36-51`，实现见 `PackManifest.java:73-111`、`PackZipLoader.java:234-263`、`DefinitionLoader.java:125-133` | `MODEL_FORMAT_VERSION=1`/`DEFINITION_SCHEMA_VERSION=2` 是遗留常量（见 §4.3） |
| 六 网络与安全 | ⚠️ 风险 | 上限齐全：`PackSecurity.java:22-55`；路径/zip central directory：`:76-123,316-404`；全 S2C `canSend` 门控（19 处 `ServerPlayNetworking.send` 均处于 `canSend` 条件内）；C2S 主线程处理 | **`GuiRequestPayload.defId/instanceId/itemId` 与 `GuiStatePayload` 多处 `readUtf()` 未设最大长度**（`VehicleProtocol.java:191-201,409-458`），违反规格 §6.1“字符串必须设置最大长度”；默认 32767 字符上限虽存在，但仍是健壮性缺口 |
| 七 代理实体隔离与统一碰撞箱 | ⚠️ 风险 | `ProxyEntityAdapter.applyCommonLock` 设置 `setNoAi`/`setPersistenceRequired`/`setNoGravity`/`setSilent`/`setInvulnerable`/`noPhysics`（`ProxyEntityAdapter.java:42-52`）；统一碰撞箱 `applyCommonHitboxAndSeat`（`:54-63`），`EntityDimensionsMixin`/`LivingEntityDimensionsMixin` 覆写 `getDimensions`/`positionRider` | **位置/旋转每 tick 由 `VehicleRuntime.applyToEntity` 直接写**（`VehicleRuntime.java:689-696`），与铁律七“只由 `ProxyEntityController` 写入”的字面不符；架构上仍是服务端权威，但契约需更新或收敛写入 |
| 八 渲染兼容 | ✅ 健康 | 全仓无 `GL11`/`GL30`/`org.lwjgl.opengl`/`RenderSystem`（grep 空）；世界渲染走 `SubmitNodeCollector.submitCustomGeometry`（`DeferredRenderBuffer.java:29`、`WingWakeRenderer.java:32`）；LOD 存在于 `ProxyModelRenderer.java:177-179`、`BBModelRenderer.java:178-180` | 渲染异常无兜底：`ProxyModelRenderer`/`BBModelRenderer` 的 `submit`/`renderModel` 无 try/catch（见 R-07） |
| 九 持久化单一事实源 | ✅ 健康 | `VehicleStore extends SavedData`，`SavedDataType` 为 `flymetothemcoo:vehicles`（`VehicleStore.java:27-33`）；实例/档案 NBT 落盘（`:138-330`）；`VehicleRuntimeRegistry.scan` 处理孤儿代理、丢失代理、重复代理、单 owner 多 ACTIVE（`:386-483`）；`SAVE_INTERVAL=100`（5 s）、`SCAN_INTERVAL=20`（1 s）（`:43-44`） | 自愈逻辑明确；`VehicleStore.load` 不校验 `schema_version` 数值（仅按字段默认值兼容），旧档迁移边界偏宽松（P3） |
| 十 故障隔离与可观测 | ❌ 违规 | 日志结构化、关键事件 INFO/WARN、持续加注降 DEBUG（`VehicleService.java:300-307`）；但 `VehicleRuntimeRegistry.tickServer` 对 `runtime.tick()` **没有 per-runtime try/catch**（`:349-374`），只有外层 `try/finally` 记录耗时；`VehicleRuntime.tick` 内部也无兜底（`VehicleRuntime.java:444-518`） | 单载具物理/遥测异常会向上冒泡至 Fabric `START_SERVER_TICK` 回调，可能导致服务器 tick 中断/崩溃，直接违反“单个载具实例异常不得中断服务器 tick” |
| 十一 性能预算 | ⚠️ 风险 | 有 T5 实测：100 实例 `Avg 0.229 / P95 0.523 / P99 0.696 ms/tick`（`docs/evidence/T5-perf-bandwidth.md:119-125`）；但项目版本为 **26.14.5**；Phase 5 复验版本 **26.20.7**（`Phase5-release-verification.md:12`）；当前 `26.44.83` 无性能证据 | 当前版本 `AirPhysicsSolver` 在近 50 次提交中被修改 15 次（§7.3），旧数据不能代表现状；客户端渲染性能无实测 |
| 十二 许可与文档边界 | ✅ 健康 | `LICENSE` 为 GPL-3.0 全文；`NOTICE` 含 ImmersiveAircraft、HiOre、mXparser 署名；`fabric.mod.json:10` `license: GPL-3.0-only`、`:33-35` `recommends.hiore`；`verifyReleaseJar` 校验 3 个 nested jars、零 `.bbmodel`/`textures/entity`/`dev.hiore`（`flymetothemcoo-adapter-262/build.gradle:86-197`）；`README.md` 无内部文档/Phase 引用（`docsCheck` 第 7 项） | 发布形态与文档一致（HiOre 独立依赖，不 JiJ）；`examples/` 仅保留 droplet（见 §6.2） |

### 3.1 C2S/S2C Payload 校验表

| 方向 | Payload | 处理位置 | 校验/门控 | 结论 |
| :--- | :--- | :--- | :--- | :---: |
| C2S | `ClientHelloPayload` | `PackSyncManager.onHello:124-176` | 协议版本 `"4"` 严格匹配；`knownAssetHashes` ≤2048、每个 64 hex（`VehicleProtocol.java:110-125`）；`canSend` 后才回 Ack | ⚠️ 服务端无频率限制（见 R-12） |
| C2S | `SyncRequestPayload` | `PackSyncManager.onSyncRequest:177-205` | 必须已有 accepted session；`CooldownGate` 5 s/次；`canSend` 后回 Manifest | ✅ |
| C2S | `GuiRequestPayload` | `VehicleService.process:104-119` | 令牌桶 8 burst/5 Hz，REFUEL 15/12；`requestId` 256/30 s 去重；action 0–9；owner 校验 `lookup:604-617`；def/instance 查找 | ⚠️ defId/instanceId/itemId 无字符串 max |
| C2S | `ControlPayload` | `VehicleRuntimeRegistry.handleInput:327-347` | 25 包/s 滑动窗口；必须是当前骑乘代理的 owner/pilot；ACTIVE/ACTIVE_DISABLED；seq 单调；axis ∈[-1,1] 且有限（`VehicleControlBuffer.java:41-75,113-115`） | ✅ |
| C2S | `ControlAxesPayload` | 同上 + `VehicleControlBuffer.submit` | 额外校验 instanceId 匹配、`FEATURE_CONTROL_AXES` 协商、profile 支持 | ✅ |
| C2S | `ControlRotorAxesPayload` | 同上 | 额外要求 `HELICOPTER` 且 `FEATURE_ROTOR_AXES` | ✅ |
| C2S | `ControlSpaceshipAxesPayload` | 同上 | 额外要求 `SPACESHIP` 且 `FEATURE_SPACESHIP_AXES`，bodyAxes 协商 | ✅ |
| C2S | `DismountPayload` | `VehicleRuntimeRegistry.handleDismount:308-325` | 必须骑乘受管代理且为 owner；重置输入、清零向上余速 | ✅ |
| C2S | `ActuatorActionPayload` | `ActuatorRequestHandler.handle:46-115` | action 0–3；entity 必须存在且为 runtime；owner；requestId 去重 + 令牌桶；门需 riding 或 reach（8+slack）；门 index 存在；灯光/起落架需 riding 且启用 | ✅ |
| S2C | `ServerHelloAckPayload` | `PackSyncManager.onHello:125-136` | 先 `canSend`，否则 return | ✅ |
| S2C | `GuiStatePayload` | `VehicleService.handle:86-99`、`ProxyEntityController:516-518,536-538,595-597` | 全部 `canSend` 后发送 | ✅ |
| S2C | `ManifestPayload` | `PackSyncManager.sendManifest:240-248`、`onReload:209-233` | `canSend` + `manifestWithinCap` 512 KiB | ✅ |
| S2C | `AssetDataPayload` | `PackSyncManager:322-347` | `canSend`；`registerLarge` 8 MiB；服务端发送前复核 SHA-256/大小 | ✅ |
| S2C | `HudPayload` | `VehicleRuntime.tickTelemetryAndHud:700-735` | `canSend` 判定后发送；仅驾驶员 | ✅ |
| S2C | `PilotTelemetryPayload` | 同上 | `combined` 由 `canSend` 计算 | ✅ |
| S2C | `ProxyConfigPayload` | `VehicleRuntimeRegistry.sendConfigAndTelemetry:119-131`、`broadcastConfig:138-154` | `canSend` 后发送；仅 tracking viewer/owner | ✅ |
| S2C | `ProxyFlightParamsPayload` | 同上 | `canSend` | ✅ |
| S2C | `ProxyFlightLimitsPayload` | 同上 | `canSend` | ✅ |
| S2C | `ProxyTelemetryPayload` | `VehicleRuntime.tickTelemetryAndHud:727-733` | `canSend`；仅 tracking viewer | ✅ |
| S2C | `ProxyRemovePayload` | `VehicleRuntimeRegistry.notifyRemoved:301-304`、`STOP_TRACKING:86-91` | `canSend` | ✅ |

> 合计 20 个 payload（C2S 9、S2C 11），注册点见 `VehicleProtocol.register:88-94`（7 个）与 `VehicleNetworking.register:38-54`（13 个）。

---

## 4. 代码质量与可维护性

### 4.1 源文件行数 Top 15（非测试）

| 排名 | 文件 | 行数 |
| ---: | :--- | ---: |
| 1 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/definition/DefinitionLoader.java` | 1,727 |
| 2 | `flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/AirPhysicsSolver.java` | 1,588 |
| 3 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/VehicleNetworking.java` | 1,004 |
| 4 | `flymetothemcoo-adapter-262/src/client/java/dev/flymetothemcoo/adapter262/client/state/ClientProxyStateRegistry.java` | 844 |
| 5 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleService.java` | 790 |
| 6 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/net/VehicleProtocol.java` | 786 |
| 7 | `flymetothemcoo-adapter-262/src/client/java/dev/flymetothemcoo/adapter262/client/net/ClientModelCache.java` | 766 |
| 8 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleRuntime.java` | 758 |
| 9 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/ProxyEntityController.java` | 705 |
| 10 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/definition/PackZipLoader.java` | 560 |
| 11 | `flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/pack/PackSecurity.java` | 549 |
| 12 | `flymetothemcoo-adapter-262/src/client/java/dev/flymetothemcoo/adapter262/client/gui/VehicleGarageScreen.java` | 543 |
| 13 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/VehicleRuntimeRegistry.java` | 496 |
| 14 | `flymetothemcoo-adapter-262/src/main/java/dev/flymetothemcoo/adapter262/server/AdminVehicleCommands.java` | 490 |
| 15 | `flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/VehicleDefinition.java` | 473 |

模块规模：core 84 个主文件/10,150 行；api 15 个主文件/1,408 行；adapter-262（main+client）139 个主文件/25,837 行；mod 0 Java/24 个资源文件（331 KB）。

### 4.2 上帝类与复杂度

| 类 | 问题 | 影响 |
| :--- | :--- | :--- |
| `DefinitionLoader`（1,727 行） | 单类承载 schema v1–v4 全部字段解析、校验、迁移、兼容/弃用告警；约 56 个私有方法 | 修改任一字段需全量回归；单元测试 20 项不足以覆盖所有分支；Phase 6 新增 GROUND 字段会继续膨胀 |
| `AirPhysicsSolver`（1,588 行） | 多个 `flight_profile` 物理、油耗、姿态、碰撞、限高、失速告警集中在单类 | 近 50 次提交被修改 15 次，是最高热点文件；任何调参都可能影响全部机型 |
| `VehicleNetworking`（1,004 行） | 13 个 payload record + codec 全部集中 | 协议增删字段需改大文件；已有 `ProtocolV3CodecTest` 保护，但回归面大 |
| `ClientProxyStateRegistry`（844 行） | 客户端状态存储、插值、LOD、音效/门/灯状态混合 | 客户端渲染/状态回归热点（近 50 次提交 11 次） |

### 4.3 重复代码、死代码与遗留

| 项 | 证据 | 评估 |
| :--- | :--- | :--- |
| D9 遗留字段 `destroy_confirm_seconds` | `DefinitionLoader.java:256,276-278,313-315` 读取并 deprecated 告警；`VehicleDefinition.java:45,293` 保存；运行时无使用，仅 `DefinitionLoaderMigrationTest.java:44`、`PackZipLoaderTest.java:429` 断言 | 死字段，建议删除或仅保留迁移解析（P3） |
| 遗留常量 `MODEL_FORMAT_VERSION=1`、`DEFINITION_SCHEMA_VERSION=2` | `FlyMeToTheMcoo.java:23,32`，注释自标 legacy；仅 `FlyMeToTheMcooTest.java:12,18` 引用 | 版本语义易混淆（V3 schema 已是 4，V5 模型格式是 4.0–4.10 字符串），建议移除（P3） |
| 遗留访问器 `allPackAssets()` | `DefinitionManager.java:140`，注释 legacy；测试仍在用（`PackZipLoaderTest.java:71,285,490`） | 可接受，但应迁移测试到 `allAssets()` 后删除（P3） |
| 重复的“可选数值/字符串”辅助方法 | `DefinitionLoader.java:1492-1560`（`readSoundNumber`/`readTrailNumber`/`readTrailInt` 等） | 轻度重复，可抽公共解析器（P3） |
| TODO/FIXME/HACK/XXX | 全仓 `*.java` **0 个** | 健康 |
| 调试/探针残留 | `T5TrafficProbe` 双重 `DevHooks` 门控（`T5TrafficProbe.java:15-32`）；`VehicleBenchmark` 仅 `DevHooks.enabled()` 时注册（`FlyMeToTheMcooMod.java:38-40`） | 生产默认零启用，健康 |
| Phase 6 占位 | `GroundPlaceholderSolver` 明确标注占位（`:14-19`） | 预期行为，不是死代码 |

### 4.4 异常处理与线程安全

- **无 `printStackTrace`**（全仓 0 处）；`catch` 块多记录结构化日志或安全降级（如 `ClientSettings.java:67-68,91-92,126-127`、`PackZipLoader.java:196-201`、`BBModelLoader.java:72-74`）。
- **吞异常**：存在少量 `catch (IllegalArgumentException ignored)`，均用于 UUID/数字解析回退（`VehicleStore.java:63,259,299,328`、`VehicleService.java:714`、`BBTexture.java:62`），可接受。
- **tick 故障隔离缺失**：`VehicleRuntimeRegistry.tickServer`（`:349-374`）没有 per-runtime try/catch；这是 R-01 的直接证据。
- **渲染异常隔离不足**：`ProxyModelRenderer` 的 `submit`/`extractRenderState`、`BBModelRenderer.renderModel` 无 try/catch；`VehicleLightRenderer` 仅在纹理注册处捕获（`:417-450`）。模型加载失败有 fallback，但运行期渲染异常仍可能中断整帧（R-07）。
- **线程模型**：C2S handler 全部切主线程；`AssetTransferScheduler`/`TokenBucketRateLimiter`/`RequestDeduplicator` 按玩家 `synchronized`（`AssetTransferScheduler.java:35-83`、`TokenBucketRateLimiter.java:24-78`）；`McooFlightSimCompat` 用 `samplingThread` 校验线程归属（`:158-185`）。未发现明显 `ConcurrentModification` 风险；`VehicleRuntimeRegistry.storeVehicle` 已显式避免遍历时修改（`:235-247`）。

### 4.5 魔法数字与配置驱动边界

- **平台级常量合理**：`55.0 m/s` 极速上限（文档明确平台级保护）、`SAVE_INTERVAL=100`、`SCAN_INTERVAL=20`、`HUD_INTERVAL`、`MAX_SUMMON_DISTANCE=16`（规格允许 ≤16）。
- **应由包驱动但当前硬编码**：`GroundPlaceholderSolver` 的 `ENGINE_REACTION_SPEED=20`、`MIN_ACCELERATION=0.05`、`MAX_PITCH_DEGREES=75` 等（`:23-28`），属 Phase 6 占位；Phase 6 重构时应全部改为 `VehicleStat`/包字段。
- **客户端体验常量**：`CameraSettingsModal`、`VehicleHud` 的布局/颜色常量属 UI 设计 token，不构成配置驱动违规。

### 4.6 Immersive Aircraft 移植完整性

- 代码中至少 20 个类明确标注 `Ported from ImmersiveAircraft 26.2 (GPL-3.0)`：`MouseFlight`、`VehicleCameraTransform`、`CameraMixin`、`GameRendererMixin`、`HudMixin`、`LocalPlayerMixin`、`BBAnimation`、`BBAnimator`、`BBKeyframe`、`BBModel`、`BBModelRenderer`、`BbUtil`、`DeferredRenderBuffer`、`BBAnimationVariables`、`ModelPartRenderHandler`、`AirPhysicsSolver` 等。
- `AirPhysicsSolver` 覆盖 `AIRPLANE`/`AIRSHIP`/`ROTORCRAFT`/`QUADCOPTER`/`HELICOPTER`/`SPACESHIP`；`GroundPlaceholderSolver` 是唯一明确的“自造占位”，且文档声明 Phase 6 替换。
- 未发现将 IA 成熟物理替换为简化自造实现的迹象；`NOTICE` 与文件头均保留 GPL 署名。
- 缺口：没有单独的“IA 上游差异清单/跟进机制”文档；`VEHICLE_PACK_SPEC.md:1397-1488` 有类映射与处置策略，但未记录每个移植类的具体差异与上游 cherry-pick 流程（P3）。

---

## 5. 依赖与版本迁移风险

### 5.1 外部依赖清单

| 依赖 | 版本 | 许可证 | 锁定 | 打包方式 |
| :--- | :--- | :--- | :---: | :--- |
| Minecraft Java Edition | 26.2 | Mojang EULA | ✅ | 不打包 |
| Fabric Loader | 0.19.3 | Apache-2.0 | ✅ | 不打包 |
| Fabric API | 0.161.0+26.2 | Apache-2.0 | ✅ | 不打包 |
| HiOre（adapter/components/core/layout/theme） | 26.53.62+26.2 | LGPL-3.0-only | ✅ | **独立客户端依赖，不 JiJ**（`flymetothemcoo-adapter-262/build.gradle:29-35`） |
| MathParser.org-mXparser | 5.2.1 | BSD 2-Clause（NOTICE 声明） | ✅ | **JiJ**（`:37-38`） |
| JUnit Jupiter | 5.14.4 | EPL-2.0 | ✅ | 仅测试 |
| JUnit Platform Launcher | 1.14.4 | EPL-2.0 | ✅ | 仅测试 |
| Gradle | 9.8.2 | Apache-2.0 | ✅ | 构建工具 |
| Fabric Loom | 1.19.4 | Apache-2.0 | ✅ | Gradle 插件 |
| Java | 25（Zulu 25.0.4） | GPL-2.0+CE | ✅ | 运行时 |

### 5.2 MC 26.x 迭代冲击面

| 指标 | 数值 | 证据 |
| :--- | ---: | :--- |
| `import net.minecraft.*` 行数 | **411** | `grep -rh '^import net.minecraft' flymetothemcoo-adapter-262/src | wc -l` |
| 独立 MC 类引用数 | **120** | 同上 `sort -u | wc -l` |
| `import net.fabricmc.*` 行数 | **58** | 同上 |
| Mixin 类数 | **21** | `grep -rl '@Mixin(' ... | wc -l` |
| Mixin 注入注解数 | **33** | `Inject/Redirect/ModifyVariable/ModifyArg/ModifyArgs/Overwrite/Accessor/Invoker` |

### 5.3 Mixin 清单

| # | Mixin 类 | 目标类 | 注入点/方式 | 脆弱度 |
| ---: | :--- | :--- | :--- | :---: |
| 1 | `ChunkMapMixin` | `ChunkMap` | `addEntity` `@ModifyVariable` STORE ordinal 0 | 中 |
| 2 | `EntityDimensionsMixin` | `Entity` | `getDimensions` `@Inject` HEAD cancellable；`positionRider` HEAD cancellable | **高**（实体尺寸/座位核心） |
| 3 | `EntityRenderDistanceMixin` | `Entity` | `shouldRenderAtSqrDistance` HEAD cancellable | 中 |
| 4 | `HappyGhastSoundMixin` | `HappyGhast` | `addPassenger`/`removePassenger` `@Redirect` `Level.playSound` | 中 |
| 5 | `LivingEntityDimensionsMixin` | `LivingEntity` | `getDimensions` HEAD cancellable | **高** |
| 6 | `LivingEntityDismountMixin` | `LivingEntity` | `dismountVehicle` `@Redirect` `Entity.getDismountLocationForPassenger` | **高**（下马路径） |
| 7 | `LivingEntitySpearMixin` | `LivingEntity` | `stabAttack` `@Redirect` `Entity.isPassenger` | 中 |
| 8 | `PlayerMixin` | `Player` | `wantsToStopRiding` HEAD cancellable；`updatePlayerPose` `@ModifyArg` `setPose` | 中 |
| 9 | `CameraMixin` | `Camera` | `alignWithEntity` HEAD / INVOKE `getMaxZoom` / `@Redirect move(FFF)` / TAIL；`update` TAIL（**5 处**） | **最高** |
| 10 | `EntityInterpolationMixin` | `Entity` | `moveOrInterpolateTo` HEAD cancellable | **高**（26.2 新插值路径） |
| 11 | `EntityMoveMixin` | `Entity` | `move(MoverType, Vec3)` HEAD cancellable | **高** |
| 12 | `EntityOldPosMixin` | `Entity` | `setOldPosAndRot()` TAIL | **高**（相机/渲染双字段） |
| 13 | `GameRendererMixin` | `GameRenderer` | `renderLevel` HEAD；`@ModifyArgs` `bobHurt(...)` | **高**（签名长、参数类型多） |
| 14 | `HudMixin` | `Hud` | `extractCrosshair` HEAD/RETURN | 中 |
| 15 | `HudOverlayMessageMixin` | `Hud` | `setOverlayMessage` `@ModifyVariable` HEAD argsOnly | 中 |
| 16 | `KeyMappingClickCountAccessor` | `KeyMapping` | `clickCount` `@Accessor` ×2 | 低 |
| 17 | `LivingEntityRenderStateMixin` | `LivingEntityRenderState` | 无注入（接口/鸭子类型扩展） | 低 |
| 18 | `LivingEntityRendererMixin` | `LivingEntityRenderer` | `extractRenderState` TAIL；`setupRotations` TAIL | **高**（渲染状态/旋转） |
| 19 | `LocalPlayerMixin` | `LocalPlayer` | `getViewYRot` HEAD cancellable；`isCrouching` HEAD cancellable | 中 |
| 20 | `MouseHandlerMixin` | `MouseHandler` | `turnPlayer` TAIL | 中 |
| 21 | `PilotKeyDispatchMixin` | `KeyMapping` | `click` HEAD cancellable；`set` HEAD cancellable | 中 |

**最脆弱的 5 个注入点**：`CameraMixin`（`alignWithEntity` 5 处，26.2 相机内部实现细节）、`GameRendererMixin`（`bobHurt` 长签名）、`EntityDimensionsMixin`（`positionRider` 座位计算）、`LivingEntityRendererMixin`（`extractRenderState`/`setupRotations`）、`EntityOldPosMixin`/`EntityInterpolationMixin`（26.2 新增的 `xo/xOld` 与 `moveOrInterpolateTo` 语义）。

### 5.4 HiOre 依赖

- 使用包：`dev.hiore.components.*`（`OreModal`/`OreButton`/`OreModelPreview`/`OreToggle`/`OreItemSlot`/`OreBox`/`OreKeybind` 等）、`dev.hiore.layout.LayoutStyle`、`dev.hiore.theme.*`、`dev.hiore.core.geom.Rect2f`、`dev.hiore.api.FitPolicy`、`dev.hiore.adapter262.*`（`HiOreHost`/`OreGuiScale`/`IModelPreviewRenderer`/`HiOreScreenRegistry`/`Fabric26*`）。
- **未发现** `dev.hiore.internal` / `dev.hiore.impl` 等非公开包引用。
- **版本检测不足**：`HiOreSupport.isAvailable()` 只做 `isModLoaded("hiore")`（`HiOreSupport.java:34-40`），`MINIMUM_VERSION = "26.53.62+26.2"` 仅用于提示文本，**未做版本比较**。若玩家安装旧版 HiOre，可能直接类加载/方法缺失异常，而不是安全降级（P2，R-06）。

### 5.5 Java 25 / Loom 1.19.4 特性依赖

- `compatibilityLevel = "JAVA_25"`（`flymetothemcoo.mixins.json:5`、`flymetothemcoo.client.mixins.json:5`）。
- Java toolchain 25 + `options.release=25`（`build.gradle:27-36`）。
- 无 preview 特性、无 `sun.misc.*`、无反射访问 JDK 内部 API；反射仅用于 MC `GuiGraphicsExtractor` 私有字段（`GuiRenderStateAccess.java:36-73`），这是版本迁移的额外脆弱点（MC 内部字段名变化会失败）。
- Loom `1.19.4` 的 `customMinecraftMetadata` 离线逃生门（`flymetothemcoo-adapter-262/build.gradle:9-13`）依赖环境变量 `FLYME_MINECRAFT_METADATA`，CI 可复现需固定该元数据源（P3）。

---

## 6. 文档与事实源一致性

### 6.1 单一事实源检查（`docsCheck` 自动化项全部通过）

`./gradlew.bat docsCheck --console=plain` → `docsCheck OK (version=26.44.83+26.2, active_docs=7)`。
- `PLAN.md:14` 当前版本与 `gradle.properties:15` 一致（26.44.83+26.2）。
- `REQUIREMENTS.md:3` 状态 v0.44 与变更记录 `:336` 的 0.44 条目一致。
- `README.md` 无 `AGENTS.md`/`PLAN.md`/`REQUIREMENTS.md`/`Phase` 等内部引用（docsCheck 第 7 项）。
- `docs/archive/FEASIBILITY.md`、`docs/archive/HIORE_3D_PREVIEW_REQUIREMENTS.md` 均在归档目录；G1–G5 证据存在（docsCheck 第 5 项）。

### 6.2 文档与代码漂移（人工抽查，按严重度）

| # | 文档声明 | 代码/仓库现实 | 严重度 |
| ---: | :--- | :--- | :---: |
| 1 | `AGENTS.md:11`：“当前仓库代码处于**前期技术验证（PoC）收尾阶段**，待剩余技术细节验证完成后全面转向平台化开发（规格待 `VEHICLE_PACK_SPEC.md` 落档）” | `PLAN.md:17-20`：Phase 5 已完成、当前版本 26.44.83、下一阶段 Phase 6；`VEHICLE_PACK_SPEC.md` 已 v1.17 落档 | **P1** |
| 2 | `AGENTS.md:36-44` 模块边界只列 `core`/`adapter-262`/`mod`，未列 `flymetothemcoo-api` | `settings.gradle:14` 已 include API；`flymetothemcoo-adapter-262/build.gradle:43-44` 已 JiJ 依赖；`PLAN.md:102`/`REQUIREMENTS.md:314` 已记录 API 模块 | **P1** |
| 3 | `REQUIREMENTS.md:194-229` §5/§6 仍写“PoC v2 → 平台化 v3”“当前前期验证代码采用 schema v2”“当前 PoC 已验证基线（协议 v2）”“平台化 schema v3 演进方向（待冻结）” | 代码 `FlyMeToTheMcoo.java:11-17`：`PROTOCOL_VERSION="4"`、`SCHEMA_VERSION=4`；`VEHICLE_PACK_SPEC.md` 已冻结 schema v4/协议 v4 | **P1** |
| 4 | `REQUIREMENTS.md:23-24` 两阶段范围仍称“前期技术验证（PoC，即将收尾）”“平台化正式一期（详规待 VEHICLE_PACK_SPEC.md 落档）” | Phase 5 已完成；平台化已经落地 5 个阶段 | P2 |
| 5 | `HIORE_GUI_EXTENSION_REQUIREMENTS.md:3`、`GUI_DESIGN_MAPPING.md:3`、`HIORE_MODEL_PREVIEW.md:3` 均以 HiOre `26.45.52+26.2` 为基线 | 当前依赖 HiOre `26.53.62+26.2`（`gradle.properties` 与 `build.gradle:31-35`） | P2（接口向后兼容，但文档滞后） |
| 6 | `README.md:93-97` 列出三个示例包：`双翼机.zip`、`竹跃机.zip`、`水滴.zip` | 仓库 `examples/` 仅 `droplet`（`examples/droplet/*`，5 个文件）；其余两个只在本地 `载具包/`（gitignored）或发行附件 | P3 |
| 7 | `PLAN.md:20`：“发行附件包括安装 JAR、独立 API JAR 及其源码和 Javadoc、完整对应源码和三个独立示例载具包” | 当前构建产物 `flymetothemcoo-api-26.44.83+26.2-javadoc.jar` 等存在；但 `examples/` 源码级仅 droplet，无法从仓库直接重建三个示例包 | P3 |
| 8 | `FABRIC.MOD.JSON` `fabric-api: "*"`（`fabric.mod.json:30`） | `README.md:55` 要求 `>=0.161.0+26.2` | P3 |

### 6.3 FR/D 决策抽查（≥10 条）

| 决策/需求 | 代码证据 | 结论 |
| :--- | :--- | :---: |
| D1 GPL-3.0-only + LICENSE/NOTICE/源码 | `LICENSE`/`NOTICE`/`fabric.mod.json:10`；`verifyReleaseJar` 校验 | ✅ |
| D2 未装客户端仅观察 | 全 S2C `canSend`；`ClientHandshake` legacy/timeout 降级（`ClientHandshake.java:40-140`） | ✅ |
| D3 AIR 幼年快乐恶魂红 / GROUND 矿车黄 | `ProxyEntityAdapter.java:69-149`（`setBaby(true)`、`TeamColor.RED/YELLOW`） | ✅ |
| D4 燃料 1 物品=+1、包配置容量/距离 | `FuelEntry`/`InventoryEconomy.refuel`/`VehicleService.refuel:277-320` | ✅ |
| D5 HiOre 3D 预览通用控件 | `OreModelPreview`/`IModelPreviewRenderer` 引用；`HIORE_MODEL_PREVIEW.md` 契约 | ✅ |
| D6 血量归零不摧毁、最低耐久滑行 | `AirPhysicsSolver.applyDamage:1389-1394`（`health = max(minDurability, health - amount)`）；`healthOk:1417` | ✅ |
| D7 即时完成、无 CD/队列 | `VehicleService.research/submit/craft/repair/refuel` 无排队/冷却；`VehicleRequestGate` 仅限频 | ✅ |
| D8 单 ACTIVE、自动收纳旧车、无召唤 CD | `ProxyEntityController.spawnForInstance:222` `storeAllActiveForOwner`；`summon:341` `onGround` 校验；无 CD | ✅ |
| D9 弃用主动销毁 | 无 `ACTION_DESTROY`；`VehicleProtocol.MAX_ACTION=9`（`:40`）；`DefinitionLoader` 仅兼容解析 `destroy_confirm_seconds` | ⚠️ 功能合规，但遗留字段未清理 |
| D10 HUD 五项、四角可关 | `VehicleHud.java:85-97`（speed/fuel/health/throttle/altitude）；`HudElementRegistry` 注册（`FlyMeToTheMcooClient.java:103-105`） | ✅ |
| D11 客户端缓存仅来自当前服务器、SHA-256 | `ClientModelCache`（`serverCacheKey`/`pruneDiskCache`/SHA-256）；`PackSyncManager.serverCacheKey` | ✅ |
| D13 删除定义清理实例/代理/制造槽、不返还 | `VehicleCleanup.cleanupRemovedDefinitions:40-95`；`PackCleanupPlan.purgeRemovedDefinitions` | ✅ |
| D14 只用原版粒子、不注册 SoundEvent | `ParticleTypes.CRIT`/`FIREWORK`；`SoundEvent.createVariableRangeEvent`；无 `Registry.register` | ✅ |
| D15 能搬尽搬 IA | 20+ 类标注 IA 移植；`AirPhysicsSolver` 多剖面完整 | ✅ |
| D16 1 包 1 载具 zip、仅服主投放、license/author | `DefinitionManager`/`PackZipLoader`；`DefinitionLoader` `requireAuthorLicense`（`:152-161`）；无 GUI 上传 payload | ✅ |
| D17 统一碰撞箱、绝对 Y、自定义相机 | `ProxyEntityAdapter.applyCommonHitboxAndSeat`；`VehicleDefinition.altitudeMaxY`；`SeatCameraConfig` | ✅ |
| FR-13 启动检测 ImmersiveAircraft 共存并提示 | **全仓 `isModLoaded` 仅 `hiore` 与 `elytra_flight_simulator`**（`HiOreSupport.java:38`、`McooFlightSimCompat.java:56`）；无 `immersive_aircraft` 检测 | ❌ 缺失 |
| FR-14 GROUND 预留 | `GroundPlaceholderSolver` + `VehicleType.GROUND` + 矿车代理 | ✅ 占位 |

### 6.4 Wiki 与证据组织

- `docs/wiki/Flight-Control-API.md` 标题为“API 1.2”，与 `FlyMeApi.API_VERSION = "1.2"`（`FlyMeApi.java:38`）和 `FlyMeApiTest.java:29` 一致；示例 jar 文件名使用当前版本 `26.44.83+26.2`（`docs/wiki/Flight-Control-API.md:18`），与 `gradle.properties` 一致。
- `docs/evidence/`：103 个文件（含 74 个 PNG、多个 `.md` 与 `.log`），按阶段命名（G1–G5、T1–T5、Phase2–5、Playtest 系列）。T5/Phase5 证据包含环境、命令、日志片段与 SHA-256，可复核性较好。
- 但 `docs/evidence/T5-perf-bandwidth.md:24` 与 `Phase5-release-verification.md:12` 的性能数据分别对应 **26.14.5 / 26.20.7**，不是当前 26.44.83；README/PLAN 未在性能声明处标注“历史版本数据”（P1，R-03）。
- `docs/evidence/` 中无空文件；存在 `api-1.1/`、`api-1.2/` 目录与同名 `.md` 的混合组织，命名不够统一（P3）。

---

## 7. 仓库卫生

### 7.1 跟踪文件与 `.gitignore`

| 检查项 | 结果 |
| :--- | :--- |
| `git ls-files` 文件数 | **503** |
| 是否误跟踪 `build/`、`run/`、`logs/`、`.gradle/`、`.arts/`、`.codeartsdoer/`、`.security/`、`.research/`、`载具包/` | **无**（`git ls-files | grep -E '^(build/|run/|...)'` 无输出） |
| `.gitignore` 覆盖验证 | `git check-ignore -v` 对 `flymetothemcoo-adapter-262/logs/test.log`（`.gitignore:25 logs/`）、`flymetothemcoo-adapter-262/run/world/level.dat`（`:9 */run/`）、`build/tmp/x`（`:2 build/`）、根 `logs/latest.log`（`:25 logs/`）、根 `run/world/x`（`:8 run/`）、`.arts/x`（`:14`）、`.codeartsdoer/x`（`:15`）、`.research/x`（`:16`）、`.security/x`（`:17`）、`载具包/test.zip`（`:18`）全部命中 | ✅ 完整 |
| 密钥/凭据 | `grep -rniE '(password|secret|token|api[_-]?key|credential)'` 仅命中 `TokenBucketRateLimiter` 等业务词与测试路径字符串，无真实密钥 | ✅ |
| 个人路径 | `git grep 'C:\\Users|D:\\WorkSpace'` 无匹配 | ✅ |

### 7.2 仓库体积

| 指标 | 结果 |
| :--- | :--- |
| 跟踪文件最大体积 Top 5 | 656,732 B `docs/evidence/t1-two-air-models.png`；653,882 B `t2-after-d13-delete.png`；653,748 B `t1-after-remove.png`；651,333 B `t2-disk-packs-render.png`；622,894 B `t2-after-texture-reload.png` |
| 是否有 >1 MB 跟踪文件 | 无；Top 20 均为 `docs/evidence/*.png`，最大约 0.63 MB |
| 历史最大 blob | 656,732 B（`git rev-list --objects --all` 全历史扫描，无更大对象） |
| `.git` 体积 | `du -sh .git` = **39 MB**；`git count-objects -vH`：loose 29.69 MiB，in-pack 425.13 KiB，2 packs，loose 4,638 objects（可 `git gc` 收敛，非风险） |

### 7.3 提交历史与热点（近 50 条）

| 指标 | 结果 |
| :--- | :--- |
| 近 50 条类型 | **fix 20（40%）**、feat 13（26%）、docs 10（20%）、merge/描述 7（14%） |
| 改动频率 Top 10 | `PLAN.md` 45；`gradle.properties` 36；`REQUIREMENTS.md` 33；`README.md` 25；`VEHICLE_PACK_SPEC.md` 24；`AirPhysicsSolver.java` 15；`ClientProxyStateRegistry.java` 11；`VehicleNetworking.java` 10；`McooFlightSimCompat.java` 9；`VehicleInputSender.java` 9 |
| 解读 | 文档随发布同步频繁（健康）；但 `AirPhysicsSolver` 是绝对代码热点（飞行手感调参），`ClientProxyStateRegistry`/`VehicleNetworking`/`McooFlightSimCompat` 为跨版本/兼容热点；fix 占比 40% 说明仍在高频修正期，Phase 6 前应加强物理与兼容回归测试 |

---

## 8. 长期维护风险登记表

> 严重度定义：**P0 阻断**（无法发布/数据损坏/安全漏洞）；**P1 高**（影响稳定性、可维护性或发布合规，需在下一阶段前处理）；**P2 中**（可控但有明确触发场景）；**P3 低**（技术债/文档/体验优化）。
> 工作量：S（<1 天）、M（1–3 天）、L（>3 天）。

| ID | 标题 | 类别 | 严重度 | 可能性 | 证据 | 触发场景 | 建议缓解 | 工作量 | 建议阶段 |
| :--- | :--- | :--- | :---: | :---: | :--- | :--- | :--- | :---: | :--- |
| **R-01** | 服务端 tick 缺少单载具异常隔离 | 架构/稳定性 | **P1** | 中 | `VehicleRuntimeRegistry.java:349-374`：`runtime.tick()` 无 try/catch，仅外层 `finally` 记录耗时；`VehicleRuntime.tick:444-518` 无兜底 | 任一载具运行时异常（物理 NaN、遥测序列化、代理状态异常）时，Fabric `START_SERVER_TICK` 回调冒泡，可能导致服务器 tick 中断/崩溃 | 在 per-runtime 循环内包 try/catch，记录 `event=runtime.tick_failed` 并隔离该实例；对 `scan`/`sendConfigAndTelemetry` 同样加边界保护 | M | **Phase 6 前必须** |
| **R-02** | 文档事实源滞后（AGENTS/REQUIREMENTS） | 文档/维护 | **P1** | 高 | `AGENTS.md:11` PoC 收尾；`AGENTS.md:36-44` 缺 api；`REQUIREMENTS.md:194-229` schema v2/协议 v2/v3 目标 | 新会话/新成员按文档实施，可能回退到旧 schema/协议；Phase 6 设计输入失真 | 更新 `AGENTS.md` §1/§2（补 api 模块与依赖方向）、`REQUIREMENTS.md` §5/§6 为 v4 现状；在 `docsCheck` 增加“AGENTS 模块表包含 settings.gradle 全部 include”检查 | M | **Phase 6 前必须** |
| **R-03** | 性能实测证据停留在旧版本 | 性能/合规 | **P1** | 高 | `T5-perf-bandwidth.md:24` 版本 26.14.5；`Phase5-release-verification.md:12` 版本 26.20.7；`gradle.properties:15` 当前 26.44.83；`AirPhysicsSolver` 近 50 次提交修改 15 次 | 新增/重调物理、55 m/s 上限、直升机/航天器剖面后，100 实例 tick 可能回升至 >1 ms；铁律十一缺当前版本数据 | 用 `VehicleBenchmark`/T5 流程在 26.44.83 复测 100 实例 tick 与带宽，更新 `docs/evidence/`；在 `PLAN.md` 标注数据对应版本 | M | **Phase 6 前必须** |
| **R-04** | MC 26.x 升级冲击面大（Mixin/内部 API） | 版本迁移 | **P1** | 高 | 411 条 MC import/120 个类、21 Mixin/33 注入；最脆弱 `CameraMixin:122-316`、`GameRendererMixin:40-50`、`EntityDimensionsMixin:129-137`、`LivingEntityRendererMixin:23-38`、`EntityOldPosMixin:29` | MC 26.3/26.4 发布时，`alignWithEntity`/`bobHurt`/`positionRider`/`extractRenderState` 签名或调用顺序变化，Mixin 应用失败或行为回归 | 建立 Mixin 回归清单与 `@Inject` 目标方法快照测试；升级前先跑 `runClient` 最小场景；把相机/渲染 Mixin 抽为可替换适配层 | M | **Phase 6 前必须**（至少清单与回归脚本） |
| **R-05** | adapter 关键生命周期无单测，GROUND 无测试 | 测试 | **P1** | 中 | 85 个测试类中无 `VehicleServiceTest`/`VehicleRuntimeTest`/`VehicleRuntimeRegistryTest`/`VehicleCleanupTest`/`DefinitionManagerTest`/`PackSyncManagerTest`；`GroundPlaceholderSolver` 无测试 | Phase 6 引入 GROUND 解析器/物理时，生命周期/清理/同步回归只能靠实机发现 | 先为 `VehicleService` 动作分支、`VehicleCleanup` D13、`DefinitionManager.reloadWithReport` 原子性、`PackSyncManager` 握手/限速建单测；为 GROUND 求解器预置包驱动测试 | M | **Phase 6 前必须** |
| **R-06** | HiOre 只检测“是否安装”，不检测版本 | 兼容/降级 | **P2** | 中 | `HiOreSupport.java:34-40` `isAvailable()` 仅 `isModLoaded("hiore")`；`MINIMUM_VERSION="26.53.62+26.2"` 仅用于提示文本；`fabric.mod.json:33-35` 仅 `recommends` | 玩家安装旧版 HiOre（如 26.45.52）时，`HiOreScreens` 引用新 API 可能 `NoSuchMethodError`/`ClassNotFoundException`，违背“安全降级” | 用 `FabricLoader.getModContainer("hiore").getMetadata().getVersion()` 比较 `MINIMUM_VERSION`；不满足时走 `notifyMissing` 并禁用 GUI | S | 可并行 |
| **R-07** | 客户端渲染热路径每帧分配、无渲染异常兜底、无客户端性能实测 | 性能/渲染 | **P2** | 中 | `DeferredRenderBuffer.java:20-33` 每 `submit` 创建 `List.copyOf` 与 `new PoseStack()`；`ProxyModelRenderer`/`BBModelRenderer` 无 try/catch；无客户端 FPS/帧时间证据 | 多载具同屏（50+）或复杂模型时，GC 抖动/掉帧；模型损坏可能导致整帧渲染异常 | 复用 `DeferredRenderBuffer`/`PoseStack` 实例或对象池；在 `ProxyModelRenderer.submit` 外层加 try/catch 回退原版代理；补客户端帧时间实测证据 | M | 可并行（Phase 6 中） |
| **R-08** | 协议字符串长度上限缺失 | 安全/健壮性 | **P2** | 低 | `VehicleProtocol.java:193-201` `defId/instanceId/itemId` 无 `readUtf(max)`；`:417-458` `GuiStatePayload` 多处 `readUtf()` 无 max；规格 §6.1 要求字符串最大长度 | 恶意/异常客户端发送超长字符串（默认 32767 上限）造成内存/日志压力；S2C 异常数据导致客户端解码错误 | 所有 `writeUtf`/`readUtf` 成对加明确 max（defId/instanceId ≤128、message ≤512、description ≤512 等），并加 codec 负向测试 | S | 可并行 |
| **R-09** | 代理位置/旋转写入分散，偏离铁律七字面 | 架构/一致性 | **P2** | 高 | 铁律七称“位置与旋转只由 `ProxyEntityController` 写入”；`VehicleRuntime.java:689-696` 每 tick 直接 `proxy.setPos`/`setDeltaMovement` | 后续开发者按铁律七理解可能新增第二写入点；与 `VehicleRuntime` 现有写入冲突导致抖动/回放异常 | 明确“唯一写入”指服务端控制链：把 `applyToEntity` 收口为 `ProxyEntityController.applyPose(...)` 或更新铁律七表述并加注释/静态检查 | S/M | 可并行 |
| **R-10** | `DefinitionLoader`/`AirPhysicsSolver` 上帝类 | 可维护性 | **P2** | 高 | `DefinitionLoader.java` 1,727 行/约 56 方法；`AirPhysicsSolver.java` 1,588 行 | Phase 6 新增 GROUND 字段/物理时继续膨胀，评审与回归成本高；单点冲突 | 按 schema 段拆 `DefinitionLoader` 为 `ModelSectionReader`/`PhysicsSectionReader`/`EconomySectionReader` 等；按 profile 拆 `AirPhysicsSolver` 策略类（已有 `VehiclePhysicsSolverRegistry` 入口） | L | 长期 |
| **R-11** | FR-13 ImmersiveAircraft 共存检测缺失 | 兼容/文档 | **P2** | 中 | 全仓 `isModLoaded` 仅 `hiore`（`HiOreSupport.java:38`）与 `elytra_flight_simulator`（`McooFlightSimCompat.java:56`）；无 `immersive_aircraft` | 与 IA 同时安装时可能出现双物理/双渲染/按键冲突，但无启动提示，用户误判 | 在 client init 检测 `FabricLoader.isModLoaded("immersive_aircraft")`，打印一次性 WARN 并提示已知兼容边界 | S | 可并行 |
| **R-12** | `ClientHello` 服务端无频率限制 | 网络/滥用 | **P2** | 低 | `PackSyncManager.onHello:124-176` 每次都构建 Manifest（遍历全部定义/资产）；无 per-player cooldown（`manifestGate` 只限制发送，不限制构建） | 恶意客户端高频 Hello（客户端正常 1 Hz×10，但服务端不信任客户端）造成 CPU 抖动；50+ 包时更明显 | 为 Hello 增加与 `syncGate` 类似的 5 s CooldownGate（协议不匹配可更短），并在构建 Manifest 前短路 | S | 可并行 |
| **R-13** | 客户端磁盘缓存无全局容量上限/旧服务器不清理 | 资源 | **P2** | 中 | `ClientModelCache.java:730-754` `pruneDiskCache` 只清理当前 `serverKey` 下不在 manifest 的 `.bin`；无总量/目录数上限，旧服务器目录保留 | 长期切换多个服务器/大量包后，`config/flymetothemcoo/cache` 无限增长 | 增加磁盘配额（如 256 MiB）与旧 serverKey LRU 清理；启动时扫描并限额 | S | 长期 |
| **R-14** | D9 遗留字段与遗留版本常量 | 代码卫生 | **P3** | 高 | `destroyConfirmSeconds`（`DefinitionLoader.java:256,276-278,313-315`、`VehicleDefinition.java:45,293`）；`MODEL_FORMAT_VERSION=1`/`DEFINITION_SCHEMA_VERSION=2`（`FlyMeToTheMcoo.java:23,32`） | 新代码误用旧常量/字段；协议/文档评审困惑 | Phase 6 清理：删除死字段与常量；迁移测试；保留必要的 v1/v2 解析路径 | S | 长期 |
| **R-15** | Gradle 10 兼容性（`Task.project` 执行期访问） | 构建 | **P3** | 高 | `--warning-mode all` 2 条 `Invocation of Task.project at execution time`；`flymetothemcoo-api/build.gradle:19-22`、`flymetothemcoo-adapter-262/build.gradle:60-63,99-101` | 升级 Gradle 10 时构建失败；无法启用 configuration cache | 改为在配置期捕获 `version`/`licenseFile` 等值到局部变量，doLast 只用捕获值；启用 configuration cache 做验证 | S | 长期 |
| **R-16** | `fabric-api: "*"` 与 README 最低版本不一致 | 依赖声明 | **P3** | 中 | `fabric.mod.json:30` `"fabric-api": "*"`；`README.md:55` `>= 0.161.0+26.2` | 玩家使用旧 Fabric API 时可能缺 API 方法，启动失败但不明确 | 将 `fabric.mod.json` 改为 `">=0.161.0+26.2"`（或与实际编译基线一致） | S | 长期 |
| **R-17** | 示例包版本化不完整 | 发布/复现 | **P3** | 中 | `examples/` 仅 `droplet`；`README.md:93-97` 三个示例包；`载具包/` 被 gitignore | 新环境无法从源码仓库重建两个示例包；Release 资产与源码不一致时难以排查 | 将三个示例包源码（或构建脚本）纳入 `examples/`；或在 README 注明仅 Release 提供 | S/M | 长期 |
| **R-18** | HiOre 需求/设计文档停留在 26.45.52 | 文档 | **P3** | 高 | `HIORE_GUI_EXTENSION_REQUIREMENTS.md:3`、`GUI_DESIGN_MAPPING.md:3`、`HIORE_MODEL_PREVIEW.md:3` 均 26.45.52；当前 26.53.62 | 排查 HiOre 行为差异时误以为旧 API 仍为基线 | 在文档头部增加“历史基线/当前依赖版本”双行，或更新到 26.53.62 并标注兼容范围 | S | 长期 |
| **R-19** | `org.gradle.parallel=false` 无原因说明 | 构建 | **P3** | 高 | `gradle.properties:2` | 后续维护者误删或误改导致构建不稳定/内存问题 | 在 `gradle.properties` 加注释说明原因（如 Loom 多项目内存/锁竞争） | S | 长期 |
| **R-20** | 物理/兼容热点文件反复修改，fix 占比 40% | 维护/回归 | **P3** | 高 | 近 50 提交：fix 20/50；`AirPhysicsSolver.java` 15 次、`ClientProxyStateRegistry.java` 11 次、`VehicleNetworking.java` 10 次、`McooFlightSimCompat.java` 9 次 | 物理调参/兼容修复继续高频，回归靠实机，CI 无法捕获手感回归 | 为物理剖面建立数值快照测试（速度/角速度/油耗的 golden values）；把兼容层关键路径纳入自动化 | M | 长期 |

---

## 9. 建议的整改路线

### 9.1 Phase 6 前必须处理（阻断项）

| 顺序 | 事项 | 关联风险 | 预估 |
| ---: | :--- | :--- | :---: |
| 1 | 为 `VehicleRuntimeRegistry.tickServer` 增加 per-runtime try/catch 与结构化 `event=runtime.tick_failed` 日志，确保单实例异常不中断整服 | R-01 | M |
| 2 | 同步 `AGENTS.md` §1/§2 与 `REQUIREMENTS.md` §5/§6 到 schema v4/协议 v4/Phase 5 完成状态；补 `flymetothemcoo-api` 模块边界与依赖方向 | R-02 | M |
| 3 | 在 26.44.83 复测 T5 100 实例 tick 与带宽，更新 `docs/evidence/`，并在 `PLAN.md` 标注数据版本 | R-03 | M |
| 4 | 建立 MC 26.x Mixin/内部 API 回归清单（21 Mixin + 5 个最脆弱注入点），升级前按清单验证 | R-04 | M |
| 5 | 为 `VehicleService`/`VehicleCleanup`/`DefinitionManager`/`PackSyncManager`/`GroundPlaceholderSolver` 补关键路径单测 | R-05 | M |

### 9.2 可并行（Phase 6 中）

- R-06 HiOre 版本校验（S）
- R-07 客户端渲染对象复用 + `ProxyModelRenderer` 异常兜底 + 客户端帧时间实测（M）
- R-08 协议字符串长度上限补齐（S）
- R-09 代理位置写入收口/铁律七表述同步（S/M）
- R-11 IA 共存检测（S）
- R-12 ClientHello 服务端限频（S）

### 9.3 长期（技术债与体验）

- R-10 拆分 `DefinitionLoader`/`AirPhysicsSolver`（L）
- R-13 客户端缓存磁盘配额（S）
- R-14 清理 D9 遗留字段/版本常量（S）
- R-15 Gradle 10 兼容（S）
- R-16 `fabric-api` 最低版本声明（S）
- R-17 示例包源码化（S/M）
- R-18 HiOre 文档基线更新（S）
- R-19 `parallel=false` 注释（S）
- R-20 物理 golden-value 快照测试与兼容层自动化（M）

---

## 附录 A：执行过的命令与原始输出摘录

### A.1 构建

```text
$ ./gradlew.bat build --console=plain
...
> Task :flymetothemcoo-adapter-262:verifyReleaseJar
> Task :flymetothemcoo-adapter-262:build
> Task :flymetothemcoo-api:verifyApiJar
> Task :flymetothemcoo-api:build
...
Deprecated Gradle features were used in this build, making it incompatible with Gradle 10.
BUILD SUCCESSFUL in 11s
31 actionable tasks: 3 executed, 28 up-to-date
EXIT_CODE=0
```

### A.2 单测

```text
$ ./gradlew.bat test --console=plain
...
BUILD SUCCESSFUL in 11s
16 actionable tasks: 16 up-to-date

$ ./gradlew.bat test --rerun-tasks --console=plain
...
BUILD SUCCESSFUL in 19s
16 actionable tasks: 16 executed
EXIT_CODE=0
```

JUnit XML 汇总（去重 85 个测试类）：

```text
files=85 tests=447 failures=0 errors=0 skipped=0 time=2.81s
Top: AirPhysicsSolverTest=27, CameraAttitudeMathTest=21, DefinitionLoaderTest=20,
ProtocolV3CodecTest=16, AdvancedControlsTest=16, PackZipLoaderTest=12,
VehiclePoseBufferTest=11, FlyMeApiTest=10, VehicleControlBufferTest=9, PackSecurityTest=9
```

### A.3 文档检查

```text
$ ./gradlew.bat docsCheck --console=plain
> Task :docsCheck
docsCheck OK (version=26.44.83+26.2, active_docs=7)
BUILD SUCCESSFUL in 12s
1 actionable task: 1 executed
```

### A.4 Gradle 弃用警告

```text
$ ./gradlew.bat build --console=plain --warning-mode all
Invocation of Task.project at execution time has been deprecated. This will fail with an error in Gradle 10. This API is incompatible with the configuration cache...
Invocation of Task.project at execution time has been deprecated. This will fail with an error in Gradle 10. This API is incompatible with the configuration cache...
(Run with --stacktrace to get the full stack trace of this deprecation warning.)
```

### A.5 关键统计命令

```text
$ git ls-files | wc -l
503

$ git ls-files | grep -E '^(build/|run/|logs/|\.gradle/|\.arts/|\.codeartsdoer/|\.security/|\.research/|载具包/)'
(no output)

$ grep -rh '^import net.minecraft' flymetothemcoo-adapter-262/src --include='*.java' | wc -l
411
$ grep -rh '^import net.minecraft' flymetothemcoo-adapter-262/src --include='*.java' | sort -u | wc -l
120
$ grep -rl '@Mixin(' flymetothemcoo-adapter-262/src --include='*.java' | wc -l
21
$ grep -rh -E '@(Inject|Redirect|ModifyVariable|ModifyArg|ModifyArgs|Overwrite|Accessor|Invoker)' flymetothemcoo-adapter-262/src --include='*.java' | wc -l
33
```

### A.6 git 状态（报告写入前）

```text
$ git status --short
(empty)
```

### A.7 自检结果

| 自检命令 | 结果 |
| :--- | :--- |
| `.\gradlew.bat build --console=plain` | **BUILD SUCCESSFUL in 14s**（31 tasks，3 executed / 28 up-to-date） |
| `.\gradlew.bat test --console=plain` | **BUILD SUCCESSFUL in 14s**（16 tasks up-to-date）；`--rerun-tasks` 为 19s / 16 executed |
| `.\gradlew.bat docsCheck --console=plain` | **docsCheck OK (version=26.44.83+26.2, active_docs=7)** |
| `git status --short` | 仅 `docs/evidence/health-audit-2026-12-14.md` 一个新增未跟踪文件（报告本身） |

---

## 附录 B：审计方法与限制

- **只读保证**：除本报告外，未修改任何文件；未执行 `git commit`/`push`/`checkout`/`reset`/`stash`；未启动游戏客户端/服务器；未联网升级依赖。
- **证据优先**：所有结论均给出路径/行号、命令输出或 git 元数据；无法直接证实的判断已标注“推测”（如 `parallel=false` 原因）。
- **构建/测试限制**：`build` 与 `test` 大量任务命中 Gradle 缓存（UP-TO-DATE），报告同时记录了 `test --rerun-tasks` 的真实执行结果；`test` 的 XML 耗时是 JUnit 自身计时，不含 Gradle 启动开销。
- **未覆盖项**：实机网络/渲染行为以既有 `docs/evidence/` 历史证据为准，本轮未复跑 `runClient`/`runServer`；`docs/evidence` 中历史性能数据的版本差异已在 §6.2/§8 标注。
- **评分主观性**：§1.2 的维度评分是对证据强度的综合判断，非自动化指标；单项事实以表格与路径为准。

---

## 整改记录（2026-12-14，版本 26.44.84+26.2）

| 风险/整改项 | 状态 | 整改内容与验证 |
| :--- | :---: | :--- |
| **R-01** 服务端 tick 单载具故障隔离 | **已修复** | 新增纯 Java `RuntimeTickIsolation` 与 `FailureLogGate`；`VehicleRuntimeRegistry.tickServer` 对每个 runtime 的 `tick()` 与 `store.put` 分别 try/catch（`VirtualMachineError` 重抛），失败实例从 `RUNTIMES` 移除并在循环结束后走 `storeVehicle` 安全收纳为 `STORED`；`scan`、`sendConfigAndTelemetry`、`notifyRemoved`、`storeAllActiveForOwner` 增加逐项边界保护。新增 `RuntimeTickIsolationTest` 6 项：其它 runtime 继续 tick、异常不外抛、失败项移除、持久化失败隔离、VM Error 重抛、日志门去重。 |
| **R-02** 文档事实源漂移 | **已修复** | `AGENTS.md` §1 改为以 `PLAN.md` 为阶段事实源并删除 PoC 收尾/规格待落档表述；§2 补充 `flymetothemcoo-api` 定位、纯 Java 边界与 `core`/`api` 独立、`adapter-262` 依赖方向；§7 改为历史说明 + 当前平台化阶段。`REQUIREMENTS.md` §5/§6 更新为 schema v4/协议 v4 现状，历史 v2/v3 明确标注为历史记录；`tools/docs_check.py` 新增“AGENTS.md §2 必须覆盖 `settings.gradle` 全部 include 模块”检查。 |
| **Gradle 10 `Task.project` 弃用** | **已修复** | `flymetothemcoo-api/build.gradle` 与 `flymetothemcoo-adapter-262/build.gradle` 在配置期捕获 `LICENSE`/`NOTICE`、`releaseVersion` 与 `modResources`；`doLast`/`filesMatching` 不再访问执行期 `project`。`build --warning-mode all` 不再出现 `Invocation of Task.project at execution time`；`verifyApiJar` 与 `verifyReleaseJar` 在 26.44.84 产物上继续通过。 |

验证命令与结果（26.44.84+26.2）：

```text
./gradlew.bat build --console=plain --warning-mode all
  -> BUILD SUCCESSFUL in 13s
  -> verifyReleaseJar OK: flymetothemcoo-26.44.84+26.2-standalone.jar (28 required entries, no HiOre/models/retired probes)
  -> verifyApiJar OK: flymetothemcoo-api-26.44.84+26.2.jar (32286 bytes, pure Java, licenses bundled)
  -> 0 条 Gradle "Invocation of Task.project at execution time" deprecation
  -> 仅剩 JDK 对 org.joml.MemUtil 使用 sun.misc.Unsafe 的 terminal deprecation 提示（MC/JOML 依赖，非本项目构建脚本可修）

./gradlew.bat test --console=plain --rerun-tasks
  -> BUILD SUCCESSFUL in 27s
  -> 86 个测试类 / 453 个测试项 / 0 failures / 0 errors / 0 skipped

./gradlew.bat docsCheck --console=plain
  -> docsCheck OK (version=26.44.84+26.2, active_docs=7)
```

R-01 失败处理后的最终状态：失败 runtime 不再参与 tick；`storeVehicle` 会 eject 乘客、向追踪者发送 `ProxyRemovePayload(reason=STORE)`、移除该实例在所有维度的代理、将 `VehicleInstance` 状态设为 `STORED` 并 `store.put`/`setDirty`；不删除实例记录、不返还材料、不执行 D13 定义删除。若 `storeVehicle` 失败，fallback 仍按同一语义清理代理并持久化 `STORED`，无法取得 `VehicleStore` 时记录 `event=runtime.isolate_unpersisted` 并保留内存状态。

---

## 整改记录（2026-12-14，版本 26.44.85+26.2）

本批次为健康度整改批次 A，范围严格限定为 R-06、R-07（仅客户端渲染异常兜底）、R-08、R-09、R-11、R-12、R-16；不包含 R-07 的对象池复用与客户端帧时间实测（留待性能复测轮次）。

| 风险/整改项 | 状态 | 整改内容与验证 |
| :--- | :---: | :--- |
| **R-06** HiOre 最低版本校验与安全降级 | **已修复** | `HiOreSupport` 在零 `dev.hiore.*` import 前提下，用 Fabric Loader `getModContainer` 读取已安装版本，并以 `VersionPredicate.parse(">=26.53.62+26.2")` 做语义比较；区分“未安装”与“已安装但版本过低/不可解析”的日志与聊天提示，提示包含检测版本与最低要求；`notifyMissing` 仍每会话最多一次（`force=true` 除外）。新增 `HiOreSupportVersionTest` 覆盖低于/等于/高于最低版、build metadata、空白/非法版本。 |
| **R-07** 客户端渲染单载具故障隔离（异常兜底部分） | **已修复**（对象池复用与帧时间实测待后续） | 新增纯 Java `RenderFailureGate`（复用 `FailureLogGate`）：`VirtualMachineError` 必定重抛，其它 `Throwable` 按 `defId:entityId` 仅记录一次 `event=render.model_failed`；`ProxyModelRenderer.extractRenderState/submit` 失败时回退原版代理渲染，`BBModelRenderer` 预览/自发光入口兜底、`renderObject` 以 `finally` 保证 PoseStack 平衡；正常热路径不新增每帧对象分配。新增 `RenderFailureGateTest` 覆盖不外抛、同类错误仅一次日志、VM Error 重抛、reporter 失败不扩散。 |
| **R-08** 协议字符串最大长度补齐 | **已修复** | 新增 `ProtocolStrings.readBounded` 严格字符上限校验（同时限制 Netty 预分配字节）；`VehicleProtocol` 与 `VehicleNetworking` 所有 `readUtf()`/无上限 `writeUtf()` 均改为显式上限：defId 128、instanceId 36、itemId 128、display name 256、lang key 256、description/message 512、type 16、state 32，均 ≥ `PackSecurity`/`DefinitionLoader` 的合法业务上限；字段顺序与协议版本不变。新增 `ProtocolStringLimitsTest` 覆盖最大合法长度往返与超长解码拒绝。 |
| **R-09** 代理实体位置/旋转写入收口 | **已修复** | `ProxyEntityController.applyPose(...)` 以全原始类型参数承接代理位置、速度、头部旋转与飞行姿态写入；`VehicleRuntime.applyToEntity()` 与 dev 基准 `VehicleBenchmark` 改走该入口。全仓复查后，服务端代理写入仅剩 `ProxyEntityController`（召唤初始化）与 Mixin 内部座位钩子，均符合铁律七边界。 |
| **R-11** FR-13 ImmersiveAircraft 共存检测 | **已修复** | 公共初始化 `FlyMeToTheMcooMod.onInitialize` 调用 `ImmersiveAircraftCompat.warnIfPresent()`；检测到 `immersive_aircraft` 时仅打印一次性结构化 WARN（版本 + 快捷键/物理/渲染共存注意事项），不阻止启动。新增 `ImmersiveAircraftCompatTest` 核对告警文本。 |
| **R-12** `ClientHelloPayload` 服务端限频 | **已修复** | `PackSyncManager` 每个连接使用 `ClientHelloGate`：首次 Hello 无条件放行；已发送 Ack/Manifest 后 5 s 窗口内重复 Hello 在 `buildManifest` 之前短路并记录 debug；窗口过后允许一次重试；`DISCONNECT` 清理会话，重连的新 gate 首次 Hello 立即放行。`ClientHandshake` 的 1 Hz×10 重试节奏因此不受破坏。新增 `ClientHelloGateTest` 覆盖首次/窗口内/窗口后/断线重连/握手完成前重试。 |
| **R-16** `fabric-api` 最低版本声明 | **已修复** | `fabric.mod.json` 的 `depends.fabric-api` 由 `*` 收紧为 `>=0.161.0+26.2`；`verifyReleaseJar` 新增 `depends.fabric-api` 强断言，构建审计继续通过。 |

验证命令与结果（26.44.85+26.2）：

```text
./gradlew.bat build --console=plain --warning-mode all
  -> BUILD SUCCESSFUL in 17s（31 actionable tasks: 20 executed, 11 up-to-date）
  -> verifyReleaseJar OK: flymetothemcoo-26.44.85+26.2-standalone.jar
     (28 required entries, no HiOre/models/retired probes)
  -> verifyApiJar OK: flymetothemcoo-api-26.44.85+26.2.jar (32286 bytes, pure Java, licenses bundled)
  -> 0 条 Gradle "Invocation of Task.project at execution time" deprecation
  -> Java 编译 0 警告（-Xlint:all,-classfile -Werror）；javadoc 任务保留 8 条既有 API 注释提示

./gradlew.bat test --console=plain --rerun-tasks
  -> BUILD SUCCESSFUL in 22s（16 tasks executed）
  -> adapter-262: 48 classes / 257 tests；core: 42 classes / 212 tests；api: 1 class / 10 tests
  -> 合计 91 classes / 479 tests / 0 failures / 0 errors / 0 skipped

./gradlew.bat docsCheck --console=plain
  -> docsCheck OK (version=26.44.85+26.2, active_docs=7)
```

新增/改动测试：`HiOreSupportVersionTest`、`RenderFailureGateTest`、`ClientHelloGateTest`、`ProtocolStringLimitsTest`、`ImmersiveAircraftCompatTest`；既有 `ProtocolV3CodecTest` 等协议回归保持全绿。

---

## 整改记录（2026-12-14，版本 26.44.85+26.2，批次 B）

本批次为 Phase 6（GROUND）前置的 R-10 结构性拆分与 R-05 核心生命周期测试护栏；版本号保持不变，未修改 `AirPhysicsSolver.java`。

| 风险/整改项 | 状态 | 整改内容与验证 |
| :--- | :---: | :--- |
| **R-05** 核心生命周期测试缺失 | **已修复** | 新增 5 个测试类共 31 项：`DefinitionManagerTest`（5，真实 ZIP 热加载/空目录/资产 SHA-256 查询/单包隔离/删除报告/legacy 目录忽略）、`VehicleCleanupTest`（3，D13 实例与档案清理、不返还材料、空集合无副作用）、`VehicleServiceTest`（7，owner-only lookup、非法 action、召唤前置 ResultCode、收藏、开关能力、限频与 requestId 去重）、`PackSyncManagerTest`（8，能力位协商、协议版本、差量哈希过滤、Hello 冷却、传输限额与断线清理）、`GroundPlaceholderSolverTest`（8，油门/倒车/刹车/转向/贴地/燃料/耐久下限/自然减速/摩擦稳态）。 |
| **R-10** `DefinitionLoader` 单文件过大 | **部分完成** | `DefinitionLoader` 由 1,727 行降至 321 行；按配置段拆出包级 `DefinitionJsonSupport`、`PhysicsSectionReader`、`ModelProxyCameraReader`、`EconomySectionReader`、`MediaActuatorSectionReader`，全部 ≤ 450 行。`parse`/`parseJsonObject`/`parsePackDefinition`/`PackManifestInfo` 签名不变，错误消息、告警事件、默认值与迁移逻辑保持等价；`DefinitionLoader*Test` 与 `PackZipLoaderTest` 未改预期全绿。`AirPhysicsSolver` 保持不动，Phase 6 将以独立策略类接入 `VehiclePhysicsSolverRegistry`。 |

为可测性做的最小纯逻辑抽取（无新外部依赖、未改动架构）：`VehicleCleanup.cleanupStore`（代理遍历与存档清理分离）、`VehicleService.lookup(UUID)`/`setFavorite`/`summonPrecheck`/`isSupportedAction`/`isToggleAllowed`、`PackSyncManager.protocolMatches`/`retainKnownToManifest(Set, List)`。

### R-10 拆分前后行数

| 文件 | 拆分前 | 拆分后 |
| :--- | ---: | ---: |
| `DefinitionLoader.java` | 1,727 | 321 |
| `DefinitionJsonSupport.java` | — | 224 |
| `PhysicsSectionReader.java` | — | 352 |
| `ModelProxyCameraReader.java` | — | 342 |
| `EconomySectionReader.java` | — | 261 |
| `MediaActuatorSectionReader.java` | — | 404 |
| 合计 | 1,727 | 1,904 |

### 新增测试覆盖

| 测试类 | 测试项 | 覆盖场景 |
| :--- | ---: | :--- |
| `DefinitionManagerTest` | 5 | 空 `packs/` 自动建目录；合法 ZIP 注册定义与 SHA-256 资产查询；坏包隔离且失败包保留旧快照；删包 `removedDefIds` 与资产清空；遗留 `vehicles/` 不加载 |
| `VehicleCleanupTest` | 3 | 仅删除目标定义实例并清理制造槽/解锁/收藏；不返还材料；空/null 集合无副作用；多定义/多玩家聚合 |
| `VehicleServiceTest` | 7 | owner-only 与未知/非法实例；非法 action；召唤状态/定义缺失/维度/骑乘前置；收藏落库；开关能力；GUI 限频与 `requestId` 重放 |
| `PackSyncManagerTest` | 8 | `accepted=false` 归零；合法能力位过滤；协议精确匹配；manifest 差量哈希过滤；Hello 冷却；2 资产/tick 与断线清理；未知会话无残留 |
| `GroundPlaceholderSolverTest` | 8 | 前进/倒车推力比例；刹车系数；转向与 ±180° 回绕；贴地与绝对高度上限；燃料逐 tick 消耗与无油滑行；D6 耐久下限；零输入归稳；摩擦稳态速度收敛 |

验证命令与结果（26.44.85+26.2 批次 B）：

```text
./gradlew.bat build --console=plain --warning-mode all
  -> BUILD SUCCESSFUL
  -> verifyReleaseJar OK: flymetothemcoo-26.44.85+26.2-standalone.jar
     (28 required entries, no HiOre/models/retired probes)
  -> verifyApiJar OK: flymetothemcoo-api-26.44.85+26.2.jar (32286 bytes, pure Java, licenses bundled)
  -> 0 条 Gradle "Invocation of Task.project at execution time" deprecation
  -> Java 编译 0 警告（-Xlint:all,-classfile -Werror）

./gradlew.bat test --console=plain --rerun-tasks
  -> BUILD SUCCESSFUL in 14s（16 tasks executed）
  -> adapter-262: 52 classes / 280 tests；core: 43 classes / 220 tests；api: 1 class / 10 tests
  -> 合计 96 classes / 510 tests / 0 failures / 0 errors / 0 skipped

./gradlew.bat docsCheck --console=plain
  -> docsCheck OK (version=26.44.85+26.2, active_docs=7)
```

---

## 复测记录（2026-12-14，版本 26.44.85+26.2，R-03）

| 风险/整改项 | 状态 | 复测内容与结论 |
| :--- | :---: | :--- |
| **R-03** 性能实测证据陈旧 | **已复测，未达标（性能回归）** | 在 `26.44.85+26.2` 上完成 Part A（JUnit）与 Part B（真实专用服 100 实例）全套复测。Part A 全部达标：纯 core 100 实例 Avg **0.093 ms/tick**；v4 稳态每驾驶员 C2S **0.80 KB/s**、S2C **1.63 KB/s**；100 客户端冷加入首包最大等待 **43 tick**、全部 **50 tick** 完成、平均调度 **0.0445 ms/tick**。Part B **未达标**：50 AIR + 50 GROUND 两轮 FlyMe tick Avg **2.780 / 2.651**、P99 **7.676 / 7.071**；100 全 AIR 两轮 Avg **3.184 / 3.576**、P99 **8.247 / 8.941 ms/tick**，均超过铁律十一 `< 1.0 ms/tick`。JFR 与同机 `26.20.7` 对照（Avg 0.960–1.008 ms/tick）表明主因是 `4ebad07`（26.25.34）引入的每 tick `resolveBlockCollision` 最多 4 次 `level.noBlockCollision` → 原版 `BlockCollisions` 方块 shape 扫描，`physics` 分相由 26.20.7 的 2.1–2.8 µs 升至 13.2–25.6 µs/vehicle-tick；`entityWrite` 亦由 6.2–6.6 µs 升至 7.7–11.5 µs。完整数据、日志与 JFR 热点见 [R03 性能复测证据](R03-perf-recheck-26.44.85.md)。 |

> 说明：本记录不把 R-03 标为“已修复”。修复 `resolveBlockCollision` 热路径并按同口径复测达标后，方可将状态改为“已修复”。

---

## 整改记录（2026-12-14，版本 26.44.86+26.2，R-03 性能修复）

| 风险/整改项 | 状态 | 整改内容与验证 |
| :--- | :---: | :--- |
| **R-03** 100 实例 tick 性能回归 | **已修复** | `VehicleRuntime.resolveBlockCollision` 改为三段式无损快路径：Stage 0 用 `getChunkNow` + `LevelChunkSection#hasOnlyAir` / `WORLD_SURFACE` 高度图（`+2.0` 安全余量）在纯空气扫掠时零 `BlockCollisions` 跳过；Stage 1 先做 prev 重叠放行，再对扫掠 union 做一次精确判定；Stage 2 对 union 只调用一次 `getBlockCollisions`，用 `VoxelShape#toAabbs` 展平为精确 AABB 后回答全部 X/Y/Z 子盒查询。无方块碰撞时仍完整执行 `verticalSlamMps` 落地伤害。`VehicleStoreManager` 按 `MinecraftServer` 引用缓存并在 `SERVER_STOPPED` 清理，消除每 tick `overworld()`/`SavedDataStorage` 查找；`sampleTerrainHeight` 合并为单次 `getChunkNow`；代理 `onGround` 通过 `EntityProxyAccess#flyme$setOnGround` 直写，跳过 GROUND 每 tick 的原版 supporting-block 重扫（仍由 `ProxyEntityController.applyPose` 统一写入）。 |

### 同机同口径复测（High 优先级，warmup=60 / sample=300，n=300）

| 场景 / 轮次 | 26.44.85 Avg | **26.44.86 Avg** | 26.44.86 P50 / P95 / P99 | 26.44.86 physics | 26.44.86 entityWrite | 26.44.86 telemetry |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 50 AIR + 50 GROUND 第 1 轮 | 2.780 | **0.890** | 0.634 / 2.122 / 3.181 | 7.327 µs | 0.670 µs | 0.335 µs |
| 50 AIR + 50 GROUND 第 2 轮 | 2.651 | **0.679** | 0.514 / 1.699 / 3.002 | 5.704 µs | 0.461 µs | 0.222 µs |
| 100 全 AIR 第 1 轮 | 3.184 | **0.966** | 0.725 / 2.469 / 3.079 | 7.996 µs | 0.815 µs | 0.360 µs |
| 100 全 AIR 第 2 轮 | 3.576 | **0.602** | 0.515 / 1.109 / 1.834 | 4.884 µs | 0.555 µs | 0.228 µs |

- 同机 `26.20.7` 对照 Avg 0.960–1.008 ms/tick；修复后的 50/50 已低于该对照，100 AIR 与之相当或更好。
- JFR：Server thread 的 `resolveBlockCollision` 命中由 25 降至 4，`BlockCollisions` 相关命中由 20+ 降至 5，`VehicleStoreManager.get` / `applyPose` / `sampleTerrainHeight` 在最终 JFR 中均为 0；剩余 `ThreadLocal` 样本属于 MC `Profiler` 每 tick 框架。
- 碰撞语义零回归：批量 AABB 优化前后，50/50 的 `clear=3389 / overlap=0 / blocked=18211 / noMove=8400` 与 100 AIR 的 `clear=9890 / overlap=2706 / blocked=17404 / noMove=0` 逐项完全一致；X/Y/Z 阻挡计数（50/50：5121/17819/2414；100 AIR：8448/16384/4349）也完全一致。新增 `SweptBlockCollisionTest` 覆盖高空跳过、1.5 格栅栏边界、slam 伤害、撞墙分轴、已重叠脱困与 AABB 排他边界。
- 停服后无 `*r03-bench*` Java 进程，25569/25579 无 LISTEN；临时 JFR/日志/启动 classpath 均在 `build/r03-bench/`。

### 验证命令与结果（26.44.86+26.2）

```text
./gradlew.bat build --console=plain --warning-mode all
  -> BUILD SUCCESSFUL
  -> verifyReleaseJar OK: flymetothemcoo-26.44.86+26.2-standalone.jar
     (28 required entries, no HiOre/models/retired probes)
  -> verifyApiJar OK: flymetothemcoo-api-26.44.86+26.2.jar (pure Java, licenses bundled)
  -> docsCheck OK (version=26.44.86+26.2, active_docs=7)

./gradlew.bat test --console=plain --rerun-tasks
  -> BUILD SUCCESSFUL
  -> adapter-262: 52 classes / 280 tests；api: 1 class / 10 tests；core: 44 classes / 228 tests
  -> 合计 97 classes / 518 tests / 0 failures / 0 errors / 0 skipped
```

完整方案、同机前后对比、分相、JFR 与原始 `[bench]` 日志见 [R03 性能修复证据](R03-perf-fix-26.44.86.md)。
