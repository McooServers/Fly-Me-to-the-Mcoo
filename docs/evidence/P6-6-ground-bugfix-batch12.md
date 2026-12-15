# P6-6 地面载具 Round-12 实机修复（26.45.91+26.2）

日期：2026-12-15
范围：三款地面载具包（福特野马 65 / 福特野马 65 赛道版 / 侏罗纪公园吉普）的引擎音频、高速越障、尾灯与倒车灯、轮胎接地与前铲净空。

## 1. 引擎音频：真实 Polaris-Vehicle 录音替换数学合成（问题 1）

### 现象
空格轰油门（`rev.ogg`）与引擎循环听起来像“拉肚子”：此前由 Python 合成锯齿波 + 放炮/噪声脉冲构成。

### 根因
`tools/generate_ground_engine_audio.py` 使用 FFT 合成 + `rev_clip` 内两段带通噪声脉冲（0.80 s / 0.93 s）模拟回火；锯齿谐波叠加与噪声脉冲是失真感的直接来源。

### 修复
- 新增 `tools/fetch_polaris_audio.py`：从 MIT 许可的 `Polaris-Vehicle`（LICENSE：MIT，Copyright (c) 2026 Flechazo；THIRD-PARTY-NOTICES 仅覆盖 SparkCore/Bullet/GeckoLib 代码，无音频条款）下载 12 个真实录音样本到 git-ignored 缓存 `build/ground-pack-work/polaris-sounds/`，逐个校验 `OggS`、单声道、44.1 kHz、时长。
- 重写 `tools/generate_ground_engine_audio.py`：只用真实录音。
  - 循环：`rally_car_*`（街道野马）、`formula_car_*`（赛道野马）、`suv_*`（吉普），重采样到 22.05 kHz，峰值 0.82、RMS 上限 0.50，首尾交叉淡化（seam = 0）。
  - `start.ogg`：真实低转样本 0.75 s 平滑起振（速率 0.72 → 1.0，余弦包络），无噪声/脉冲。
  - `rev.ogg`（仅两款野马）：1.05 s low → mid → high → mid，等功率交叉淡化 + 连续升调 1.0 → 1.55 → 1.2 再回落；无放炮/噪声脉冲；峰值 0.86。
- 三包 `CREDITS.txt` 追加 Polaris-Vehicle MIT 全文与音频署名。

### 数据（解码后实测）

| 文件 | 时长 | peak | RMS |
| :--- | ---: | ---: | ---: |
| mustang_idle / low | 5.84 s / 4.79 s | 0.843 / 0.838 | 0.353 / 0.353 |
| mustang_mid / high | 4.79 s | 0.838 / 0.828 | 0.355 / 0.354 |
| mustang_start / rev | 0.75 s / 1.05 s | 0.885 / 0.866 | 0.357 / 0.312 |
| mustang_race_idle / low | 5.64 s / 4.79 s | 0.828 / 0.836 | 0.372 / 0.372 |
| mustang_race_mid / high | 4.79 s | 0.866 / 0.851 | 0.401 / 0.380 |
| mustang_race_start / rev | 0.75 s / 1.05 s | 0.878 / 0.904 | 0.405 / 0.333 |
| jeep_idle / low / mid / high | 5.64 s / 4.79 s | 0.826 / 0.821 / 0.693 / 0.810 | 0.437 / 0.436 / 0.500 / 0.474 |
| jeep_start | 0.75 s | 0.870 | 0.428 |

全部 `peak <= 0.92`、无削波；`mustang_race_rev` 分段频谱质心 695 → 1708 Hz 后回落 904 Hz，听感为真实拉高转再回落。

## 2. 高速越障撞坏（问题 2）

### 现象
野马街道版 28 m/s（1.4 格/tick）全速冲 0.5 半砖、吉普 21 m/s（1.05 格/tick）冲 1.0 整格方块时被判定撞墙、掉血/停车。

### 根因
`VehicleRuntime.resolveBlockCollision` 每个 tick 只做**一次** `SweptBlockCollision` + 一次 `GroundStepResolver`：

- 28 m/s 时目标位置直接越过 1 格宽半砖，`GroundStepResolver` 在目标 footprint 内只看到后方平地（`deltaY <= MIN_RISE`），拒绝越障；
- 随后车辆被 clamp 回起点，整 tick 水平位移被计为撞墙冲击（`blockedSpeedMps = full-tick displacement * 20`），超过 `collision_safe_speed=5` 即扣血。

### 修复
- 新增纯 Java `GroundMoveResolver`（core）：水平位移 > 0.35 格时自动子步进（最多 16 步），每子步执行 `SweptBlockCollision` + `GroundStepResolver`；可跨越台阶立即 snap 到 `stepTopY` 并保留 100% 水平速度；只有真正不可跨越的墙（`> stepHeight` 或头顶阻挡）才报告 blocked 并以整 tick 速度计算伤害。
- `VehicleRuntime` 的 GROUND 分支改走 `GroundMoveResolver`；AIR 路径保持原样；伤害/冷却/音效/粒子提取为 `applyImpactDamage`。
- 新增 `GroundStepDriveSimulationTest` 满速用例：28 m/s / 21 m/s / 36 m/s、0° 与 30° 斜角、单排与多排半砖、0→0.5→1.0→1.5→2.0 与 0→1.0→2.0 连续阶梯、2.0 墙与 RACE 0.5 半砖。
- 扩展 `GroundImpactRulesTest`：可跨越台阶 0 伤害、真实 28/21 m/s 墙击仍伤害。

### 验证
`GroundStepDriveSimulationTest` 18 项全通过；满速越障用例 `damageTicks=0`、`minForwardMps > 27/20`，连续阶梯 `maxY >= 1.99`；2.0 墙与 RACE 半砖用例 `blockedTicks>0 && damageTicks>0`。

## 3. 尾灯/刹车灯/倒车灯偏移（问题 3）

### 现象
两款野马的尾灯/刹车灯/倒车灯仍偏离尾灯组；吉普倒车灯悬在后车斗门板上。

### 根因
- 野马旧锚点 `(+/-0.919, 0.672, -2.46)` 对应车尾的**后备箱锁/饰件小方块**（真实几何中心 `(+/-0.919, 0.672, -2.439)`），不是造型尾灯；经典 Mustang 三条尾灯组的立方体中心是 `x=+/-0.625/0.750/0.875, y=0.875, z=-2.344`（赛道版 `y=0.812, z=-2.365`）。
- 吉普倒车灯旧锚点 `(+/-0.20, 0.531, -1.13)` 位于后门板中线附近；`jeep-taillights` 的真实下层（白色倒车）灯中心是 `(+/-0.389, 0.570, -1.142)`，上层红色刹车灯是 `(+/-0.389, 0.692, -1.142)`。
- `inspect_ground_lamps.py` 只支持 `from/to` + 4 点 UV，无法解析吉普的 Bedrock 5.0 `vertices`/逐顶点 UV 模型，导致扫描缺项。

### 修复
- 扩展 `tools/inspect_ground_lamps.py`：支持 `vertices`（mesh）与逐顶点 UV，兼容 `uv` 为 `null` 的隐藏面。
- `tools/rebuild_ground_packs.py` 更新三包锚点：
  - 街道野马：tail/brake `(+/-0.75, 0.875, -2.344)`，reverse `(+/-0.50, 0.875, -2.375)`；
  - 赛道野马：tail/brake `(+/-0.75, 0.812, -2.365)`，reverse `(+/-0.50, 0.812, -2.396)`；
  - 吉普：tail/brake `(+/-0.389, 0.692, -1.142)`，reverse `(+/-0.389, 0.570, -1.142)`（刹车灯正下方 0.122 格，同一 x/z，远离中门板）。
- `GroundPackLampAndSteeringTest` 更新期望世界坐标，并新增吉普倒车灯断言（|x| 与刹车灯一致、z 一致、下沉 0.09–0.13、|x| > 0.30）。

### 验证
`GroundPackLampAndSteeringTest` 全部通过：骨骼矩阵还原世界坐标与扫描灯面误差 < 0.05 格；吉普倒车灯 |x|=0.389，与刹车灯同 z，下沉 0.122 格。

## 4. 轮胎接地与前铲净空（问题 4）

### 数据（模型空间，`tools/prepare_ground_bbmodel.py` 几何扫描）

| 模型 | 轮胎最低点 | 车身/前铲最低点 | scale | origin_offset.y | 渲染轮胎底 | 渲染前铲/车身底 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 福特野马 65 | 0.0000 | mustang2 0.2241 | 1.06 | -0.02 | **-0.020 格（-20 mm）** | **+0.2175 格（217.5 mm）** |
| 福特野马 65 赛道版 | 0.0000 | front_fender 0.0843 | 1.06 | -0.02 | **-0.020 格（-20 mm）** | **+0.0694 格（69.4 mm）** |
| 侏罗纪公园吉普 | 0.0000 | jeep-body 0.1562 | 1.95 | -0.02 | **-0.020 格（-20 mm）** | **+0.2846 格（284.6 mm）** |

### 根因
赛道版建模前铲 `front_fender` 仅比轮胎高 0.0159 格；`scale 1.06` 后 0.0169 格，叠加 `origin_offset.y = -0.02` 后为 **-0.003 格（插地 3 mm）**。

### 修复
- 重建流程对赛道版 `front_fender` 的 6 个元素整体上移 0.07 模型格（`lift_bone_elements`），前铲最低点升至 0.0843。
- `ProxyModelRenderer.renderedModelBottomY(modelMinY, originY, scale) = originY + scale * modelMinY` 固化渲染公式；`ProxyRenderOffsetTest` 断言三车轮胎底 = -0.02 格、所有车身/前铲底 > +0.05 格。
- 已核实 MC 26.2 `EntityRenderDispatcher.submit` 的偏移来自 `EntityRenderer.getRenderOffset(state)`；字节码显示基类实现为 `state.passengerOffset != null ? state.passengerOffset : Vec3.ZERO`。`ProxyModelRenderer` 继承基类且未覆写该偏移，`clearPassengerRenderOffset` 清空后偏移恒为 `Vec3.ZERO`，`BBModelRenderer.renderWorldModel` 也无额外平移，因此 `origin + scale * model` 即最终渲染高度。

## 5. 只读源模型校验

`C:/Users/Aliot/Downloads/车辆模型/` 原文件未被写入（mtime 仍为 2026-12-14 22:48）：

| 文件 | SHA-256 |
| :--- | :--- |
| ford-mustang-65-69-modified.bbmodel | `97f6db7b330527c5835ef7372de7ccb9f08c92e44871b5fbaec57ab8cce37ffa` |
| ford-mustang-65-69.bbmodel | `628724f9fae9e3aec9667f61c636dc1f70edef72ea722def3b60b04d7741556a` |
| jurassic-park-jeep.bbmodel | `6231cfe22ef756fca425938dc658002e57393762db9ade13b81016678241390d` |

## 6. 验收命令

```text
./gradlew clean test compileJava compileClientJava
./gradlew build
python tools/docs_check.py
```

版本：`26.45.91+26.2`。JAR 不内置任何第三方模型/音频；三包只存在于 `载具包/` 与运行目录。