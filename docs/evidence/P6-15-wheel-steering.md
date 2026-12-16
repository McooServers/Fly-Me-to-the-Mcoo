# P6-15 · Fly 原生轮式转向、大舵角与烧胎前轴支点

- **日期**：2026-12-16
- **版本**：`26.49.100+26.2`（基于 `66fd75b` / `26.48.99+26.2`）
- **环境**：Minecraft Java 26.2、Fabric Loader 0.19.3、Fabric API 0.161.0+26.2、HiOre 26.53.62+26.2、JDK 25.0.5.1

## 现象与根因

1. 默认地面移动在零速时保留低速转向系数，固定翼在地面也能原地偏航，导致轮胎打滑、车身原地旋转。
2. 原先由特技附属在外部实现轮式转向时，一方面需要服务端也安装特技附属；另一方面将抓地力裁剪后的转角回写为前轮动画，且满舵限制在 28°，导致操控转向幅度偏小；烧胎蓄力（手刹 + 油门）未围绕前轴转动车身。

## 修复

- **通道与设置**：在 `flymetothemcoo` 本体新增可选 C2S 通道 `v4/wheel_steering`（仅 1 字节布尔值），在机库设置页新增独立开关「轮式转向」，持久化到 `config/flymetothemcoo/client.json`，默认关闭。客户端驾驶时通过 `canSend` 检查支持后自动同步，服务端按玩家 UUID 记录并仅应用于其实际驾驶的实例，断线清除。
- **核心物理（`WheelMotion` / `GroundPhysicsSolver` / `AirPhysicsSolver`）**：
  - `GROUND` 载具开启轮式转向后按包内 `wheelbase` 和后轴中点积分弧线，前轮满舵角提升至 40°（`wheel_steer` 维持按 28° 换算的模型比例，允许完整显示大舵角），转速上限由包内 `turn_rate_max`、`turn_rate_high_speed_factor` 与路面附着系数共同约束，手刹漂移沿用原逻辑。
  - 手刹 + 油门进入烧胎蓄力（`launchRequest`）后打方向时，以包内前轮 `FL`/`FR` 局部中点为支点旋转车身（不打方向时不自转，不引入切向速度），松开手刹按当前车头方向直线弹射。
  - `AIRPLANE` 在干地滑行按等效轴距 4 格、后轴偏移 −1 格、满舵 40° 与包内 `yawSpeed` 上限转向；普通驾驶与独立三轴共用服务端求解；持续制动且速度低于 0.1 m/s 时归零。离地后立即恢复空中偏航。

## 验证

### 单元测试

- `GroundPhysicsSolverTest#fullLockTurnsOnlyWhenRollingAndReversesWithTravel`：覆盖 `STREET`/`RACE`/`OFFROAD` 停车零旋转、满舵 −40°、前进/倒车反向弧线与转弯半径核验。
- `GroundPhysicsSolverTest#burnoutKeepsFrontAxlePinnedAcrossHeadingWrapAndLaunchesStraight`：覆盖三种剖面在跨 ±180° 航向下的烧胎前轴支点锁定（误差 `< 1e-6` 格）、直线蓄力零旋转以及松手刹零侧滑弹射。
- `ClientSettingsTest#wheelSteeringDefaultsFalseAndRoundTrips`：覆盖默认值与序列化往返。
- `:flymetothemcoo-core:test`、`:flymetothemcoo-adapter-262:test`、`:flymetothemcoo-api:verifyApiJar`、`:flymetothemcoo-adapter-262:verifyReleaseJar`、`docsCheck` 全部通过。

### 实机沙箱验证（`wheels` / `burnout`）

| 场景 | 实测结果 |
| --- | --- |
| 进入世界自动同步已开启偏好，地面车停车右转 | 偏航 `0.0°`，位移 `0.0` 格 |
| 关闭轮式转向，保持停车右转 | 原地偏航 `+14.92°`，位移 `0.0` 格 |
| 重新开启，前进右转 / 倒车右转 | 前进 `+54.14°`（3.35 格），倒车 `−88.53°`（8.62 格） |
| 赛道野马烧胎（手刹 + 空格），不打方向 | 偏航变化 `0.0°` |
| 赛道野马烧胎期间打右方向 | 车身绕前轴旋转 `+149.06°`，前轴支点漂移 `0.0072` 格，前轮满舵 `−40.00°` |
| 烧胎后松开手刹弹射 | 沿新车头方向加速至 `24.40 m/s` |
| 固定翼普通/特技停车与滑行转向、起飞 | 停车均为 `0.0°`，滑行 `+15.89°` / `+26.96°`，起飞后恢复空中偏航 |
