# Civilian Aviation 26.2 适配与私有载具包验证（Wave 4 收口）

> 日期：2026-12-11
> 范围：把 5 款 Civilian Aviation（CA）26.2 机型制作成 Fly Me to the Mcoo 的本地私有载具包，并用真实专用服完成 7 包（5 个 CA 包 + 既有 `biplane.zip`、`sky_hopper.zip`）加载验证；Wave 4 修复 animator 名称回退、`BBMesh` 三角面与 `physics.engine_reaction_speed` 误报，并重新构建 `26.30.48+26.2` 发布 jar。
> 许可边界：CA 资产为 `All-Rights-Reserved`，全部包只写入 `.research/live-test-server/config/flymetothemcoo/packs/`（该目录被 `.gitignore` 的 `.research/` 规则忽略）；本文件只记录技术指标与日志，不包含任何模型、纹理或音频内容。

## 1. 构建产物

| 项目 | 值 |
| --- | --- |
| 构建命令 | `./gradlew :flymetothemcoo-adapter-262:clean :flymetothemcoo-adapter-262:standaloneJar` |
| 产物 | `flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.30.48+26.2-standalone.jar` |
| 体积 | 1,473,367 字节 |
| SHA-256 | `6903a039f3408c59f64b19a209c642935f01be5781f67eb5824764df23908f5e` |
| 测试服 jar | `.research/live-test-server/mods/flymetothemcoo-26.30.48+26.2.jar`（同哈希） |
| 旧 jar 备份 | `.research/live-test-server/mods-backup/flymetothemcoo-26.27.46+26.2.jar.bak`（1,343,064 字节，SHA-256 `23a7b21723c2e25f0a4a4545fb61e80e4c863356d8fa5f372dee4ee69c53b851`；测试服 `mods/` 中的旧 jar 已删除） |

## 2. 五款私有载具包清单

打包脚本：`.research/civilian-aviation/build_packs.py`（可复现；修改经济/物理数值后重跑即可）。

| 包 | 定义 ID | zip 体积 | 条目 | 面数 | 骨骼 | 灯光条目 | 音效资产 | 包内 SHA-256 去重节省 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `eclipse_silver.zip` | `ca_eclipse:eclipse_silver` | 1,352,498 B | 29 | 1,518 | 17 | 22 | 22 | 0 B |
| `ranger_blackstripe.zip` | `ca_ranger:ranger_blackstripe` | 1,031,788 B | 18 | 2,065 | 12 | 18 | 11 | 0 B |
| `vulcanair_blackyellow.zip` | `ca_vulcanair:vulcanair_blackyellow` | 1,272,258 B | 29 | 2,491 | 14 | 23 | 22 | 5,121 B |
| `comanche_blackredstripe.zip` | `ca_comanche:comanche_blackredstripe` | 1,241,014 B | 29 | 2,155 | 20 | 24 | 22 | 5,121 B |
| `skyhawk_blackred.zip` | `ca_skyhawk:skyhawk_blackred` | 1,220,404 B | 29 | 1,794 | 12 | 13 | 22 | 5,121 B |

- 5 款均为 `pack_format=1`、`license=All-Rights-Reserved`、`author=Mr.Mulle / VellEagle (Adapted for Fly Me to the Mcoo)`、`vehicle_type=AIR`、`entry=vehicle.jsonc`。
- 模型统一放在 `models/<CA 原始 ID>.bbmodel`；纹理由 `assets/civilian_aviation/textures/entity/<CA 原始 ID>.png` 复制为 `textures/<CA 原始 ID>.png`；模型 `textures[*].source` 的 base64 已全部剥离，仅保留 `uuid` / `id` / `name` / `width` / `height` / `uv_width` / `uv_height` 等元数据。
- 灯光文件为 `lights/e500.json`、`lights/bell206.json`、`lights/vulcanair.json`、`lights/comanche.json`、`lights/skyhawk.json`，根格式为 `{"source": ..., "lights": [...]}`，通过 `LightDefinition` 校验（条目数 13–24，均低于上限 64）。
- 门/起落架/模糊盘/半透明部件均逐骨骼核对：Eclipse 左门 `door_l`；Ranger `door_l` / `door_r` / `sidedoor_l` / `sidedoor_r`；Vulcanair `door_l` / `door_r`；Comanche `door_r`；Skyhawk `door_l` / `door_r`。门关闭/打开碰撞箱取 CA 字节码常量，`half=[0.25,0.25,0.25]`。
- 螺旋桨模糊盘：Ranger `propeller_main→blur_propeller_main`、`propeller_tail→blur_propeller_rear`；Vulcanair/Comanche `LPropeller/RPropeller→blur_LPropeller/blur_RPropeller`（Comanche 两个桨组 `LPropeller2/RPropeller2` 共享同一对模糊盘）；Skyhawk `propeller_main→blur_propeller_main`；Eclipse 无螺旋桨。
- 翼尖尾迹取 CA `getTrailPositions()` 前三个坐标：Eclipse ±6.041 / 0.52 / -0.509；Vulcanair ±6.61 / 2.3 / -1.92；Comanche ±8.015 / 0.642 / -2.356；Skyhawk ±6.818 / 2.48 / -0.07；Ranger 直升机不设尾迹。
- 声音预算：单文件最大 `enginepw610f_stopping.ogg` = 164,097 B（< 1 MiB）；单包音效总量 < 1.8 MiB（< 8 MiB）；条目 29（< 128）。

## 3. 专用服真实加载（7 包）

启动方式：`.research/live-test-server` 下 `java @server.argfile net.fabricmc.loader.impl.launch.knot.KnotServer nogui`，等待 `Done (...)` 后通过控制台发送 `stop` 优雅关闭。

关键日志（完整输出保留在 `.research/live-test-server/run-once-wave4.out`）：

```text
[19:05:34] [main/INFO]: event=pack.load archive=biplane.zip id=example_biplane:biplane type=AIR pack_format=1 entries=7 assets=4
[19:05:34] [main/INFO]: event=pack.loaded pack=biplane.zip id=example_biplane:biplane type=AIR assets=4
[19:05:34] [main/INFO]: event=pack.load archive=comanche_blackredstripe.zip id=ca_comanche:comanche_blackredstripe type=AIR pack_format=1 entries=29 assets=27
[19:05:34] [main/INFO]: event=pack.loaded pack=comanche_blackredstripe.zip id=ca_comanche:comanche_blackredstripe type=AIR assets=27
[19:05:34] [main/INFO]: event=pack.load archive=eclipse_silver.zip id=ca_eclipse:eclipse_silver type=AIR pack_format=1 entries=29 assets=27
[19:05:34] [main/INFO]: event=pack.loaded pack=eclipse_silver.zip id=ca_eclipse:eclipse_silver type=AIR assets=27
[19:05:34] [main/INFO]: event=pack.load archive=ranger_blackstripe.zip id=ca_ranger:ranger_blackstripe type=AIR pack_format=1 entries=18 assets=16
[19:05:34] [main/INFO]: event=pack.loaded pack=ranger_blackstripe.zip id=ca_ranger:ranger_blackstripe type=AIR assets=16
[19:05:34] [main/INFO]: event=pack.load archive=sky_hopper.zip id=example:sky_hopper type=AIR pack_format=1 entries=7 assets=4
[19:05:34] [main/INFO]: event=pack.loaded pack=sky_hopper.zip id=example:sky_hopper type=AIR assets=4
[19:05:34] [main/INFO]: event=pack.load archive=skyhawk_blackred.zip id=ca_skyhawk:skyhawk_blackred type=AIR pack_format=1 entries=29 assets=27
[19:05:34] [main/INFO]: event=pack.loaded pack=skyhawk_blackred.zip id=ca_skyhawk:skyhawk_blackred type=AIR assets=27
[19:05:34] [main/INFO]: event=pack.load archive=vulcanair_blackyellow.zip id=ca_vulcanair:vulcanair_blackyellow type=AIR pack_format=1 entries=29 assets=27
[19:05:34] [main/INFO]: event=pack.loaded pack=vulcanair_blackyellow.zip id=ca_vulcanair:vulcanair_blackyellow type=AIR assets=27
[19:05:34] [main/INFO]: Vehicle definitions reloaded: 7 definition(s), 85 pack asset(s), 0 removed, 0 error(s), version 1796987134551
[19:05:36] [Server thread/INFO]: Done (0.301s)! For help, type "help"
[19:05:37] [Server thread/INFO]: Thread RCON Listener stopped
```

结论：7 个包全部 `pack.loaded`，0 个 `pack.reject`，0 个 `ERROR` / `Exception` / 隔离告警；`deprecated_field` 计数为 **0**（旧版 5 条 `field=physics` 误报已消除）。每包定义解析后资产数：`biplane 4`、`sky_hopper 4`、`eclipse 27`、`ranger 16`、`vulcanair 27`、`comanche 27`、`skyhawk 27`；全局去重后 85 个资产。进程以 `stop` 优雅退出，返回码 0，未留下 KnotServer 进程或 world 锁。

### 3.1 Wave 4 三项修复验证

**修复 1：animator UUID 漂移时的名称回退**

`BBAnimation` 现在同时维护 UUID 索引与 `animator.name` 索引；`BBModelRenderer` 按“UUID 精确命中优先，未命中回退名称”解析，门/起落架/舱盖/螺旋桨不再因 BlockBench 重建对象而静默失效。5 款 CA 模型统计：

| 模型 | animator 总数 | UUID 命中 | name 回退命中 | 无对应对象 | 关键修复命中 |
| :--- | ---: | ---: | ---: | ---: | :--- |
| Eclipse (`e500_silver`) | 28 | 16 | 3 | 9 | `LGearHatch` / `RGearHatch` / `FGearLHatch` |
| Ranger (`bell206_blackstripe`) | 11 | 11 | 0 | 0 | 全部 UUID 命中（含门/旋翼/模糊盘） |
| Vulcanair | 16 | 13 | 0 | 3 | 门/桨/操纵面 UUID 命中 |
| Comanche | 24 | 19 | 1 | 4 | `door_r` 名称回退 + 起落架/舱盖/桨 UUID |
| Skyhawk | 12 | 10 | 0 | 2 | 门/桨/操纵面 UUID 命中 |
| **合计** | **91** | **69** | **4** | **18** | — |

- 18 个“无对应对象”均为模型作者遗留的旧动画器（如 `stick`/`gear`/`propeller` 旧名，outliner 中已不存在同名骨骼），没有可驱动的渲染对象；不影响现存骨骼。
- 单测 `BBAnimationAnimatorFallbackTest`：3 个用例覆盖“stale UUID + name 命中”“UUID 优先于 name”“mesh 元素名称回退”。

**修复 2：`BBMesh` 三角面 / 多边形**

3 顶点面按 MC `QUADS` 格式输出退化四边形 `(v0,v1,v2,v2)`；>4 顶点面按扇形三角化（每个三角形同样退化为 quad），法线与 UV 顺序保持原顶点顺序。5 款模型统计：

| 模型 | 总面数 | 三角面 | 四边形 | >4 多边形 |
| :--- | ---: | ---: | ---: | ---: |
| Eclipse | 1,518 | 0 | 1,518 | 0 |
| Ranger | 2,065 | 40 | 2,025 | 0 |
| Vulcanair | 2,491 | 16 | 2,475 | 0 |
| Comanche | 2,155 | 30 | 2,125 | 0 |
| Skyhawk | 1,794 | 40 | 1,754 | 0 |
| **合计** | **10,023** | **126** | **9,897** | **0** |

- 修复前 126 个三角面全部被跳过（模型破洞）；修复后全部生成有效退化 quad。最大单模型 2,491 面 < 新上限 3,000。
- 单测 `BBMeshTriangleFaceTest`：3 个用例覆盖三角面退化 quad/法线/UV、原 quad 顺序不变、五边形扇形三角化。

**修复 3：`physics.engine_reaction_speed` 误报**

`DefinitionLoader` 仅在 `physics` 仍含旧版物理键（如 `engineSpeed`/`rollFactor`）时输出 `deprecated_field field=physics`；仅含 `engine_reaction_speed` 的 v4 形态不再告警。专用服 7 包加载 `deprecated_field` 计数 **0**；单测 `DefinitionLoaderPhysicsWarningTest`：4 个用例覆盖现代 physics 无告警、旧版有告警、properties+现代 physics 无“properties wins”、properties+旧版仍告警。

## 4. 全服 SHA-256 资产去重

统计口径：仅计入 `PackZipLoader` 生成的包资产（`.bbmodel` / `.png` / `lang/*.json` / `lights/*.json` / `sounds/**/*.ogg`），不含 `manifest.json` 与 `vehicle.jsonc`。

| 指标 | 数值 |
| --- | ---: |
| 去重前资产条目（7 包合计） | 132 |
| 去重前资产字节 | 8,176,785 B |
| 去重后唯一 SHA-256 资产 | 85 |
| 去重后资产字节 | 5,979,018 B |
| 全服去重节省 | 2,197,767 B（26.88%） |

按加载顺序计算的各包全局增量节省：

| 包 | 资产条目 | 资产字节 | 全局增量节省 |
| --- | ---: | ---: | ---: |
| `biplane.zip` | 4 | 50,888 B | 0 B |
| `sky_hopper.zip` | 4 | 108,379 B | 0 B |
| `eclipse_silver.zip` | 27 | 1,636,568 B | 0 B |
| `ranger_blackstripe.zip` | 16 | 1,401,015 B | 0 B |
| `vulcanair_blackyellow.zip` | 27 | 1,752,421 B | 21,849 B |
| `comanche_blackredstripe.zip` | 27 | 1,668,346 B | 1,087,959 B |
| `skyhawk_blackred.zip` | 27 | 1,559,168 B | 1,087,959 B |

### Lycoming O-360 共享音效去重

- 3 款 Lycoming 机型（Vulcanair / Comanche / Skyhawk）携带完全相同的 20 个引擎 `.ogg` 文件（800/1600/2000/2500 四档 × 外/内/远/更远，加 starting/stopping/sputter/cranking）。
- 其中 `starting` 与 `stopping` 字节完全相同，因此 20 个文件对应 19 个唯一 SHA-256 blob；跨包仅传输一次。
- Comanche 与 Skyhawk 各自复用 Vulcanair 已出现的 19 个引擎 blob + 2 个 `doorplane` 门音效，各节省 1,087,959 B；两款合计节省 2,175,918 B。
- Vulcanair 自身因 `starting`/`stopping` 同字节，包内再节省 5,121 B；Eclipse 与 3 款 Lycoming 共享 `doorplaneopen/close`，在 Vulcanair 首次复用 Eclipse 门音效时贡献 21,849 B 增量节省。
- 服务端日志的 `85 pack asset(s)` 与离线统计的 85 个唯一资产完全一致，证明全局 SHA-256 去重真实生效。

## 5. 门禁与仓库隔离

- `./gradlew :flymetothemcoo-core:test :flymetothemcoo-adapter-262:test :flymetothemcoo-adapter-262:compileClientJava :flymetothemcoo-adapter-262:verifyReleaseJar docsCheck`：BUILD SUCCESSFUL；core 31 个测试类 129 个用例、adapter 27 个测试类 143 个用例，`failures=0`、`errors=0`。
- `verifyReleaseJar OK: flymetothemcoo-26.30.48+26.2-standalone.jar (27 required entries, no HiOre/models/retired probes)`；`docsCheck OK (version=26.30.48+26.2, active_docs=7)`。
- `git check-ignore` 确认打包脚本与全部 zip 均被 `.gitignore` 的 `.research/` 规则忽略；`git status --short` 中没有 `.zip` / `.ogg` / `.bbmodel` / `.png` 私有资产，私有资产未进入 Git 跟踪路径。
- 本批次修改了 Java 源码、单测与文档；按任务要求未执行 `git commit` / `git push`。

## 6. 已知观察（Wave 4 收口）

1. **CA 模型动画键与对象 UUID 不一致（已修复）**：`BBAnimation` 增加 `animator.name` 回退索引，`BBModelRenderer` 按 UUID 优先/名称回退解析；5 款模型共 4 个动画器由名称回退救回（Eclipse 3 个舱盖、Comanche `door_r`），其余 69 个 UUID 精确命中；18 个无对应对象的旧动画器不影响现存骨骼。
2. **非 quad mesh 面（已修复）**：5 款模型共 126 个三角面（每机型 0–40 个），修复前被跳过造成破洞；修复后按退化四边形 `(v0,v1,v2,v2)` 渲染，>4 多边形走扇形三角化（本次模型无 >4 面）。
3. **`physics` 兼容字段（已修复）**：`physics.engine_reaction_speed` 现代形态不再产生 `deprecated_field`，专用服 7 包加载 0 条；旧版 `physics` 物理键仍保留迁移告警。
4. **本地测试服 world 锁（环境问题，已确认不再复现）**：Wave 3 首次重启曾被上一轮遗留服务端进程锁定 `world` 目录；Wave 4 运行前确认无 KnotServer 残留，`Done (0.301s)` 后 `stop` 优雅退出，返回码 0，未再出现锁文件。环境中仅剩用户自己的 Minecraft 客户端 `javaw.exe`，与测试服无关。
## 7. Playtest Round 7（2026-12-11，`26.31.54+26.2`）

> 9 项实机反馈修复的代码/单测/构建/专用服加载证据。GUI 布局本轮由几何单测锁定，未重新截图；视觉验收以坐标契约与既有 1600×900 截图基线为准。

### 7.1 构建与测试端替换

| 项目 | 值 |
| --- | --- |
| 构建命令 | `./gradlew :flymetothemcoo-adapter-262:clean :flymetothemcoo-adapter-262:standaloneJar --offline` |
| 产物 | `flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.31.54+26.2-standalone.jar` |
| 体积 | 1,482,203 字节 |
| SHA-256 | `8db841ba0c0ba411836d78c4fdc3e46310a0816afc37db56d77f9738003f2c83` |
| 测试服 jar | `.research/live-test-server/mods/flymetothemcoo-26.31.54+26.2.jar`（同哈希；旧 `26.30.48` 已删除） |
| 测试客户端 jar | `.research/live-test-client/mods/flymetothemcoo-26.31.54+26.2.jar`（同哈希；旧 `26.30.48` 已删除） |

### 7.2 九项修复与验证

1. **12 区块可视距离**：新增 `ProxyRenderDistance`（192 格单一事实源）、`ChunkMapMixin`（仅对带 `flymetothemcoo:proxy` 标签的实体把服务端 `addEntity` 的追踪范围提升到 192）与 `EntityRenderDistanceMixin`（客户端 `shouldRenderAtSqrDistance` 仅对托管代理返回 192 格内可见）。单测：代理 80→192、512 保持 512；非代理 80 不变；191.99/192 可见、192.01 不可见。
2. **鼠标转向细粒度**：`DefinitionLoader` 默认 `camera.mouse_flight.deadzone` 由 `0.05`（9°）降至 `0.005`（0.9°）；新增纯 Java `MouseSteering`，1° 误差输出 `0.05`、20° 满舵、连续线性无台阶；`AirPhysicsSolver` 在 1% 输入下 80 tick 内每 tick 偏航增量 `< 0.5°` 且最大跳变 `< 0.05°`。
3. **地面滑行速度配置化**：新增 `physics.ground_taxi_speed`（m/s，`[0,20]`，缺省回退 `pushSpeed`）；`AirPhysicsSolver` 的 `applyGroundTaxi` 以每 tick 最多 `0.02` 格平滑收敛，稳态不随 `groundFriction` 漂移。单测：3.0/4.5 m/s 配置 60 tick 后为 `3.0±0.1`/`4.5±0.1`；直升机 0.0；未配置旧包仍保留 `pushSpeed` 行为。
4. **长矛防下马**：`javap` 核实 26.2 调用链 `KineticWeapon.damageEntities → LivingEntity.stabAttack(..., dismount) → Entity.isPassenger() → Entity.stopRiding()`；新增 `LivingEntitySpearMixin` 仅把代理骑手的 `isPassenger()` 拦截为 false，伤害/击退不变；纯逻辑单测覆盖玩家代理/普通载具/非玩家组合。
5. **材料单行 10 格与上限**：`PackSecurity.MAX_CRAFT_MATERIALS = MAX_REPAIR_MATERIALS = 10`；`DefinitionLoader` 超过即 `MATERIALS_TOO_MANY`。解锁弹窗 10 槽单行（第 10 槽右缘 291 < 内边界 312；槽底 100 < 解锁按钮顶 107）；维护弹窗增高到 224，修复槽 67–89 < 按钮 95、燃料槽 154–176 < 按钮 182、按钮底 202 ≤ 内容底 204。单测覆盖 10 过/11 拒与全部几何边界。
6. **载具名称去括号/涂装**：5 个 CA 包的 `manifest.name`、`display.name`、`lang/zh_cn.json`、`lang/en_us.json`（含 description）全部去除括号与 Silver/Black/Stripe/涂装等词；`biplane.zip`、`sky_hopper.zip` 复核无括号。
7. **弹窗关闭穿透**：根因是 `VehicleCardWidget.pointerUp` 仅判断 `contains`；HiOre 在 MOUSE_DOWN 时移除顶层弹窗，随后 MOUSE_UP 到达下层卡片就会直接激活。改用 `PressGate`（必须先 `pointerDown` 命中），并在 `VehicleGarageScreen` 用 `ModalInputGuard` 覆盖关闭后 2 tick；解锁/维护/统计/列表全部接管 `OreModal.setOnClose`。单测：无 DOWN 的 UP 激活 0 次、正常点击 1 次、关闭窗口 100/101 阻断、102 恢复。
8. **设置页布局调换**：左列（B）改为“操作 + 模型”，右列（C）为整列 12 键位（6 行 × 2 列）与底部恢复默认按钮；12 键位槽底 244 < 重置按钮顶 262 < 页面底 450；操作末槽底 182 < 模型标题 196。几何单测锁定。
9. **加力真实 2× 与 7 包数值**：`AirPhysicsSolver` 的 `speedMultiplier` 同时作用于推力与 `maxSpeed`；单测 400 tick 稳态 `v_afterburner/v_normal = 2.0 ± 0.1`，加力油耗 ≥2×；7 包数值见 7.3。

### 7.3 7 包最终数值

| 包 | 中文名 | 地面滑行 (m/s) | 加力 speed/fuel | capacity / blocks_per_fuel / 航程 | craft/repair 材料种数 |
| --- | --- | ---: | --- | --- | --- |
| `biplane.zip` | 双翼机 | 3.0 | 2.0 / 2.0 | 100 / 40 / 4,000 格 | 2 / 1 |
| `sky_hopper.zip` | 竹跃机 | 3.0 | 2.0 / 2.0 | 150 / 30 / 4,500 格 | 2 / 1 |
| `eclipse_silver.zip` | 日蚀喷气机 | 4.5 | 2.2 / 2.5 | 500 / 20 / 10,000 格 | 7 / 2 |
| `vulcanair_blackyellow.zip` | 弗尔甘飞机 | 4.5 | 2.0 / 2.0 | 250 / 32 / 8,000 格 | 6 / 1 |
| `comanche_blackredstripe.zip` | 科曼奇飞机 | 4.5 | 2.0 / 2.0 | 240 / 30 / 7,200 格 | 7 / 1 |
| `skyhawk_blackred.zip` | 天鹰飞机 | 4.5 | 2.0 / 2.0 | 200 / 32.5 / 6,500 格 | 6 / 1 |
| `ranger_blackstripe.zip` | 游侠直升机 | 0.0 | 2.0 / 2.0 | 90 / 50 / 4,500 格 | 7 / 1 |

### 7.4 门禁与专用服短跑

- `./gradlew :flymetothemcoo-core:test :flymetothemcoo-adapter-262:test :flymetothemcoo-adapter-262:compileClientJava :flymetothemcoo-adapter-262:verifyReleaseJar docsCheck`：BUILD SUCCESSFUL；core 33 个测试类 139 用例、adapter 30 个测试类 151 用例，`failures=0`、`errors=0`。
- `verifyReleaseJar OK: flymetothemcoo-26.31.54+26.2-standalone.jar (27 required entries, no HiOre/models/retired probes)`；`docsCheck OK (version=26.31.54+26.2, active_docs=7)`。
- 专用服短跑：`Done (0.683s)`，`Vehicle definitions reloaded: 7 definition(s), 85 pack asset(s), 0 removed, 0 error(s)`；日志中 `deprecated_field` / `ERROR` / `Exception` 均为 0；`stop` 优雅退出返回码 0，`jps -l` 无残留 `KnotServer`。
- `git status --short` 未出现 `.zip` / `.ogg` / `.bbmodel` / `.png` 私有资产；按任务要求未执行 `git commit` / `git push`。
