# 飞行附属开发指南 · API 1.1

适用于 Fly Me to the Mcoo `26.36.68+26.2` 起的 Minecraft Java 26.2 客户端。需要 Java 25。服务器和客户端都安装支持独立三轴的主模组时，附属可以直接控制偏航、俯仰、横滚。只需要 HUD 数据的附属可以继续使用 1.0 的 `FlyMeApi.currentVehicleAttitude()` 和 `currentVehicleFlightParams()`，无需注册 Provider。

## 接入

把独立 API JAR 放进附属的 `libs/`，在附属的 Gradle 依赖中加入以下配置。

```groovy
dependencies {
    compileOnly files('libs/flymetothemcoo-api-26.36.68+26.2.jar')
}
```

主模组运行时已提供 API。请勿把它再次打进附属，也无需引用 `adapter262` 或 `core`。源码包和 Javadoc 包与独立 API JAR 同名，分别带 `-sources` 和 `-javadoc` 后缀。API 按 GPL-3.0-only 发布。使用 1.1 新类型的附属应声明主模组最低版本，或在加载这些类之前用 `FlyMeApi.apiVersion()` 做兼容判断。旧 1.0 Provider 仍可原样运行。

## 最小示例

在附属客户端初始化时调用一次 `FlyMeApi.registerFlightSimProvider(provider)`。下面的类可以只用 API JAR 编译。附属在每个采样周期前更新自己的开关和摇杆值。示例只在固定翼上申请三轴和镜头，关闭时让出控制权。

```java
import dev.flymetothemcoo.api.*;

public final class DemoControls implements IndependentFlightSimControlProvider {
    public boolean enabled;
    public float throttle, yaw, pitch, roll;
    public boolean brake;
    private CameraOverrideHandle camera;

    @Override
    public boolean isActive(FlightSimContext context) {
        if (!enabled) return false;
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        return caps != null && caps.independentAxes()
                && "AIRPLANE".equals(caps.flightProfile());
    }

    @Override
    public boolean sample(FlightSimContext context, VehicleInputSink out) {
        if (!(out instanceof AdvancedVehicleInputSink axes)) return false;
        camera = FlyMeApi.requestCameraOverride(
                "demo", context.instanceId(), CameraFollowOptions.FULL).orElse(null);
        if (camera == null) return false;
        axes.setAxes(throttle, yaw, pitch, roll, brake);
        return true;
    }

    @Override
    public void onControlLost() {
        if (camera != null) camera.close();
        camera = null;
    }
}
```

## 采样和回退

- 注册和注销可跨线程调用。查询、激活、采样、镜头申请与释放都在客户端主线程执行。客户端每个 tick 末尾至多发送一帧控制，通常为 20 Hz。不要在回调中阻塞、保存 Sink 或跨线程写入。
- 必须已通过握手、正在驾驶受管 AIR 载具且包允许 `flight_simulator.supported`。自主 Provider 还需要当前实例的真实飞行剖面和新鲜遥测。超过 10 个客户端 tick 没有遥测就停止自主接管。HUD 首包抵达前油量、耐久及上限可能为零。
- 按注册顺序先尝试 `isActive` 返回 true 的自主 Provider，再尝试已开启实例「模拟飞行」开关的普通 Provider。只安装自主 Provider 不会增加这个开关。每次调用独立暂存，最后一次写入决定输入类型和数值。返回 false、异常、未写入或最后一帧高级输入含非有限值时丢弃本次尝试。首个提交成功者独占该 tick，全部失败时使用原生键鼠。
- `currentControlCapabilities()` 为空表示当前没有可查询的驾驶会话。若返回 `independentAxes() == false`，例如旧服、未协商新通道、剖面不支持或参数不足，只提供基础 Sink。附属可明确调用 `set`，也可以返回 false 交回平台。平台不会把 Roll 转成 steer。
- 已接管的自主 Provider 落选、关闭、注销、换车、下机、断线或换维度时，平台自动释放镜头并调用一次 `onControlLost()`，可在此清空附属的控制状态。注销使用 `FlyMeApi.unregisterFlightSimProvider(provider)`，注册变化在采样时生效。

## 轴、单位与能力

`setAxes(throttle, yaw, pitch, roll, brake)` 的四个数均为无量纲输入，有限值限幅到 `[-1, 1]`。正 Yaw 向右，正 Pitch 低头，正 Roll 右翼下沉。旧 `set(throttle, steer, pitch, brake)` 的正 steer 仍然向左，并保留自动压坡。位置单位为格，速度为格/tick，姿态单位为度。输入角速度是欧拉角各自的变化率，不能借此直接设置飞行状态。

| 剖面 | Pitch 范围 | Roll 范围 | 油门与刹车 |
| --- | --- | --- | --- |
| AIRPLANE | ±75° | 连续横滚，读数为 [-180°, 180°) | 目标功率每 tick 增加 0.1 × 油门，零保持，负值收油并减速，brake 全刹 |
| HELICOPTER | ±48° | ±48° | 有动力时按包配置起转，油门为有符号总距，正升负降，brake 无效 |
| ROTORCRAFT | ±48° | ±48° | 未满转时用正油门预旋，持续满油门约 67 tick 达到目标满转。油门同时控制总距，brake 无效 |
| AIRSHIP、QUADCOPTER | 基础输入 | 基础输入 | 维持原有控制 |
| GROUND、未知剖面 | 无独立三轴 | 无独立三轴 | 不提供高级 Sink |

`yawRate()`、`pitchRate()`、`rollRate()` 分别为载具包的 yawSpeed、pitchSpeed、rollFactor / 10，单位为度/服务端 tick。三者都必须有限且为正。`pitchLimit()`、`rollLimit()` 与 `continuousRoll()` 可用于界面提示。地面保留转向、滑行和接地回正保护，空中零角输入不主动旋转。风、碰撞、动力、燃料、55 m/s 极速和绝对高度上限仍由服务端处理。当前没有纵向翻转。

旋翼总距归零只取消额外升降推力。满功率水平静止、无风时能保持平衡，实际有风或已有速度时仍会漂移。附属可用倾角和总距纠偏，直升机横向推力还受包内 `helicopterStrafeSpeed` 影响。自动悬停与回正由附属实现。

## 临时 Camera

只允许在 `sample` 中以当前 `context.instanceId()` 申请。所有权由实际 Provider 和实例共同决定，`ownerId` 为非空附属标识。同一 Provider 重复申请相同选项返回原句柄，冲突返回空。更改选项前先 `close()`。新申请在该次输入获胜后生效，落选尝试不会影响其他 Provider。关闭过期句柄不会撤销后续申请。

`CameraFollowOptions.FULL` 打开全部八项。也可依次指定 `threeAxisFreeCamera`、`firstPersonAttitudeFollow`、`thirdPersonAttitudeFollow`、`followYaw`、`followPitch`、`followRoll`、`cameraAttitudeSync`、`thirdPersonRollSync`。后两项沿用第一、第三人称的 FA 同步规则，需要彻底禁用 Roll 时也应关闭对应同步项。

生效期间平台暂停 MouseFlight，保留自由观察语义。释放时采用玩家最新的基础偏好和鼠标开关，不写 `client.json`。镜头和 HUD 共用原有 Camera 旋转、方向向量、碰撞与视锥路径。已经读取 `Camera.getViewRotationMatrix()` 的水平仪无需再次叠加横滚。
