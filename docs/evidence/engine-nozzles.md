# FlyMe 26.50.100 · API 1.4 固定喷口

日蚀、协和都允许动力加速，仅使用加力标记无法区分普通喷口和加力喷口。模型 `meta.fly_exhausts` 声明固定出口，复用现有模型同步。日蚀 1.0.1 的两个 JET 半径暂取 0.17 格。协和 1.1.6 的四个 AFTERBURNING_JET 使用 Olympus 出口中心和椭圆半径，包内焰面读取 `variable.fly_reheat`。

客户端用 `FlyMeApi.currentEngineStatus()` 查询驾驶车辆，`engineStatus(instanceId)` 和 `engineNozzles(instanceId)` 查询被追踪车辆。`boostActive` 表示动力加速，`afterburnerActive` 表示加力型喷口正在加力，`afterburnerIntensity` 表示视觉强度。`position` 是模型局部坐标，`worldPosition` 是插值世界坐标。仅支持机身固定出口。

Radiance 可调用 `FlyMeApi.registerExhaustRenderer(status -> …)`，每次接受整架飞机的焰面绘制后返回 true，FlyMe 将该帧模型的 `fly_reheat` 置零。未就绪返回 false，停用时关闭注册句柄。API JAR 仅用于编译。

构建检查使用 `docsCheck test :flymetothemcoo-api:verifyApiJar :flymetothemcoo-adapter-262:verifyReleaseJar`。实机验收重点为外部视角、远近模型切换与协和加力开关。
