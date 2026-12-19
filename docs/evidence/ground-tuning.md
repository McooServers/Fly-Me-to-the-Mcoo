# 26.66.133 地面载具零和调校（API 1.8）

## 现象与目标

客户端驾驶附属（如 Mcoo Like Jagger）希望在不引入新配件、不破坏多人服平衡的前提下，提供类似地平线的车辆手感滑块调校。由于地面物理完全由服务端 `GroundPhysicsSolver` 权威解算，需要通过受限的可选通道下发零和权衡参数。

## 设计与实现

- **公开 API（`flymetothemcoo-api`）**：新增 `GroundTuning(gearRatio, driftBalance, brakeBias, suspension, steeringRatio)`（全轴严格限幅至 `[-1, 1]`，非有限值归零，`STOCK` 为全零）及 `GroundInputSink#setTuning(GroundTuning)`。
- **零和物理映射（`flymetothemcoo-core`）**：新增 `GroundTuningMath.apply`，原厂全零零分配直接返回原配置；非零轴在 `GroundPhysicsConfig` 合法区间内成对权衡，并实时通过 `GroundSuspensionDynamics#reconfigure` 调整悬架弹簧与阻尼频率，不重置现有行程。
- **网络与安全（`flymetothemcoo-adapter-262`）**：新增可选 `v4/control_ground_tuning`（`GroundTuningPayload`），仅在调校变化或换车时按需发送；服务端复用 `VehicleRequestGate.allowControlPacket` 限频并校验非空 UUID、五轴有限且在 `[-1, 1]`、归属权及在座驾驶位；离座、断连或回退原生控制自动恢复原厂配置。

## 验证

- `GroundTuningMathTest`：覆盖 `STREET` / `RACE` / `OFFROAD` 三种基础剖面，验证全零零分配、五轴成对权衡方向、短齿比起步加速快于长齿比、长齿比极速高于短齿比，以及失去驾驶控制后自动恢复原厂配置。
- `GroundPayloadTest`：验证 `v4/control_ground_tuning` 往返编解码与 `hasValidValues()` 越界/NaN/空 UUID 拦截。
- Minecraft 26.2 实机沙箱（配合 Mcoo Like Jagger 2.1.0）：`road_tune-1797681924718` 验证原厂 28.0 m/s 车辆在短齿比 `-1.0` 下实测极速 `24.07 m/s`，行驶中实时切换至长齿比 `+1.0` 后提升至 `31.92 m/s`；`drift-1797681968006` 连续 513° 漂移与回正无回归。
- `docsCheck`、全量 Gradle 单测、`:flymetothemcoo-api:verifyApiJar`、`:flymetothemcoo-adapter-262:verifyReleaseJar` 均已验证。
