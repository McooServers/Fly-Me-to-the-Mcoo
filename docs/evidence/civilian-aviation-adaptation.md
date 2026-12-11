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