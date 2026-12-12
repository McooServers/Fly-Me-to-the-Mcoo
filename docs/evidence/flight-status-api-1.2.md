# 飞行附属 API 1.2 验收

2026-12-12，`26.37.68+26.2`，Minecraft Java 26.2，Fabric Loader 0.19.3，Fabric API 0.161.0+26.2，Java 25.0.4。使用方法见[飞行附属开发指南](../wiki/Flight-Control-API.md)。

## 现象

普通 Provider 需要逐架开启「模拟飞行」。仪表附属想替换五行数值时，隐藏整层 HUD 会同时丢失顶部告警和 MouseFlight 准星。既有只读接口缺少目标功率、耐久、燃料、告警位和飞行包线。

## 根因

- 1.1 的普通 Provider 仍由存档中的实例开关控制。单独绘制 HUD 不应依赖飞控是否接管。
- 旧 `v4/hud` 没有实体、实例或服务端时刻，按收包时的挂载关系推断存在快速换车时读错实例的风险。姿态缓冲还存在回放延迟，直接拼接最新 HUD 帧与回放姿态会错时。
- 当前固定翼升力随速度、方向与姿态连续变化，求解器没有单一失速临界值。未声明滑行速度和显式配置零也有不同语义。

## 修复

- 在已握手、本地驾驶、有新鲜遥测、受管 AIR 且包允许的前提下，先尝试自主 Provider，再尝试普通 Provider。移除机库行，保留旧客户端所需的存档与网络字段。原生输入、服务端校验与协议 v4 控制帧不变。
- 新驾驶员帧 `v4/pilot_telemetry` 将实例 UUID、原遥测和 HUD 绑定。按 `canSend` 选择新帧或旧帧，旁观者不接收私有 HUD。客户端用同一个姿态回放时钟选择离散样本，面板显示与 API 共享读数。只有面板受会话可见性控制。`powerAvailable()` 读取服务端动力许可，`powered()` 还要求当前平滑功率为正。
- 新的 `v4/proxy_flight_limits` 按配置发送。复用求解器的限制与直升机响应曲线。可选 `limits.stall_speed` 仅用于固定翼仪表，缺省、未知和不适用值返回 `NaN`，不改变气动模型。

## 验证

### 构建及自动测试

- `.\gradlew.bat --offline test --rerun build docsCheck` 覆盖 API、core、adapter 单测、`verifyApiJar`、`verifyReleaseJar` 和文档门禁。共 413 项通过（API 10、core 174、adapter 229），无失败或跳过。
- `FlyMeApiTest` 检查未绑定后端、抛错隔离、空查询、实例匹配、比例、停机待命、断油惯性、出力状态与旧构造器。`PilotHudSessionTest` 检查时间线、旧帧、环形缓冲、会话切换和过滤后的告警位。`ProxyFlightParamsPayloadTest` 对两条新帧做全量往返并断言没有剩余字节。
- `PackZipLoaderTest` 检查旧包、合法告警速度、非法类型、非固定翼和越界输入。`VehicleControlBufferTest` 核对固定翼、直升机、地面载具限制。`IndependentProviderTest` 覆盖旧实例位为 false 时普通飞控接管及优先级回退。
- 使用 `javap -public -s` 将 `26.35.67` 和 `26.36.68` 的独立 API JAR 与本次产物逐类比对。1.0 的 7 个和 1.1 的 12 个公开类型均保留原签名。运行时从 standalone JAR 中读取嵌套 API，逐个比较 15 个 class 文件。源码和 Javadoc 覆盖 13 个公开类型。
- 提取 Wiki 的 `PilotOverlay`、`DemoControls`、`ExampleHudBridge` 和 `MyFlightAddonClient` 用 Java 25 编译。前三者只用 API JAR，最后一个另需 Fabric Loader。四个示例均在 1.2 通过，后两个还用 `26.35.67` 的 1.0 API 编译通过。

### 回环专用服

使用隔离测试世界和客户端。双端装主模组和 Fabric API。服务端为本地测试开启 `-Dflymetothemcoo.devHooks=true`，客户端额外安装只依赖公开 API、Minecraft 和 Fabric 的测试附属，无 HiOre。测试包为双翼机副本，增加 `limits.stall_speed = 6.25`。客户端启用 MouseFlight，未开启任何实例飞控开关。

1. 启动时注册普通 `FlightSimControlProvider`。以 `ApiTester` 驾驶该载具。前 22 次采样调用 `set(0.35f, 0, 0, false)`，之后返回 `false`，第 31 次先写入刹车与转向再抛测试异常。平台记录 `event=flight_sim.provider_error`，后续正常采样，鼠标飞行仍启用，目标油门稳定在 77%。
2. 由测试服执行 `execute as ApiTester run flymetothemcoo fuel set 9`。第 20、95 次采样后隐藏面板，第 68 次恢复。第 116 次后服务端执行 `flymetothemcoo store ApiTester`，再召唤同定义的新实例。收纳后三个当前查询均为空，新实例 ID 不同，面板自动恢复。
3. 客户端对 151 次非空状态查询核对姿态、参数、匹配实例与错误 ID。无错配。tick 750 的平滑功率为 0.6828589，`powered()` 为真。换车后 tick 841 的满油实例功率为零，`powered()` 为假。新包线按失速、极速、最大 Y、普通俯仰、普通横滚、安全碰撞速度、地面滑行速度顺序为 `6.25 / 55 / 330 / 75 / 45 / 5 / 3`。配置文件前后 SHA-256 同为 `07c824d34e30c17695d41a3f32107a604d0abe40ef3eda630c915d26b03a984f`。

| 实机截图 | 相邻采样的服务端 tick | 目标功率 | 燃料 | 低燃料警报 | 画面 |
| --- | ---: | ---: | ---: | --- | --- |
| [面板隐藏](api-1.2/hud-hidden.png) | 750 | 77% | 7.64% | 开 | 顶部告警与绿色准星均保留 |
| [面板恢复](api-1.2/hud-restored.png) | 780 | 77% | 6.34% | 开 | 五行数值、顶部告警及准星同时可见 |
| [新实例](api-1.2/hud-remount.png) | 841 | 0% | 100% | 关 | 面板恢复且无上一架的告警 |

### 新旧双向兼容

| 客户端 | 服务端 | 结果 |
| --- | --- | --- |
| 1.2 | 1.1 | 旧 HUD 保留，普通 Provider 收到采样。两次挂载期间 `currentVehicleStatus()` 始终为空，未拼接无实例标识的旧帧 |
| 1.1 | 1.2 | 原 1.1 测试附属无需重新编译。三轴与镜头仍生效，第一人称读取横滚 45°，矩阵一致，退出后 MouseFlight 恢复 |

三组客户端与服务端均正常退出。使用测试附属验证平台公开契约，未安装 Mcoo Flight Simulator 的新版实现，未对该附属的自动驾驶、自动油门、飞行指引、计划航线或 ILS 作实机验收。告警音效由原有逻辑及单测覆盖。
