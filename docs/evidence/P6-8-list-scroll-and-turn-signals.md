# P6-8 — 载具列表平滑滚动与地面自动转向/双闪（26.47.94+26.2）

> 批次：2026-12-15 P6-8 / Batch 14
> 范围：全部/收藏载具列表弹窗连续像素滚动；地面 `A`/`D` 自动转向灯、耐久 `<20%` 自动双闪；三款地面包灯位更新（吉普倒车灯挪至后保险杠外下角）。

## 1. 列表弹窗滚动（Client GUI）

### 现象与根因

`VehicleListModal` 原实现把卡片做成 5×2 固定分页：点击右侧条带执行 `page = (page + 1) % pages`，既无滚轮入口，也没有可拖拽滑块。每页之间直接替换 10 张卡片，因此视觉上从第 1–2 行硬切到第 3 行。26.2 的 PIP 模型预览按 `OreModelPreview` 的提交矩形渲染，任何父级矩阵平移都必须被 PIP 跟随才能不错位。

### 修复

- 新增纯 Java `ListScrollMath`：`clampScroll`、`wheelTarget`、指数 `approach`、内容高度/最大偏移、滑块比例与反算、可见行窗口。
- `VehicleListModal` 改为一个 `ListContent` 根 + `ListViewport`（628×296）+ `ListChrome`（可拖拽滚动条）：
  - 状态为 `targetScrollY` 与 `scrollY`（float），每帧以 22/s 指数逼近，40 px/格滚轮，不再整页切换。
  - `ListContent.wheel()` 位于父链末端：鼠标停在卡片、3D 预览、滚动条或视口空白处都能命中并滚动；弹窗独占事件，无穿透。
  - 卡片不参与分页；所有卡片按 `y = FIRST_ROW_Y + row*132 - scrollY` 连续布局。`applyLayout()` 直接写入每张卡的 `layoutNode().frame()` 并 `syncFrames()`，避免每帧整树 Taffy 重排，同时让命中测试与渲染使用同一坐标。
  - `ListViewport` 对卡片渲染/更新做视口相交筛选，`ctx.pushClip(bounds())` 包裹 2D 与 3D 预览；`GarageGameObjectRenderer` 从当前 pose 读取预览矩形并把 active scissor 写入 `ModelPreviewState`，PIP 被严格裁在视口内且保持卡片内居中。
  - 滚动条滑块高度 = `max(24, trackH * viewportH/(viewportH+maxScroll))`；按下滑块按偏移拖动，点击轨道空白把滑块中心跳到点击位置并继续拖动，`pointerUp` 释放；无溢出时隐藏轨道。
  - 搜索框/筛选变化与重新打开弹窗复位到 0；服务器状态刷新保留当前偏移并重新 clamp。
- 移除 `1/2` 页码角标。

### 验证

- `ListScrollMathTest`：边界 clamp、滚轮正负步进与 clamp、指数收敛不越界、2/3 行内容高度（260/392 px）与最大偏移（0/96 px）、滑块比例/反拖、部分卡片可见行窗口。
- `VehicleListModal` 客户端源集编译通过（`compileClientJava`）。

## 2. 地面自动转向灯与低耐久自动双闪

### 服务端权威判定

- `GroundPhysicsSolver` 新增 8 tick 灭灯保持（`TURN_SIGNAL_HOLD_TICKS`）：
  - `A` → `steerInput > 0.1` → 左转向灯（+X 侧）；
  - `D` → `steerInput < -0.1` → 右转向灯（-X 侧）；
  - 反向输入立即切换，松开 8 tick 后熄灭；无人驾驶时保持计时自然衰减，不残留旧灯。
- 双闪：`maxHealth>0 && health < maxHealth*0.20`，在 `GroundPhysicsSolver.groundState()` 中计算，与驾驶输入/大灯开关/停放无关；维修回血到 `>=20%` 当帧关闭。`GroundStateSnapshot` 新增 `turnLeft`、`turnRight`、`hazard`。
- `VehicleRuntime.buildGroundTelemetryPayload()` 把三个状态写入 `flags`；无人停放仍由每 2 tick 的低频追踪遥测发送，新进入追踪的玩家由 `VehicleRuntimeRegistry.sendConfigAndTelemetry()` 初始同步，不增加每 tick 广播。

### 协议（v4 零破坏）

`ProxyGroundTelemetryPayload.flags` 新增空闲高位：

| 位 | 常量 | 含义 |
| :--- | :--- | :--- |
| 13 | `FLAG_TURN_LEFT` | 左转向灯（含双闪覆盖） |
| 14 | `FLAG_TURN_RIGHT` | 右转向灯（含双闪覆盖） |
| 15 | `FLAG_HAZARD` | 耐久 `<20%` 自动双闪 |

帧布局仍是 11 float + varint；旧客户端解码后忽略未知高位。`FLAG_ALL_MASK` 已包含三位，`-1` 溢出被裁剪。

### 客户端灯光与 HUD

- `LightEvaluator.GroundLightState` 保留 3 参构造并扩展 `turnLeft/turnRight/hazard`。
- 新增变量：`turn_left_light`/`turn_signal_left`/`left_turn_light`（`hazard || turnLeft`）、`turn_right_light`/`turn_signal_right`/`right_turn_light`（`hazard || turnRight`）、`hazard_light`/`hazard_lights`（仅 hazard）。转向灯配置 `independent: true` + 第二个 `8_8_0_cycle` visibility 门，左右/前后同相。
- `ClientProxyStateRegistry` 接收三位；`VehicleLightRenderer` 喂给 `GroundLightState`；`ProxyModelRenderer` 输出 `turn_left`/`turn_right`/`hazard` 动画变量（`BBAnimationVariables.SIGNAL_VARIABLES`）。
- HUD 状态行新增 `HAZARD`（双闪）与 `◀`/`▶`（转向灯）。

### 三款载具包灯位（模型未缩放格；左=+X，右=-X，车头 +Z）

| 载具 | 灯 | 世界坐标（x, y, z） | 颜色 / 驱动 |
| :--- | :--- | :--- | :--- |
| 吉普 | 左前转向 | +0.47, 0.30, 1.225 | FF9900 / turn_left_light + 8_8_0_cycle |
| 吉普 | 右前转向 | -0.47, 0.30, 1.225 | FF9900 / turn_right_light + 8_8_0_cycle |
| 吉普 | 左后转向（原上层琥珀位） | +0.389, 0.692, -1.142 | FF9900 / turn_left_light + 8_8_0_cycle |
| 吉普 | 右后转向 | -0.389, 0.692, -1.142 | FF9900 / turn_right_light + 8_8_0_cycle |
| 吉普 | 倒车灯（后杠左右外下角） | ±0.44, 0.30, -1.14 | E8F6FF / reverse_light |
| 吉普 | 尾灯/刹车（中层红条） | ±0.389, 0.570, -1.142 | CC1818 / FF1A1A |
| 野马 65 | 左/右前转向 | ±0.84, 0.50, 2.47 | FF9900 / turn_*_light + 8_8_0_cycle |
| 野马 65 | 左/右后转向（最外灯条） | ±0.875, 0.875, -2.42 | FF9900 / turn_*_light + 8_8_0_cycle |
| 野马 65 赛道 | 左/右前转向 | ±0.84, 0.50, 2.46 | FF9900 / turn_*_light + 8_8_0_cycle |
| 野马 65 赛道 | 左/右后转向 | ±0.875, 0.812, -2.44 | FF9900 / turn_*_light + 8_8_0_cycle |

吉普后保险杠实测：车体 mesh 后表面 `z=-1.125`、外缘 `x=±0.5`、底边 `y=0.281`；倒车灯取 `x=±0.44, y=0.30, z=-1.14`（向 -Z 凸出 0.015），正好在左右后轮正上方、后杠外下角。前杠前表面 `z=1.219`，前转向灯取 `z=1.225`。野马三连尾灯外条中心 `x=±0.875`，普通版 `y=0.875`、赛道版 `y=0.812`；前大灯下缘 `y≈0.56`，前转向灯取 `y=0.50`。

`tools/rebuild_ground_packs.py` 新增 8 个转向灯 spec、吉普倒车灯新坐标，并把 `8_8_0_cycle` 作为第二个 visibility 门写入 `brightnessAnimations`；`seat.x`（野马 0.51、吉普 0.44）与 `front_wheel.z > rear_wheel.z` 朝向守卫保持。三包已同步到 `载具包/` 与 `run/config/flymetothemcoo/packs/`。

### 验证

- `GroundPhysicsSolverTest.automaticTurnSignalsFollowLeftPositiveSteeringAndHoldForEightTicks`：`A`→左、`D`→右、反向立即切换、7 tick 后仍亮、第 8 tick 熄灭。
- `GroundPhysicsSolverTest.lowDurabilityDrivesHazardEvenWithoutADriver`：19.99% 无人仍 hazard、20.00% 非 hazard、回血清除。
- `LightEvaluatorTest.automaticTurnSignalsBlinkWithTheCycleAndHazardOverridesBothSides` 与 `hazardTurnsBothIndicatorsOnAndOffInTheSameCyclePhase`：别名、忽略 `lightsOn`、hazard 覆盖两侧、`8_8_0_cycle` 相位 0–7 亮/8–15 灭同相。
- `GroundPayloadTest.automaticSignalBitsRoundTripInTheExistingFlagsVarint`：bit 13..15 往返、与 5..12 无冲突、`-1` 掩码。
- `GroundPackLampAndSteeringTest`：三包全部灯锚点仍落在灯罩几何 0.05 格内；新增左/右 X 符号全量断言与吉普后杠倒车灯位置断言。
- `GroundPacksEndToEndValidationTest`：三包灯光变量包含 `turn_left_light`/`turn_right_light`。

## 3. 完整回归

```powershell
.\gradlew.bat test docsCheck build
```

结果记录：`gradlew test` 0 失败 / 0 跳过；`docsCheck OK (version=26.47.94+26.2, active_docs=6)`；`build` 成功且 `standaloneJar` 校验无内置第三方模型/音频（模型与 OGG 仅来自用户本地 `载具包/`）。