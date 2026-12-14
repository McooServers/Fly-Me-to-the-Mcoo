# P6-3 地面载具包端到端验证（26.45.88+26.2）

> 日期：2026-12-15。范围：三款本地 GROUND 载具包、`examples/vehicle.example.jsonc`、`schema/vehicle.schema.json`、真实包端到端测试与构建门禁。
> 边界：`载具包/*.zip` 仅为本机用户资产（`.gitignore` 第 18 行 `/载具包/` 排除），不进入 Git，也不进入任何 Mod JAR；源模型目录 `C:\Users\Aliot\Downloads\车辆模型\` 全程只读。

## 1. 交付物

| 产物 | 位置 | 说明 |
| :--- | :--- | :--- |
| 福特野马 65（STREET） | `载具包/福特野马65.zip` | 41 200 B，9 条目；`ford_mustang_65:mustang_65` |
| 福特野马 65 改装（RACE） | `载具包/福特野马65改装.zip` | 45 495 B，10 条目；`ford_mustang_65_race:mustang_65_race` |
| 侏罗纪公园吉普（OFFROAD） | `载具包/侏罗纪公园吉普.zip` | 89 966 B，9 条目；`jurassic_park_jeep:jurassic_park_jeep` |
| 地面载具完整示例 | `examples/vehicle.example.jsonc` | JSONC；含三剖面、键位、车灯、朝向修正与动画说明 |
| 定义 JSON Schema | `schema/vehicle.schema.json` | Draft 2020-12；AIR/GROUND 核心字段与取值域 |
| 端到端测试 | `flymetothemcoo-adapter-262/src/test/java/.../GroundPacksEndToEndValidationTest.java` | 3 个测试：真实包加载、模型/灯光一致性、自包含合成包 |

三个 ZIP 均复制到 `flymetothemcoo-adapter-262/run/config/flymetothemcoo/packs/`，可直接 `runClient` 试驾；服务端测试包目录不存在时仅影响试驾便利性，不影响包本身。

## 2. 三包参数总表

| 参数 | 福特野马 65 | 福特野马 65 改装 | 侏罗纪公园吉普 |
| :--- | :--- | :--- | :--- |
| `ground.profile` | `STREET` | `RACE` | `OFFROAD` |
| `step_height` | 0.5 | 0.0 | 1.0 |
| 极速（m/s） | 28（模板默认） | 36（显式） | 21（显式） |
| 手刹漂移 | 模板默认 | `drift_grip=0.34`, `drift_yaw_gain=1.45` | 模板默认 |
| 油箱 / 每单位燃料里程 | 500 / 70 | 260 / 45 | 900 / 80 |
| `model.scale` | 0.90 | 0.90 | 1.50 |
| 缩放后模型尺寸（宽×高×长） | 2.146 × 1.575 × 4.650 | 2.143 × 1.519 × 4.988 | 1.734 × 1.876 × 3.656 |
| `hitbox`（宽×高） | 2.14 × 1.58 | 2.14 × 1.52 | 1.73 × 1.88 |
| `wheelbase` / `track_width` / `wheel_radius` | 2.588 / 1.367 / 0.408 | 2.588 / 1.356 / 0.408 | 2.344 / 0.797 / 0.375 |
| 驾驶员座位（x,y,z） | 0.45 / -0.10 / -0.11 | 0.45 / -0.16 / -0.13 | 0.375 / -0.03 / -0.375 |
| 第三人称（距离 / y 偏移） | 5.8 / 1.0 | 6.0 / 0.9 | 6.5 / 1.2 |
| 灯光文件 | `lights/mustang_65.json` | `lights/mustang_65_race.json` | `lights/jp_jeep.json` |
| 模型统计（elements/faces/bones/textures） | 197 / 1182 / 18 / 2 | 212 / 1272 / 23 / 3 | 44 / 1254 / 24 / 2 |

三包均为 `schema_version: 4`、`pack_format: 1`、`type: GROUND`、`flight_profile: GROUND_BASIC`、矿车代理、单车位、owner-only，并具备完整的 `research`/`craft`/`repair`/`fuel_system`/`limits` 与 `mouse_flight.enabled_by_default=false`。

### 2.1 轮位（世界坐标，已按缩放对齐，顺序 FL/FR/RL/RR）

| 包 | FL | FR | RL | RR |
| :--- | :--- | :--- | :--- | :--- |
| 野马 | -0.684, 0.408, 1.434 | 0.684, 0.408, 1.434 | -0.684, 0.408, -1.153 | 0.684, 0.408, -1.153 |
| 野马改装 | -0.678, 0.408, 1.415 | 0.678, 0.408, 1.415 | -0.678, 0.408, -1.172 | 0.678, 0.408, -1.172 |
| 吉普 | -0.398, 0.375, 1.172 | 0.398, 0.375, 1.172 | -0.398, 0.375, -1.172 | 0.398, 0.375, -1.172 |

模型作者的 `left_*` 骨骼在 `--rotate-y-180` 烘焙后位于平台 `+X` 侧；`tools/prepare_ground_bbmodel.py` 的 `wheel_side` 已改为以几何 X 符号判定左右（名称仅作零坐标兜底），因此上表符合平台「局部 +X 为右侧、FL/FR/RL/RR」约定。

### 2.2 座位与相机

座位由座垫表面反推：MC 骑乘玩家臀部相对乘客位置约 +0.5 格，故 `seatY = 座垫表面世界高度 − 0.5`。

| 包 | 座垫表面（缩放后） | `seatY` 计算 | 方向盘（缩放后） | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| 野马 | 0.438 × 0.9 = 0.394 | 0.394 − 0.5 = -0.106 → -0.10 | (0.454, 0.889, 0.423) | 与 `left_chair2`/`wheel5` 同处 `+X` 侧，左舵 |
| 野马改装 | 0.375 × 0.9 = 0.338 | 0.338 − 0.5 = -0.162 → -0.16 | (0.454, 0.833, 0.404) | 与 `left_chair`/`wheel9` 同处 `+X` 侧，左舵 |
| 吉普 | 0.312 × 1.5 = 0.468 | 0.468 − 0.5 = -0.032 → -0.03 | (0.375, 0.834, 0.047) | 与 `jeep-steeringwheel` 同处 `+X` 侧，左舵 |

第一人称相机偏移为 `z=0.10`（吉普 0.12），使眼位略向挡风玻璃前移；`eye_height` 分别 1.40/1.34/1.70，均不超过对应 `hitbox.height`。

## 3. 模型清洗与灯光锚点

### 3.1 模型清洗

| 包 | 源文件（只读） | 清洗动作 | 保留 |
| :--- | :--- | :--- | :--- |
| 野马 | `ford-mustang-65-69.bbmodel` | 删除 `racer2` 及其四肢/贴图 `racer_green.png`，删除空组 `spoiler_b`，导出 `mustang.png`/`wheel2.png`，烘焙车头 `+Z`，轮底 `y=0` | 车身、双圆前灯、尾灯条、座椅、方向盘、车门/引擎盖/后备箱 |
| 野马改装 | `ford-mustang-65-69-modified.bbmodel` | 删除 `racer` 与 `driver.png`，清理空组，导出 3 张 PNG，烘焙车头 `+Z` | 前铲、侧裙、扩散器、尾翼、宽体轮眉、前灯、尾灯条 |
| 吉普 | `jurassic-park-jeep.bbmodel` | 删除 `shadow` 面与纹理，导出 `wrangler.png`/`wranglerpt2.png`，烘焙车头 `+Z`，轮底 `y=0` | `jeep-body`、`jeep-front` 圆灯、`jeep-taillights`、座椅、方向盘、车门 |

三份源模型在每次处理前后由脚本各计算一次 SHA-256，`input_unchanged=true`；当前值与 `report.json` 的 `input_sha256` 一致：

| 源模型 | SHA-256 |
| :--- | :--- |
| `ford-mustang-65-69.bbmodel` | `628724f9fae9e3aec9667f61c636dc1f70edef72ea722def3b60b04d7741556a` |
| `ford-mustang-65-69-modified.bbmodel` | `97f6db7b330527c5835ef7372de7ccb9f08c92e44871b5fbaec57ab8cce37ffa` |
| `jurassic-park-jeep.bbmodel` | `6231cfe22ef756fca425938dc658002e57393762db9ade13b81016678241390d` |

### 3.2 灯光锚点公式（与 `VehicleLightRenderer` 源码一致）

`ProxyModelRenderer` 的顺序是 `translate(origin) → yaw → scale(model.scale) → BBModelRenderer`；`BBModelRenderer.renderObject` 对每个骨骼执行 `translate(bone.origin) → animation → rotation`，随后调用 `hook.onBone(...)`。因此：

- `blendableComponents[].pos` 是**骨骼局部、未乘 `model.scale` 的模型方块坐标**；世界位置 = `boneWorldOrigin + pos`（当前三个模型的目标骨骼 rotation=0）。
- 若同时提供 `center`，渲染器使用 `pos − center`；本批包不写 `center`，直接使用骨骼局部坐标。
- `objectName` 必须命中骨骼名；三包灯光均挂在真实骨骼上，测试逐个断言 `BBModel.objectsByName` 存在。

| 包 | 灯光 | 骨骼（世界原点） | `pos`（骨骼局部，未缩放） |
| :--- | :--- | :--- | :--- |
| 野马 | 前大灯 ×4（双圆灯） | `mustang2` (0, 0.2812, -0.75) | ±0.92, y=0.2188/0.6588, z=3.30 |
| 野马 | 尾灯 ×4 | `mustang2` | x=±0.55/±0.85, y=0.5938, z=-1.65 |
| 野马 | 刹车灯 ×4 / 倒车 ×2 | `mustang2` | 同尾灯 / x=±0.28, y=0.5588, z=-1.65 |
| 野马改装 | 前大灯 ×2 | `mustang` (0, 0.2188, -0.7711) | x=±0.92, y=0.6562, z=3.28 |
| 野马改装 | 尾灯/刹车 ×4 / 倒车 ×2 | `mustang` | x=±0.55/±0.85, y=0.5962, z=-1.62 / x=±0.28, y=0.5612, z=-1.62 |
| 吉普 | 前大灯 ×2 | `jeep-body` (0, 0.2188, -0.0938) | x=±0.44, y=0.1112, z=1.2488 |
| 吉普 | 尾灯/刹车 ×2 | `jeep-taillights` (0.3375, 0.5844, -1.1563) | (-0.7275/0.0525), y=0.0256, z=0.0263 |
| 吉普 | 倒车 ×2 | `jeep-body` | x=±0.20, y=0.3112, z=-1.0162 |

灯光条件：前大灯与尾灯使用 `headlight`；刹车灯 `independent=true` + `brake_light`；倒车灯 `independent=true` + `reverse_light`。只有吉普的独立 `jeep-taillights` 骨骼使用 `emissive=true`；野马/野马改装的尾灯挂在整车 `mustang*` 骨骼上，刻意关闭 `emissive`，避免把整车面点亮成灯色。

## 4. 验证结果

### 4.1 真实包端到端测试

`./gradlew clean test compileJava compileClientJava` 通过；`GroundPacksEndToEndValidationTest` 结果为 `tests=3, skipped=0, failures=0, errors=0`。

- `PackZipLoader.loadZip` 对三个真实 ZIP 均返回成功，日志为 `pack.load ... type=GROUND pack_format=1 entries=9/10 assets=6/7`。
- `DefinitionLoader` 断言 `type=GROUND`、`profile=STREET/RACE/OFFROAD`、`step_height=0.5/0.0/1.0`，油箱严格满足 `RACE 260 < STREET 500 < OFFROAD 900`，并校验 `blocks_per_fuel` 与 CC-BY-4.0 作者/许可。
- `PackModelValidator.validate` 对三份 `.bbmodel` 返回空警告；`BBModel` 完整解析（含 Blockbench 5.0 `groups[]`）无异常。
- 断言模型/纹理不含 `racer`/`driver`/`shadow` 残留，`ground_drive` 动画存在，动画表达式引用的 `variable.*` 全部属于 20 个地面变量或 12 个动态执行器变量。
- `LightDefinition.parse` 解析三份灯光；断言包含 `headlight`/`brake_light`/`reverse_light`，所有 `objectName` 在解析后的 `BBModel` 骨骼/面容器中真实存在，所有组件坐标在合法范围。
- 所有外置 PNG 通过 `PackSecurity.validatePngHeader`（≤2048）：野马 256² + 64²；野马改装 64² + 128² + 256²；吉普 256² + 128²。
- 自包含合成包测试不依赖本地 ZIP，覆盖 `PackZipLoader` + `DefinitionLoader` + `GroundPhysicsConfig` + `LightDefinition` + `BBModel`，在无本地包环境也会运行。

### 4.2 构建与安全门禁

| 检查 | 结果 |
| :--- | :--- |
| `./gradlew clean test compileJava compileClientJava` | BUILD SUCCESSFUL |
| `./gradlew build` | BUILD SUCCESSFUL（含 `verifyApiJar OK`） |
| `python tools/docs_check.py` | `docsCheck OK (version=26.45.88+26.2, active_docs=6)` |
| Mod JAR 审计 | `flymetothemcoo-26.45.88+26.2-standalone.jar` 与 adapter/core/mod JAR 内无 `.bbmodel`、无 `mustang/wrangler/jeep/ford` 纹理；仅平台自有 `wing_wake.png` 与 HiOre GUI 图标 PNG |
| `git status` | 三个 ZIP 被 `.gitignore` 的 `/载具包/` 忽略；未执行 commit/push |
| 源模型 | 三份 SHA-256 与处理报告一致，`input_unchanged=true` |

### 4.3 铁律审计

- **零 registry 污染**：三包只引用原版 `minecraft:minecart` 代理，不注册实体/物品/粒子。
- **服务端权威**：所有包字段仅描述物理/相机/经济；无客户端可写状态。
- **平台零内置模型**：三个 `.zip` 仅在 `载具包/` 与本地 `run` 目录；JAR 审计确认无第三方车辆模型。
- **许可**：manifest 与定义声明 `license: CC-BY-4.0`；包内 `CREDITS.txt` 记录源文件名并明确要求公开发布前补全原作者/来源链接。该占位是当前唯一未闭环的发布前置项。

## 5. 踩坑与非平凡技术细节

### 5.1 Jeep 网格缺失 UV 导致 BBModel 整体加载失败

- **现象**：`GroundPacksEndToEndValidationTest` 解析侏罗纪公园吉普 `.bbmodel` 时抛 `UnsupportedOperationException: JsonNull`，堆栈指向 `BBMesh.getArrayMap → JsonElement.getAsFloat`；若在客户端发生，整个吉普模型会加载失败。
- **根因**：该社区模型有 4 个网格面（`Jgum`、`Asn1`、`0YJM`、`Hymj`）的 `uv` 为 `[null, null]`。`BBMesh.getArrayMap` 假定每个 UV 都是数字，直接 `getAsFloat()` 对 `JsonNull` 抛异常；该异常向上冒泡并使 `new BBModel(...)` 失败。
- **修复**：`BBMesh.getArrayMap` 现在拒绝非数组/非对象容器，并跳过含非数字元素的 UV 项，返回空映射；`addFace` 既有的缺失 UV 守卫会丢弃该面，因此不会把无效面渲染成纹理左上角色块。其余 1250 个合法面保持不变。
- **验证**：真实包测试重新解析吉普模型无异常；`PackModelValidator` 仍报告 1254 个面；灯光对象名在 `BBModel.objectsByName` 中全部命中；全量 `clean test` 与 `build` 通过。

### 5.2 180° 车头烘焙后左右轮名与平台坐标镜像

- **现象**：脚本最初按骨骼名中的 `left/right` 输出 `wheel_positions`，导致 `left_front_wheel2` 落在平台 `+X`（右侧）；这与 `GroundPhysicsConfig` 的 FL/FR/+X 约定相反，会让四轮采样与座垫/方向盘侧别在语义上不一致。
- **根因**：`--rotate-y-180` 同时镜像几何与作者标签；模型的历史 `left_*` 名称不再等于平台右侧约定，只有几何 X 符号可靠。
- **修复**：`tools/prepare_ground_bbmodel.py` 的 `wheel_side` 改为「几何 X < 0 → left，X > 0 → right，X≈0 才回退名称」，并新增 `report.json` 的 `bone_origins`（世界原点、像素原点、父骨骼、旋转），用于灯光/座位锚点复核。
- **验证**：三包 `wheel_positions` 的 FL/FR 与平台约定一致；灯光 `pos = worldLamp − boneOrigin` 与报告中的世界原点逐项吻合；真实包测试通过。