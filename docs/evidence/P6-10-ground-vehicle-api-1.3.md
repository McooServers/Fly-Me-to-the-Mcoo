# P6-10 — 地面载具客户端 API 1.3（26.48.95+26.2）

> 批次：2026-12-15 P6-10 / Batch 16
> 范围：`flymetothemcoo-api` 1.3 地面载具状态/参数查询、`GroundControlProvider` 输入接管、可选 `v4/proxy_ground_config` 通道、地面 HUD 面板显隐协同与全链路单测。

## 现象

- 赛车仪表盘 / 外设附属只能读取飞行姿态与飞行参数，无法读取地面轮速、滑移角、方向盘、四轮悬挂、弹射蓄力与地面包线。
- 地面只有原生键盘 `GroundControlMapper`，第三方辅助驾驶无法在不修改服务端状态的前提下接管油门/转向/手刹。
- 地面 HUD 的角落数值与飞行 HUD 共用 `setVehicleHudPanelVisible(false)` 语义，但没有地面专项回归测试。

## 根因

- API 1.2 的公开契约只覆盖 AIR：`VehicleAttitude`/`VehicleFlightParams`/`VehicleStatus` 与 `FlightSimControlProvider` 均没有地面遥测或地面输入模型。
- 地面物理包线只存在于服务端 `GroundPhysicsConfig` 与服务端 tick 路径；客户端没有可选通道接收，也没有只读查询入口。
- `McooFlightSimCompat` 的相机租约与优先级键位只绑定 `FlightSimControlProvider` winner，地面 Provider 无法复用。

## 修复

- **API 1.3 契约**：新增 `GroundVehicleStatus`（24 个只读访问器、NaN/限幅/`speedKmh()`/`equals`/`hashCode`/`toString`）、`GroundVehicleParams`（13 项包线与剖面参数）、`GroundControlContext`（30 项只读上下文）、`GroundInputSink`（`set` + `triggerHorn` + `setRevving`）与 `GroundControlProvider`（`isActive`/`sample`/`onControlLost`/`priorityKeyMappings`）。`FlyMeApi.API_VERSION = "1.3"`，新增地面 Provider 注册/注销/快照/清空与 4 个只读查询；`ClientQueryBackend` 的 4 个地面查询均为 default 方法，旧后端与旧单测零破坏。
- **独立可选通道**：`VehicleNetworking.ProxyGroundConfigPayload`（`flymetothemcoo:v4/proxy_ground_config`）携带 13 个字段；`VehicleRuntime.buildGroundConfigPayload()` 仅对 `definition.isGround()` 构建；`VehicleRuntimeRegistry.sendConfigAndTelemetry()` 在 `definition.isGround()` 且 `ServerPlayNetworking.canSend(player, ProxyGroundConfigPayload.TYPE)` 时随配置/重追踪/重绑下发。`ProxyConfigPayload` 与 `ProxyTelemetryPayload` 线格式未改动。
- **客户端状态与查询**：`ClientProxyStateRegistry` 注册地面配置接收器并缓存 `groundConfig`；新增 `currentGroundStatus()`/`groundStatus(id)`/`currentGroundParams()`/`groundParams(id)` 与纯构造 seam `groundStatusOf`/`groundParamsOf`。状态复用 `GroundTelemetrySmoother` 的插值/外推，`serverTick` 取姿态缓冲最新权威 tick；AIR、未知实例、未收到地面遥测、断线后返回空。
- **地面 Provider 采样**：新增纯 Java `GroundControlProviderBridge`。按注册顺序执行 `isActive`→`sample`，单次 `Sink` 记录 `set`/`triggerHorn`/`setRevving`；返回 false/异常/未写入继续尝试；赢家跨 tick 保持，切换/下车/换车/断线/注销/无赢家时精确调用一次 `onControlLost()`；`priorityKeyMappings()` 提供给 `VehicleKeyBindings`。地面相机租约与飞行租约在 `McooFlightSimCompat` 中完全隔离，`cameraOverride()`/`thirdPersonOffset()`/`viewPitchOffset()`/`viewPitchLocked()` 同时识别两类赢家。
- **输入接线**：`VehicleInputSender.sampleGround` 在原生 `GroundControlMapper` 前尝试 Provider；成功时通过同一 `control_ground` 帧发送限幅后的 throttle/steer/brake/handbrake，并按需发送 `HornPayload`、设置 `groundProviderRevving` 供 `GroundEngineSoundState`/`GroundRevTrigger` 使用。无注册或全部拒绝时 `sampleGroundNative` 逐字节保持 P6-9 行为。
- **HUD 协同**：`VehicleHud.showCornerPanel(hudEnabled, panelVisible, corner)` 统一 AIR/GROUND 角落数值门禁；顶部低油/低耐久 `renderAlertBanners` 在该门禁之前执行，因此 `setVehicleHudPanelVisible(false)` 隐藏地面角落数值但保留告警。
- **文档与版本**：`gradle.properties` `26.47.95+26.2` → `26.48.95+26.2`（功能 +1、修复数不变）；`PLAN.md`/`README.md`/`REQUIREMENTS.md`/`VEHICLE_PACK_SPEC.md` 同步；新增 `docs/wiki/Ground-Vehicle-API.md`。

## 验证

- `.\gradlew.bat :flymetothemcoo-api:test :flymetothemcoo-adapter-262:test --offline --console=plain`：API 与 adapter 全量单测（新增 `GroundApiTest`、`GroundStateApiTest`、`ProxyGroundConfigPayloadTest`、`GroundControlProviderBridgeTest`、`VehicleHudGroundStatusTest` 扩展）。最终 `.\gradlew.bat test docsCheck build --rerun-tasks --offline --console=plain` 汇总：API 18、core 326、adapter 368，合计 712 项，0 失败、0 错误、0 跳过。
- `GroundApiTest` 覆盖版本 `"1.3"`、`GroundVehicleStatus` 的 NaN/限幅/`speedKmh`/equals/hashCode、`GroundVehicleParams` 未知剖面→`""` 与 NaN、`GroundControlContext` 值语义、Provider 注册幂等/注销/顺序快照/未绑定后端与异常隔离。
- `ProxyGroundConfigPayloadTest` 覆盖通道 ID `flymetothemcoo:v4/proxy_ground_config`、13 字段往返与 profile/非有限值规范化。
- `GroundControlProviderBridgeTest` 覆盖顺序赢家、限幅、非有限归零、异常隔离、未写入落到下一个 Provider、`onControlLost` 只触发一次（切换/注销/换车/断线/reset）、喇叭与 rev 标志、临时相机申请/落选释放、`priorityKeyMappings()`。
- `GroundStateApiTest` 覆盖地面状态全部遥测通道/标志、`groundStatusOf` 的未初始化/遥测缺失/AIR 空结果、`groundParamsOf` 包线字段与 AIR/缺配置空结果。
- `VehicleHudGroundStatusTest` 覆盖 AIR/GROUND 共用的 `showCornerPanel`，证明隐藏开关对地面角落数值生效且告警横幅渲染在其之前。
- `docsCheck OK (version=26.48.95+26.2, active_docs=6)`；`:flymetothemcoo-api:javadoc`、`:flymetothemcoo-api:verifyApiJar`、`:flymetothemcoo-adapter-262:verifyReleaseJar` 由最终 `build` 覆盖。
- 未运行 `runClient` / `downloadAssets`（任务简报硬约束，保护共享 Loom 资产缓存）。
