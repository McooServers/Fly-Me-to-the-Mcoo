# 飞行附属 API 1.1 验证记录

2026-12-12，Fly Me to the Mcoo `26.36.68+26.2`，Minecraft Java 26.2，Fabric Loader 0.19.3，Fabric API 0.161.0+26.2，Zulu Java 25.0.4。接入方法见[飞行附属开发指南](../wiki/Flight-Control-API.md)。

## 现象

1.0 的 Provider 只有实例开关开启后才被调用，转向和横滚耦合。Provider 写入部分轴再放弃时，输入已经流入公用输出。启用 MouseFlight 会屏蔽姿态跟随。快速换机还可能读到上个 HUD 快照。

测试连续横滚时，目标 −179.9° 的视图矩阵读数曾为 −179.90309°。175° 到 −175° 的插值终点也可能返回 185°。第三人称切换前置镜头时，完整跟随会覆盖原版镜像方向。

## 根因

- 原采样器统一检查实例开关，共享转发式 Sink。旧包只有 throttle、steer、pitch、brake，服务端按 steer 生成自动压坡。HUD 帧没有实例 ID。
- 镜头从持久设置读取，MouseFlight 的请求与实际启用状态共用一个变量。JOML 1.10.8 在接近 ±180° 时从单精度半角正弦推导余弦存在消减误差。`Mth.rotLerp` 仅约束插值差，未包裹最终角度。原版镜像在 `Camera.alignWithEntity` 内先加 180° 偏航并反转俯仰，替换姿态时需要保留此变换。

## 修复

- 自主和普通 Provider 分组仲裁，逐次暂存，只提交第一份成功输入。镜头请求与获胜的注册项绑定，注销后同对象重注册也会先释放旧会话。HUD 关联挂载实体 UUID，换世界和断线清空缓存。
- 增加协商通道 `v4/control_axes`，与旧帧共用驾驶权限、限流和序号。服务端从实例定义判断能力，复用原有 AIR 求解器。新通道只传操纵输入。
- 通过统一临时策略暂停 MouseFlight，保留并恢复用户请求值。横滚四元数使用双精度半角正余弦，插值结果归一化，前置跟随按反向视线镜像。沿用原有视锥、偏移与碰撞路径。

## 验证

### 构建、契约和安全

在仓库根运行 `.\gradlew.bat --offline build docsCheck`。全量 404 项通过（API 7、core 174、adapter 223，失败、错误和跳过均为 0）。`verifyApiJar`、`verifyReleaseJar` 校验许可、依赖和打包边界。开发指南里的 `DemoControls.java` 使用 `javac -cp flymetothemcoo-api/build/libs/flymetothemcoo-api-26.36.68+26.2.jar -d build build/DemoControls.java` 通过编译。

- `IndependentProviderTest`、`McooFlightSimCompatTest` 覆盖自主优先、旧开关、拒绝空提交、返回 false、异常、保留过期 Sink、失效句柄、争用、换实例、遥测中断、注销重注册和清理回调。
- `ClientHandshakeTest`、`ControlCapabilitiesTest`、`VehicleControlBufferTest`、`VehicleRequestGateTest` 覆盖握手、协议错配、旧帧原布局、新帧 34 B（seq 为 0，不含通道头）、权限、实例、剖面、非法轴、共享序号、限流和超时。按输入帧编码、解码、校验、求解的顺序，关闭实例开关、无风、已离地时，分别输入 yaw +1、pitch −1、roll +1，单 tick 的 (yaw, pitch, roll) 增量为 (5, 0, 0)、(0, −4, 0)、(0, 0, 4.5) 度。
- `AdvancedControlsTest` 覆盖固定翼 80 tick 完整横滚，三剖面分轴、边界、失去控制及模式切换。HELICOPTER 和 ROTORCRAFT 在无风、满功率、水平静止的受控条件下零输入 200 tick，Y 保持 100、速度保持 0。代表配置总距 ±1 时垂直速度增量为 ±0.0325 格/tick。纵横向纠偏可由倾角与总距实现，实际可用推力取决于包参数。没有实现自动定点算法。
- `CameraPolicyResolverTest` 与 `CameraRollInterpolationTest` 覆盖手动偏好更新、自由观察、镜像以外的矩阵组合、±75° / ±48° 俯仰和 ±179.9° 横滚边界。矩阵横滚回读误差 ≤ 0.0001°。

### 本地专用服联机

测试使用隔离目录和回环地址。主模组以 standalone JAR 装入客户端和专用服。服务端开启 `-Dflymetothemcoo.devHooks=true` 供测试指令使用，加载 7 个包、85 项资产、0 加载错误。客户端单独安装测试附属，编译时只引用公开 API 与 Minecraft/Fabric、JOML。未向发布包加入测试钩子。

1. 将 `mouseFlightDefault` 设为 true，将 `threeAxisFreeCamera`、`cameraAttitudeSync`、`thirdPersonRollSync` 设为 false。进入测试服后用 `execute as ApiTester at @s run flymetothemcoo proxy def example_biplane:biplane` 在空中生成测试实例。保持实例「模拟飞行」关闭。
2. 自主 Provider 查询到 AIRPLANE，Yaw/Pitch/Roll 速率分别为 5/4/4.5 度每 tick。申请 `CameraFollowOptions.FULL`。油门 0.9，11–18 tick 仅给 yaw +1，31–36 tick 仅给 pitch −0.5，56–65 tick 仅给 roll +1，其他角输入为 0。每 0.4 秒从专用服执行 `execute as ApiTester run flymetothemcoo state`。原包风系数 0.025，存在小幅风偏。
3. 从客户端 `Camera.getViewRotationMatrix(new Matrix4f())` 取 v，用 `degrees(atan2(-v.m10(), v.m11()))` 读横滚，并以 0.0001 容差逐元素比较相机四元数共轭矩阵。第 122 帧后停止自主激活。服务端与客户端进程均正常退出。客户端设置文件前后 SHA-256 同为 `07c824d34e30c17695d41a3f32107a604d0abe40ef3eda630c915d26b03a984f`。

| 专用服读数时刻 | yaw | pitch | roll |
| --- | ---: | ---: | ---: |
| 11:12:44 初始 | 0.2 | −0.2 | 0.0 |
| 11:12:45 偏航后 | 40.3 | −0.1 | 0.0 |
| 11:12:46 俯仰后 | 39.3 | −13.2 | 0.0 |
| 11:12:47 横滚后 | 38.1 | −14.3 | 45.0 |

| 实机截图 | 矩阵采样 tick | 横滚读数 | 相机矩阵一致 |
| --- | ---: | ---: | --- |
| [后置第三人称](api-1.1/camera-82.png) | 80 | 44.999998° | 是 |
| [前置第三人称](api-1.1/camera-97.png) | 95 | −44.999995° | 是，反向观察 |
| [第一人称](api-1.1/camera-116.png) | 115 | 45.000002° | 是 |
| [退出后](api-1.1/camera-138.png) | 135 | 0° | 是，MouseFlight 恢复 |

截图来自相邻稳定帧。镜头跟随时机翼水平、云层倾斜，退出后原鼠标瞄准标记恢复。原版离线聊天提示短时遮住右上角 HUD。离线测试账号的在线资料和 Realms 请求失败，不影响回环联机。未安装实际 Aerobatics 或 Flight Assistant，未直接验收其控制律或水平仪画面。

### 新旧组合

| 客户端 | 专用服 | Provider | Hello / Ack 位集 | 结果 |
| --- | --- | --- | --- | --- |
| 26.36.68 | 26.36.68 | 1.1 自主 | 26 / 103 | 独立三轴，第一帧 mouse=true、第二帧 false，退出后 true |
| 26.36.68 | 26.35.68 | 1.1 自主 | 26 / 39 | independentAxes=false，只得到旧 Sink，50 次简单输入生效 |
| 26.35.68 | 26.36.68 | 1.0 普通 | 10 / 39 | 开启实例开关后 50 次采样，保留自动压坡 |
| 26.36.68 | 26.36.68 | 同一份 1.0 二进制 | 26 / 103 | 无需重新编译，旧 set 仍为简单操纵，50 次采样 |

最后两行使用同一份以旧 API 编译的测试附属，SHA-256 均为 `417aa9be36d846f058135dfcb5626916ab90ca4e1080b79fcfe36476a3dc5a15`。换维度、异常和多 Provider 交接由生命周期逻辑及单元测试覆盖，本次未在实机逐项注入故障。
