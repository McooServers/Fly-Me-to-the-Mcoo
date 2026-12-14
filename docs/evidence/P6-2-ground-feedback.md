# P6-2 — 地面驾驶反馈闭环验证

> 日期：2026-12-15
> 范围：`GROUND` 键位重解释、网络协议扩展、地面动画变量、骨骼锚点车灯、原版轮胎粒子与地面 HUD。
> 关联：`PLAN.md` Phase 6 P6-2；`VEHICLE_PACK_SPEC.md` §4.3.2 / §6.2 / §9.3。

## 1. 实现摘要

### 1.1 地面键位与权威输入

- `GroundControlMapper`（`adapter-262/client/input`）为纯函数：`W` 与 `Space` 任一或同时按下均为 `throttle=+1`，绝不叠加；`S` 在未按前进时发送 `throttle=-1, brake=false`（`GroundPhysicsSolver` 的 `throttle < -0.05 && !brakePedal` 分支才能先刹停再倒车）；`W`+`S` 发送 `throttle=0, brake=true`；`A`/`D` 保持左正；`Left Shift` 为手刹。
- `VehicleInputSender` 通过 `ClientProxyState.config.airplane() == false` 判定地面载具（无载具 ID 分支），使用 `v4/control_ground`；若服务端缺少该通道则回退 `v4/control`（手刹位不可用，符合旧端兼容）。
- `ClientActuatorController` 在地面载具上把 `G` 改为 `HornPayload` 请求，不再发起落架动作。
- `MouseFlight` 对地面载具强制关闭鼠标转向/俯仰接管，保留自由观察。

### 1.2 网络协议（协议 v4 新通道）

| 通道 | 方向 | 要点 |
| :--- | :--- | :--- |
| `v4/control_ground` | C2S | `seq`、`instanceId`、`throttle`、`steer`、`brake`、`handbrake`；构造时 clamp 到 `[-1,1]`，服务端再次校验实例/归属/驾驶位/序号 |
| `v4/horn` | C2S | `seq`；服务端 `allowControlPacket` + 8 tick 冷却 + owner/驾驶位校验后播放 `SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0)` |
| `v4/proxy_ground_telemetry` | S2C | 10 Hz；仅 `GROUND`；每次发送前 `ServerPlayNetworking.canSend`；`flags` = braking/reversing/handbraking/drifting/onGround |

- `ProxyGroundTelemetryPayload` 的浮点字段全部有限化，`steeringWheelNorm` 钳制到 `[-1,1]`，`flags` 只保留 5 位。
- `ClientProxyState` 保存最新 flags 与 `GroundTelemetrySmoother`；`wheelSpinDeg` 按“包间角速度”外推（`delta / max(1, ticksSinceUpdate)`），其余通道以 20 Hz 指数逼近并在 partial tick 线性采样。超大角度跳变（>7200°）视为传送并直接 snap。

### 1.3 动画、灯光、粒子与 HUD

- `BBAnimationVariables.GROUND_VARIABLES` 新增 20 个变量；`DefinitionJsonSupport.KNOWN_ANIMATION_VARIABLES` 同步放行，`tools/prepare_ground_bbmodel.py` 的 `wheel_spin` / `wheel_steer` / `steering_wheel` / `hood` / `trunk` 表达式全部可解析。
- `ProxyModelRenderer.writeGroundVariables` 每帧写入平滑值：`wheel_steer = wheelSteerDeg / 28`（与 `variable.wheel_steer * 28` 的组 Y 旋转对齐），`steering_wheel` 直接使用 `[-1,1]` 归一值，`headlights` 跟随 `lightsOn`、`brake_lights` = 脚刹或手刹、`reverse_lights` = 倒车；非地面载具与预览路径一律 `resetGround()` 归零。
- `LightEvaluator` 新增 `GroundLightState` 重载与 `headlight(s)` / `brake_light(s)` / `reverse_light(s)` 变量；`VehicleLightRenderer.LightPass` 将 `groundBraking` / `groundHandbraking` / `groundReversing` 传入。`BBModelRenderer.ObjectRenderHook` 新增默认空实现 `onBone`，在骨骼局部变换后回调；`LightPass.onBone` 支持 `objectName` 命中骨骼组，`boneComponentLocal(pos, center)` 在无 `center` 时直接用 `pos`、有 `center` 时用 `pos - center`。
- `VehicleGroundEffectsController`：漂移或 `braking && speed > 6 m/s` 每 2 tick 在后轮生成 `CAMPFIRE_COSY_SMOKE`/`SMOKE`；`speed > 5 m/s` 每 3 tick 生成 `BlockParticleOption(ParticleTypes.BLOCK, blockBelow)`，脚下空气跳过；复用 `BlockPos.MutableBlockPos`。
- `VehicleHud` 地面分支显示 m/s、km/h、燃料、耐久与 `REV`/`BRAKE`/`DRIFT`/`HANDBRAKE`/`LIGHTS` 状态；飞机专用高度/油门行隐藏。

## 2. 单测与门禁

新增/更新的自动化覆盖：

- `flymetothemcoo-core`：`LightEvaluatorTest`（headlight 不受 AGL、brake light 手刹/脚刹 + `independent`、reverse light）、`GroundTelemetrySmootherTest`（首帧种子、角速度外推、实际 tick 间隔、传送 snap、非有限值拒绝、clear）。
- `flymetothemcoo-adapter-262`：`GroundPayloadTest`（三个新 payload 的 identifier/round-trip/clamp/flags）、`GroundControlMapperTest`（W/Space 不叠加、S 倒车制动位、W+S 双踩、A/D、Shift、G 仅地面）、`GroundAnimationVariablesTest`（20 变量读写、resetGround、prepare 表达式）、`AnimationVariablesLodTest`（29→49 变量注册）、`DefinitionLoaderGroundTest`（白名单放行）、`VehicleLightAnchorMathTest`（骨骼锚点坐标换算）、`VehicleGroundEffectsTest`（后轮偏移）、`VehicleHudGroundStatusTest`（地面状态标签）。

门禁结果（本次执行）：

```text
./gradlew clean test compileJava compileClientJava   # 见最终验证记录
python tools/docs_check.py                            # docsCheck OK (version=26.44.88+26.2, active_docs=6)
```

## 3. 已知边界与后续

- 本记录为代码与自动化验证证据；地面驾驶手感的实机截图/视频需在实机 Playtest 轮次补充（沿用 `feedback` 的 RCON + 窗口截图流程）。
- 包内 `sound.horn` OGG 自定义音效仅为预留扩展：当前使用原版山羊号角以保证未装客户端附近玩家也能听见。
- 地面刹车灯/倒车灯若需在 `lightsOn=false` 时点亮，`lights.json` 必须声明 `independent: true`；这是既有灯光语义，不是本轮新增分支。
