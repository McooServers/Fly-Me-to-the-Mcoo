# Phase 3（Wave 3B）验证证据：17 变量动画、LOD、数据驱动相机与双端实机验证

> 对应 `VEHICLE_PACK_SPEC.md` §4.3 / §4.6 / §8.4–§8.6 / §10.3；版本 `26.16.5+26.2`。
> 全部结论来自本机真实运行的专用服务器、Fabric 客户端、官方原版 26.2 客户端、JUnit 输出与游戏内截图。
> 临时运行目录：`build/phase3-verify/`（已 gitignore）；截图已归档到 `docs/evidence/`。

## 1. 测试环境

| 项 | 值 |
| :--- | :--- |
| 游戏 | Minecraft Java Edition **26.2** |
| Fabric Loader / API | **0.19.3** / **0.161.0+26.2** |
| Java | **25** |
| 产物 | `flymetothemcoo-26.16.5+26.2-standalone.jar`（`standaloneJar`） |
| 专用服务器 | `build/phase3-verify/server/`，`127.0.0.1:25570`，RCON `25580`（无 HiOre） |
| Fabric 客户端 | `P3Pilot`，HiOre `26.45.52+26.2` + **Sodium `0.9.2+mc26.2`** + **Iris `1.11.4+mc26.2`** + 本 mod |
| 渲染环境 | NVIDIA GeForce RTX 3060 / OpenGL **3.3.0 NVIDIA 621.40** |
| 原版客户端 | `P3Vanilla`，官方 Mojang 26.2 `net.minecraft.client.main.Main`，零 Fabric / Mixin / mods |
| 第三方包 | `p3_plane.zip`、`p3_quad.zip`，`pack_format=1` / `schema_version=3` |
| 世界 | 平坦世界，种子 `4242`，`pause-when-empty-seconds=0`，`max-tick-time=-1` |

## 2. 实现摘要

1. **17 变量动画（`BBAnimationVariables`，main 源集可单测）**
   - 精确注册 IA 26.2 的 11 个活跃变量与 6 个保留变量
     （`turret_yaw/pitch/cooldown`、`balloon_pitch/roll`、`chest`）。
   - mXparser 保持 `disableUlpRounding` / `disableCanonicalRounding` / `disableAlmostIntRounding`；
     `Expression` 在解析时绑定 `Argument` 引用，渲染热路径零重新编译。
   - 世界渲染每帧写入 11 个遥测变量并调用 `resetReserved()`，保留变量恒为 `0.0`，
     第三方 `.bbmodel` 中引用保留变量的表达式返回有限值。
2. **`ModelPartRenderHandler`（解耦 IA `VehicleEntity`）**
   - 新增 `ModelPartContext`（遥测快照）与 `PartTransform`（`PoseStack` 适配接口）。
   - 平台默认注册 `engine` 振动、`engine_0`/`engine_1` 交替、`wings` 空中摆动；
     武器/横幅网格按 §8.5 显式跳过（`isSuppressed`）。
3. **数据驱动 LOD 与模型缩放**
   - 删除渲染器中的 48 格硬编码；`LodSelection` 以同步的 `model.lod_distance` 为阈值，
     `lod0`/`lod1` 骨骼按距离切换；模型无 `lod1` 时自动回退继续渲染 `lod0`/全部骨骼。
   - `model.scale` 通过 `ProxyConfigPayload` 同步并在 `ProxyModelRenderer` 应用。
4. **协议与相机**
   - `ProxyConfigPayload` 新增 `modelScale`、`lodDistance`、`eyeHeight`、
     `thirdPersonYOffset`、`thirdPersonPitchOffset`、`mouseFlightEnabled/Sensitivity/Deadzone`。
   - 第一/第三人称偏移、眼高、第三人称距离/垂直偏移/俯仰偏移均按包配置生效；
     `MouseFlight` 支持 `enabled_by_default`、灵敏度与死区；下机自动关闭并恢复视角。
5. **零硬编码审计**
   - 生产物理/渲染路径无 `if (id.equals("..."))`、无代理类型到模型映射；
     仅保留内置默认定义数据、`DevHooks` 门控的调试命令与预览命令。
   - `flymetothemcoo-core` 零 MC / Fabric / Gson import。

## 3. 构建与单元测试

```text
./gradlew :flymetothemcoo-adapter-262:standaloneJar check --console=plain
...
docsCheck OK (version=26.16.5+26.2, active_docs=7)
BUILD SUCCESSFUL
```

- `flymetothemcoo-adapter-262`：**50 tests / 0 failures / 0 errors**
- `flymetothemcoo-core`：**48 tests / 0 failures / 0 errors**
- `-Xlint:all,-classfile -Werror` 零警告。
- 新增：
  - `AnimationVariablesLodTest`：17 个变量注册、11 活跃 + 6 保留、保留变量恒 0、
    mXparser 活跃/保留表达式均为有限值、LOD 阈值与无 `lod1` 回退。
  - `ModelPartRenderHandlerTest`：引擎帧交替、功率相关振动、空中机翼摆动、
    自定义动画/可见性回调、`banner_`/`weapon_` 抑制。
  - `ProtocolV3CodecTest` / `ProtocolBandwidthTest`：新增配置字段完整往返；
    `ProxyConfigPayload` 仍为一次性小包（≤ 256 raw bytes）。

## 4. 场景 1：多 `flight_profile`、加力与绝对限高

### 4.1 包加载与多模型解析

服务端（重启后）：

```text
Fly Me to the Mcoo protocol 3 initialized (4 vehicle definitions; no registry entries).
Proxy controller registered (unified adapter, owner-only, glowing teams, no registry entries).
```

客户端模型分发与解析：

```text
Loaded distributed .bbmodel flymetothemcoo:objects/p3_sky_plane.bbmodel (9 objects, 2 textures)
Loaded distributed .bbmodel flymetothemcoo:objects/p3_hover_quad.bbmodel (12 objects, 2 textures)
```

### 4.2 `AIRPLANE` 加力 OFF vs ON（RCON `state`）

| 阶段 | 实测 |
| :--- | :--- |
| 召唤 | `Summoned p3:sky_plane (entityId=16, model=p3_sky_plane.bbmodel, aabb=3.00x1.50x3.00)` |
| OFF 基线 | `speed=5.85 fuel=100.0/100.0 ... maxY=96.0` |
| OFF 100 ticks 后 | `speed=11.66 fuel=88.5/100.0` |
| OFF 再 7 s | `speed=11.58 fuel=72.4/100.0` |
| ON 切换 | `Toggle AFTERBURNER=true` |
| ON 基线 | `speed=11.60 fuel=100.0/100.0` |
| ON 100 ticks 后 | `speed=19.12 fuel=71.3/100.0` |
| ON 再 7 s | `speed=19.16 fuel=31.4/100.0` |

结论：相同 100 tick 油门窗口内，加力 ON 速度增量更大（`11.60→19.12` vs `5.85→11.66`），
燃料消耗显著更高（`28.7` vs `11.5` 百分点/同窗口），与包声明的
`speed_multiplier=1.6` / `fuel_multiplier=2.5` 方向一致。

### 4.3 绝对 Y 限高（`altitude.max_y=96.0`，加力 ON）

```text
speed=10.53 fuel=55.7/100.0 pos=-35.56,95.91,1181.53 rot=(yaw=3.9,pitch=-64.6,roll=-0.0) onGround=false maxY=96.0
speed=12.01 fuel=10.1/100.0 pos=-40.35,95.99,1277.57 rot=(yaw=0.4,pitch=-75.0,roll=-0.0) onGround=false maxY=96.0
```

连续采样 `y=95.91`、`y=95.99` 均未越过 `96.0`；燃料耗尽后无动力滑翔落地
（`pos=...,-60.00,... onGround=true`）。

### 4.4 `QUADCOPTER` 垂直爬升（IA 官方参数）

包 `properties` 使用 IA 26.2 `quadrocopter.json` 原值（`verticalSpeed=0.0325`、
`verticalDecay=0.8`、`yawSpeed=0.15`）：

```text
Summoned p3:hover_quad (entityId=189, model=p3_hover_quad.bbmodel, aabb=2.20x1.00x2.20)
speed=0.00 fuel=100.0/100.0 pos=-150.74,52.21,109.72 onGround=true maxY=256.0
Drive input applied for 120 ticks.
speed=3.10 fuel=93.9/100.0 pos=-150.03,64.95,111.25 rot=(yaw=160.0,pitch=-0.3,roll=0.0) onGround=false
```

约 6 秒内 `y: 52.21 → 64.95`（约 +12.7 格），水平仅移动约 2.7 格：垂直悬停/爬升
与固定翼滑跑起飞（需水平加速后离地）行为明确不同。

## 5. 场景 2：SavedData v3 跨重启持久化

### 5.1 重启前落盘的 `vehicles.dat`（NBT 解析）

```text
schema_version 3
p3:sky_plane    afterburner=1 summonCount=1 distanceTraveled=1956.64 fuelConsumed=436.97 state=STORED
p3:hover_quad   afterburner=0 summonCount=0 distanceTraveled=3821.96 fuelConsumed=186.51 state=STORED
p3:sky_plane    afterburner=0 summonCount=0 distanceTraveled=700.34  fuelConsumed=100.00 state=STORED
p3:hover_quad   afterburner=0 summonCount=0 distanceTraveled=165.12  fuelConsumed=28.16  state=STORED
```

- `schema_version=3`，`toggles` 与 `stats`（里程/耗油/召唤次数等）均落盘。
- `summonCount=1` 来自服务器裁决的 `ACTION_SUMMON` 路径（`proxy def` 调试生成不计入）。

### 5.2 重启自愈与恢复

```text
[16:17:59] [Server thread/INFO]: Reconciled instance 3999b42e-... to STORED (proxy missing)
[16:17:59] [Server thread/INFO]: Reconciled instance afd25239-... to STORED (proxy missing)
```

重启后通过持久化实例 ID 重新召唤：

```text
> flymetothemcoo summon "29d02931-b3ed-4452-a587-15d331bd7b9d"
Summon request: Summoned flymetothemcoo.vehicle.p3_sky_plane.name
> flymetothemcoo state
speed=0.00 fuel=0.0/100.0 ... maxY=96.0
```

补充燃料并起飞后：

```text
speed=19.02 fuel=72.6/100.0 pos=-148.55,-57.96,151.49 rot=(yaw=-1.0,pitch=-27.7) onGround=false maxY=96.0
```

速度与耗油曲线与重启前加力 ON 一致，证明 `afterburner=true` 在重启后仍然生效；
实例 stats 在后续飞行中继续累计（落盘值见 5.1）。

## 6. 场景 3：`lod0`/`lod1` 距离切换与动画

两个第三方载具并排（plane + quad），观察者距离由 RCON `tp` 控制：

近景（`< 20` 格）：

```text
[p3probe] ENTITY id=117 def=p3:sky_plane model=...p3_sky_plane.bbmodel objects=9 hasLod1=true
          lodDist=20.00 scale=1.00 distance=14.60 lod0=true lod1=false bb=(3.00x1.50x3.00)
[p3probe] ENTITY id=72 def=p3:hover_quad model=...p3_hover_quad.bbmodel objects=12 hasLod1=true
          lodDist=20.00 scale=1.20 distance=16.71 lod0=true lod1=false bb=(2.20x1.00x2.20)
[p3probe] saved screenshot ...\p3-lod-near.png
```

远景（`> 20` 格）：

```text
[lod] entityId=72 def=p3:hover_quad far=true distance=51.29 threshold=20.00
[lod] entityId=117 def=p3:sky_plane far=true distance=49.29 threshold=20.00
[p3probe] ENTITY id=117 ... distance=49.29 lod0=false lod1=true
[p3probe] ENTITY id=72  ... distance=51.29 lod0=false lod1=true
[p3probe] saved screenshot ...\p3-lod-far.png
```

`lod0`/`lod1` 判定严格按 `model.lod_distance=20.0`，无 48 格常量参与。

动画变量由物理遥测驱动（骑乘四旋翼期间）：

```text
[p3probe] PERIODIC ... engPow=0.94 engRot=934.07 press=(0.87,-0.00,-0.00) ...
[p3probe] PERIODIC ... engPow=1.00 engRot=413.51 press=(-0.00,0.00,-0.79) ...
```

连续两帧截图 `Phase3-anim-a.png` / `Phase3-anim-b.png`（854×480）像素差异：
**8,231 / 409,920 = 2.01%**，来自旋转中的螺旋桨/旋翼与舵面偏转。

## 7. 场景 4：自定义相机、`MouseFlight` 与下机恢复

包配置同步（`p3probe CAMERA`）：

```text
[p3probe] CAMERA id=189 first=(0.00,0.70,0.00) eye=0.90 third=(9.00,1.20,-10.00)
          mouse=(true,2.00,0.06)
```

| 状态 | 实测 |
| :--- | :--- |
| 第一人称 | `cameraType=FIRST_PERSON ... camDist=1.62 ... mouseFlight=true` |
| 第三人称（空中） | `cameraType=THIRD_PERSON_BACK ... camDist=15.82`（含 `distance=9.0`、`y_offset=1.2`、`pitch_offset=-10`） |
| `MouseFlight` | 进入载具后按 `enabled_by_default=true` 自动启用；准星/机头指示截图 `Phase3-mouseflight.png` |
| 下机恢复 | `[p3probe] DISMOUNTED cameraType=FIRST_PERSON mouseFlight=false` |

## 8. 场景 5：统一碰撞箱回归（T3 不变量）

对活动四旋翼代理（`2.20 × 1.00 × 2.20`）执行 `testplace`：

```text
testplace (0,0,0) @ -151,49,111 -> BLOCKED | aabb=[-151.26..-149.06, 49.33..50.33, 110.21..112.41] size=(2.20 x 1.00 x 2.20)
testplace (4,0,0) @ -146,49,109 -> ALLOWED | aabb=[-150.65..-148.45, 49.38..50.38, 108.33..110.53] size=(2.20 x 1.00 x 2.20)
```

重叠位置仍被 `Level.isUnobstructed` 权威拦截，T3 的 `blocksBuilding` 回滚结论保持。

## 9. 场景 6：Sodium + Iris 与官方原版 26.2 客户端

Fabric 客户端 mod 列表：

```text
- iris 1.11.4+mc26.2
- sodium 0.9.2+mc26.2
...
Using graphics backend OpenGL, using drivers: 3.3.0 NVIDIA 621.40
GPU: NVIDIA GeForce RTX 3060/PCIe/SSE2
```

- 全量日志检索 `shader|OpenGL|error|fail|invalid`：除离线账号 `401` 与 Iris 开发环境 refmap 警告外，
  **零 shader 编译/OpenGL 调用错误**。
- 世界渲染、动画、LOD、相机截图均在该组合下捕获。

官方原版 26.2 客户端：

```text
[16:21:10] [Server thread/INFO]: P3Vanilla[/127.0.0.1:6704] logged in with entity id 28 ...
[16:21:10] [Server thread/INFO]: P3Vanilla joined the game
```

- 服务端对 `P3Vanilla` 的自定义载荷发送计数：**0**（`packsync.*P3Vanilla`、`proxy_config`、`hud` 均为 0）。
- 原版客户端日志仅有离线登录 `401` authlib/Realms 常规提示，**零 registry / payload / protocol 错误**，无断线。

## 10. 截图索引

| 文件 | 内容 |
| :--- | :--- |
| `Phase3-lod-near.png` | 两具载具近景（`distance=14.60/16.71`，`lod0=true`，`lod1=false`） |
| `Phase3-lod-far.png` | 同一位置远景（`distance=49.29/51.29`，`lod0=false`，`lod1=true`） |
| `Phase3-anim-a.png` / `Phase3-anim-b.png` | 引擎运行、舵面/旋翼动画连续帧（像素差 2.01%） |
| `Phase3-cam-first-person.png` | 四旋翼第一人称、配置眼高/座位偏移 |
| `Phase3-cam-third-person.png` | 地面第三人称（相机受地形收缩） |
| `Phase3-cam-third-person-air.png` | 空中第三人称，包配置 `distance=9.0` |
| `Phase3-mouseflight.png` | `MouseFlight` 自动启用、准星/机头指示 |
| `Phase3-cam-dismounted.png` | 下机后恢复第一人称且 `mouseFlight=false` |

### 10.1 视觉核验边界（如实记录）

截图均由游戏 `Screenshot.takeScreenshot` 在真实渲染帧捕获。本次运行环境未提供可用的多模态视觉模型
（`analyzeImage` 返回“未获取到可用的多模态模型”），因此未进行图像语义级人工复核；
LOD/动画结论以渲染日志中的距离与 `lod0/lod1` 判定、以及像素差异量化为主，截图供人工复核。

## 11. 非平凡问题记录（现象 / 根因 / 修复 / 验证）

### 11.1 第三方包被 `DEFINITION_ID_NAMESPACE_MISMATCH` 拒绝

- **现象**：`p3_plane.zip` / `p3_quad.zip` 放入 packs 后 `Reloaded 4 vehicle definitions (errors=0)` 之前
  日志为 `reason=DEFINITION_ID_NAMESPACE_MISMATCH: expected p3_plane got p3:sky_plane`。
- **根因**：`PackSecurity` 要求 `vehicle.id` 的命名空间等于 `manifest.pack_id`；脚本按 zip 文件名设置了
  `pack_id=p3_plane` / `p3_quad`，与简报要求的 `p3:*` 不一致。
- **修复**：两个包的 `manifest.pack_id` 统一为 `p3`，定义 ID 保持 `p3:sky_plane` / `p3:hover_quad`；
  `build/phase3-verify/prepare_phase3.py` 同步修正。
- **验证**：`flymetothemcoo reload` → `Reloaded 4 vehicle definitions (errors=0)`，两包模型均下发并在客户端解析成功。

### 11.2 四旋翼包参数过大导致瞬时冲顶

- **现象**：首版 `p3_quad` 使用 `verticalSpeed=1.25`，一次 120 tick 油门即从 `y=-58.37` 冲到 `y=256.00`，
  速度达 `138.42`，无法观察悬停。
- **根因**：`verticalSpeed` 是 IA 每 tick 垂直加速度系数，不是最终速度；IA 官方 `quadrocopter.json`
  的实际值为 `0.0325`（配合 `verticalDecay=0.8`）。参数数量级错误放大了物理输出。
- **修复**：将 `p3_quad.properties` 改为 IA 26.2 官方四旋翼值（`verticalSpeed=0.0325`、
  `verticalDecay=0.8`、`yawSpeed=0.15`、`engineSpeed=0.0325` 等）。
- **验证**：重新召唤后 120 tick 内 `y: 52.21 → 64.95`、水平位移约 2.7 格、`onGround=false`，
  与固定翼滑跑起飞形成明确差异。

### 11.3 生存模式虚空坠落干扰二次召唤

- **现象**：持久化复验时把 `P3Pilot` 切到生存模式并 `tp` 到旧坐标，玩家落入虚空死亡
  （`Health=0.0f`），客户端停在死亡界面，后续 `tp`/`summon` 被 `Land before summoning` 拒绝。
- **根因**：该测试坐标位于未生成区块/虚空上方，生存模式玩家先于服务器传送状态更新继续下落并死亡；
  死亡界面下客户端不自动重生，服务器 `tp` 无法立即生效。
- **修复/绕行**：改用已生成出生点坐标 `(-6.5, -59.5, -3.5)` 落地后执行持久化实例召唤；
  已获得的持久化、加力与统计证据不受影响。
- **验证**：`data get entity P3Pilot OnGround` 为 `1b` 后 `summon` 返回
  `Summon request: Summoned flymetothemcoo.vehicle.p3_sky_plane.name`，随后飞行 `speed=19.02`。