# 26.58.114 航天器验收

## 26.65.127 普通航天器起降确认与 fix(pr8) 加固

**现象**：(1) 标准普通航天器永远进不去原生起降确认：`VehicleRuntime` 用 `!input.advanced()` 门控，而正常客户端发送 `advanced=true, spaceshipAxes=true, bodyAxes=false`；同时 `VehicleRuntimeRegistry.handleInput` 每 tick 对非特技帧把 `controls.program` 覆写为 `IDLE`，抹掉服务端状态机写入的 `ShipProgram`。(2) 空中按住下降时 `shipProcedureTicks` 每 tick 被 `if (ground || !rise) ... = 0` 清零，降落确认永远停在 `ticks=1`，玩家无法降落。(3) 确认期返回 `VehicleInput.idle` 会清掉 `advanced/spaceshipAxes/bodyAxes`，导致 `AirPhysicsSolver` 模式切换抖动且 `afterburner` 未被屏蔽。(4) 新跟踪玩家首帧可能错过非 `IDLE` 的起降程序动画。

**根因**：入口门控与 `program` 所有权未区分普通（`!bodyAxes`）与特技（`spaceshipAxes && bodyAxes`）航天器输入；起飞/降落共用一个计数器互相清零；确认期使用了会丢通道标志的 `idle()`；末地虚空场景 `sampleTerrainHeight` 回落 `minY` 会被误当作离地 10 格；追踪握手未补发 `ProgramState`。

**修复**：新增纯逻辑 `NativeShipProcedure`（起飞/降落独立 `Mode` 与计数、`1..9` tick 屏蔽推进并预分配 `ShipProgram` 帧、满 10 tick 起飞转 `LIFT_OFF(1.0)` 放行、降落转 `DESCENDING` 并按离地高度单调推进、放开即中止、落地无条件复位、无动力/禁用/无控即 `IDLE`）；`VehicleRuntime` 改用 `!input.bodyAxes()` 门控、新增 `sampleGroundSupportHeight`（无实体支撑返回 `NaN`，虚空不误触发）、确认期改用 `VehicleInput.holdAxes()`（保留 `seq/advanced/spaceshipAxes/bodyAxes/rotorAxes`、清零全部控制轴）并屏蔽加力；`VehicleRuntimeRegistry.handleInput` 仅特技帧采用外部 `program` 并清零原生计数，普通航天器把 `program` 交给原生状态机，其它剖面维持 `IDLE`；`sendConfigAndTelemetry`/`buildTrackingProgramStatePayload` 在追踪首帧补发 `ProgramState` 并锁存清除帧。

**验证**：新增 `NativeShipProcedureTest`（9 项，覆盖普通/旧版通道起飞、松键重计、空中降落 1..9 tick 累加与 `DESCENDING` 进度、复飞/落地复位、高空与虚空不触发、无动力/禁用/无控、`holdAxes` 标志保留、预分配帧复用）。门禁见本轮记录：`gradlew test`、`docsCheck`、`:flymetothemcoo-api:javadoc`、`check`、`git diff --check` 全通过；本轮为单测与静态校验，未在游戏内实机复测。

## 26.62.125 合并后加固

**现象**：PR #6 合并后审计发现航天器自由视角缺少 `samplingShip` 门禁、第一人称裁剪与 `bobHurt` 的机身偏移未同步 ship look、`ShipPlumeRenderer` 对 NaN 功率/油门没有防护且单个尾焰异常会让整架载具降级为原版代理实体；`AirPhysicsSolver.stop()` 与无人载具路径会残留撞墙切油锁存；API 1.6 新增符号的 Javadoc 与契约测试也有缺口。

**根因**：`CameraLease.setShipLook` 只校验 `candidate`/线程，未校验当前抽样是否为航天器；`VehicleCameraTransform.apply` 只用基础 `xRot/yRot` 构建视图，未复制 `Camera.rotation` 上的 `Ry(-shipYaw) * Rx(shipPitch)`；`submit` 直接使用 `enginePower` 与 `targetPressingZ`，`Math.clamp(NaN)` 仍为 NaN，且没有局部异常边界；`stop()` 只清速度，未清 `blockedDrive`/`pendingCut`/`shipDrive`，`consumeShipThrottleCut()` 又在无有效驾驶员时被无条件消费，导致锁存取用语义不清晰。

**修复**：`setShipLook` 增加 `!samplingShip || candidate != this` 门禁并继续过滤非有限角度；`CameraMixin` 的航天器 Alt 分支保留 policy 的 `thirdPersonBodyOffset` 配置，`VehicleCameraTransform` 新增与 `flyme$shipLook` 同序同号的 `withShipLook` 合成，第一人称裁剪与 `GameRendererMixin.bobHurt` 都传入 ship look（零角度时直接复用输入，无额外分配）。`ShipPlumeRenderer` 对 `state.proxyState` 判空、`enginePower`/`targetPressingZ` 非有限值回退 0，并用局部 `try/catch (RuntimeException | LinkageError)` 加 5 秒节流日志隔离尾焰异常，热路径复用渲染线程 scratch 向量/四元数。`AirPhysicsSolver` 新增 `clearShipDriveCut()`，`stop()` 清理三项状态；`VehicleRuntime` 仅在有效 pilot 时消费并下发 `ShipThrottleCut`，无 pilot 时清理残留。API 1.6 升级版本号并补齐 `ShipProgram`、`EngineStatus.Type.SPACESHIP`/`Nozzle.colorRgb()`、`CameraOverrideHandle.setShipLook`、`AdvancedVehicleInputSink` 新方法、`IndependentFlightSimControlProvider.onShipThrottleCut` 与 `VehicleStatus` 语义的 Javadoc/契约测试；新增 `WheelMotionTest` 并统一 `ProtocolV3CodecTest` 行尾为 CRLF。

**验证**：`.\gradlew.bat check :flymetothemcoo-api:javadocJar --console=plain` 全部通过（各模块单测 0 failures / 0 errors，`:flymetothemcoo-api:javadoc` 0 警告，`:flymetothemcoo-api:verifyApiJar`、`:flymetothemcoo-adapter-262:verifyReleaseJar`、`:docsCheck` PASS）。本轮为单测与静态校验，未在游戏内实机复测；航天器自由视角手感、尾焰观感与撞墙切油仍需后续实机补齐。

## 26.62.124 加力镜头

基础距离偏移已为 16 格时，原上限会截掉动态后拉。航天器额外预留 5 格并按渲染帧插值。`shipCameraRetainsDynamicTravelAboveMaxBaseDistance` 验证从 16 到 20.5 格时中间帧为 18.25 格，超限时限制到 21 格。构建和单测通过，未在游戏内复测。

## 26.62.123 航天器环顾

Alt 环顾时固定俯仰吞掉垂向输入，第三人称脱离机身航向后横滚轴也偏离机身。配合 Aerobatics 1.5.5，环顾偏移在完整机身姿态之后应用，保留第三人称机身偏移。验证范围为构建与自动测试，未在游戏中复测。

## 26.62.122 起降动画插值

起降动画跟随 10 Hz 遥测跳动。原模型直接读取新进度。现按客户端 tick 和渲染 partial tick 在两个 tick 内过渡，提前收到下一帧时从当前显示值继续。阶段与布尔量保持离散。`ShipProgramAnimationTest` 覆盖阶段衔接、提前到包、停止和取消。构建与测试通过，未在游戏内复测。

## 26.62.120 起降状态

原先飞控仅在驾驶端保存起降状态，模型与旁观者无法查询。新增可选起降帧、跟踪实例查询和五个动态变量。`shipProgramRoundTrip` 覆盖七种阶段及无效值，动画变量注册检查通过。Aerobatics 19 项飞控场景通过，未运行多人游戏验证。

## 26.61.120 撞墙收油

水平阻挡仅清空碰撞轴速度，巡航持续输出导致顶墙。现在服务端切断同向推进并发出驾驶员通知。`wallCutsDriveWithoutLanding` 覆盖正反向、垂直接触、持续加力、退离和飞行状态。完整测试及构件校验通过，未实机联调。

## 26.61.119 油门与喷口流光

悬停与收油后仍出焰，原渲染按速度与发动机功率推算焰长。改为同步实际纵向指令，独立绘制发光喷口与尾焰。操纵杆平滑曾把半油门衰减至 45%，独立保存推进值后测试通过。顶点测试验证零、半、满油门下焰长分别为 0、2.5、5 倍喷口大半径，物理测试覆盖升降和收油滑行。完整测试和构件检查通过，未在游戏内复测。

## 26.61.118 原生翼尖扰流

水滴 1.0.4 的尾部扰流与发动机流光重叠，原因是载具包仍声明了中心尾迹点。1.0.5 移除该点，保留喷口与灯光。客户端在主世界以外清除飞机和航天器的翼尖扰流。完整测试、构件检查与载具包逐项比对通过，未启动游戏复测。

## 26.61.117 尾焰顶点兼容

开启 Iris 时，`ShipPlumeRenderer.vertex` 触发 `Missing elements in vertex`。原生尾焰只提供普通信标光束属性，Radiance 2.3.12 的翼尖补齐逻辑只覆盖 `WingWakeRenderer`。FlyMe 在两处主动写入 Overlay 和 Normal。修复前 `ShipPlumeRendererTest` 在普通格式通过、ENTITY 格式复现异常。修复后两种格式均通过，完整 Gradle 测试及构件校验通过。未启动光影客户端复测。

## 26.60.116 航天器喷口

水滴原有尾环随速度变亮，缺少可独立配色的推进尾焰。原喷口只区分普通和加力喷气。新增 `SPACESHIP` 与 `colorRgb()`，客户端随模型提交全亮渐变尾焰，复用现有贴图。`ExhaustPortTest` 四项通过，涵盖多喷口颜色、回退和加力隔离。完整 Gradle 测试、文档、API 和安装包检查通过。未在游戏中检查光影开关下的视觉效果。

## 26.59.116 擦地飞行

机头触地时飞船突然停下。地面高度检测和碰撞修正都把接触判为停靠，并清空水平速度。现在飞控通过 `retainShipFlight()` 逐帧请求保留飞行，缓降时撤销。`noseDownContactRetainsFlightUntilLanding` 覆盖俯冲触地、碰撞修正、抬头和停稳。8 项航天器物理测试、完整 Gradle 测试、文档及安装包检查通过。本轮未运行游戏。

## 26.58.116 机身相对升降

侧飞时升降仍沿世界 Y，原因是仅横移和前进参加旋转。改用同一个机身旋转变换处理三轴，普通驾驶和接地起飞继续使用水平基准。`SpaceshipPhysicsTest.liftFollowsRoofAndDescentFollowsBelly` 验证双向输入在右滚 90°、倒飞和抬头 90° 时分别沿 ∓X、∓Y 和 ∓Z，速度 8 m/s。未启动游戏沙箱。

## 26.58.115 仪表修正

悬停时发动机目标为满功率，原 HUD 直接显示该值导致油门恒为 100%。航天器 HUD 改用纵向输入绝对值，接地或无动力归零。`docsCheck`、单测、API 和发布包校验通过。本轮未重新运行游戏。

## 现象和原因

航天器带速接地后继续前移。原地面高度判定只处理垂速，碰撞回写也可能保留水平速度。普通驾驶升降姿态在切入机身轴时还可能变成推力方向。

## 修复

地形接地和碰撞接地均清空水平余速，地面积分前阻止平移。普通模式沿水平基准推进，升降和转向给出轻微姿态反馈，切入机身轴时清除普通模式姿态。临时加力帧沿用实例、驾驶员、频率和序号检查。镜头偏角局限于租约内并按帧插值。

## 验证

Minecraft 26.2 集成服，Fabric API 0.161.0，Aerobatics 1.4.0。`SpaceshipPhysicsTest.touchdownStopsBothAxesWithDriveHeld` 覆盖两种驾驶模式和两条接地路径。`starship-1797446986588` 在 tick 402 速度 46.14 m/s，tick 409 画面落地，按住前推下降仍停稳，服务端代理触地后水平误差低于 0.001 格，画面触地后位移 0。客户端姿态回放比接地标记滞后数拍，分别核对两者。`droplet_speed-1797447159797` 普通巡航 45、加力 55 m/s。`droplet_pad-1797447040100` 模拟手柄普通侧倾 7.47°，松杆后归零，特技环顾 79.75°，B 加力 55 m/s。未测实体手柄和公网延迟。
