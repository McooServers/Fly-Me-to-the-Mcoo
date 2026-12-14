# P6-0 模型/动画底座与地面模型清洗脚本验证

- 日期：2026-12-15
- 范围：Blockbench 5.0 `groups[]` 解析、`BBModel` 预览包围盒、`model.yaw_offset` / `model.origin_offset`、`animation.name` / `animation.speed` / `loop=once`、`tools/prepare_ground_bbmodel.py`
- 任务：Phase 6 / P6-0

## 1. 自动化测试与构建

| 检查 | 结果 |
| :--- | :--- |
| `./gradlew test` | 通过（仅 JOML `sun.misc.Unsafe` 终端告警） |
| `./gradlew compileJava compileClientJava` | 通过 |
| `./gradlew docsCheck` | `docsCheck OK (version=26.44.88+26.2, active_docs=6)` |
| 新增单测 | `PackModelValidator5Test`、`BBModelFormat5AndBoundsTest`、`BBAnimationLoopTest`、`ProxyModelRenderPayload` 编解码、`DefinitionLoaderTest.modelOrientationAndAnimationOverridesParseAndRejectOutOfRangeValues` 全部通过 |

## 2. 真实模型只读干跑

干跑目录（仓库外）：`C:\Users\Aliot\.gemini\antigravity\brain\b12faf7f-234c-4ee3-a25c-01735e03d3fa\scratch\p6-0-dryrun\`

输入 SHA-256（处理前后逐字节一致）：

| 输入 | SHA-256 |
| :--- | :--- |
| `ford-mustang-65-69.bbmodel` | `628724f9fae9e3aec9667f61c636dc1f70edef72ea722def3b60b04d7741556a` |
| `ford-mustang-65-69-modified.bbmodel` | `97f6db7b330527c5835ef7372de7ccb9f08c92e44871b5fbaec57ab8cce37ffa` |
| `jurassic-park-jeep.bbmodel` | `6231cfe22ef756fca425938dc658002e57393762db9ade13b81016678241390d` |

每个模型均生成 5.0/原始格式与 `--downgrade-410` 两份输出（Jeep 原为 4.10，降级模式输出同为 4.10）：

| 输出 | elements | faces | bones | textures | 世界包围盒 size（方块） | 前轮心 Z | 后轮心 Z |
| :--- | ---: | ---: | ---: | ---: | :--- | ---: | ---: |
| Mustang native | 197 | 1182 | 18 | 2 | `[2.385, 1.75, 5.1661]` | 1.5938 | -1.2812 |
| Mustang `--downgrade-410` | 197 | 1182 | 18 | 2 | `[2.385, 1.75, 5.1661]` | 1.5938 | -1.2812 |
| Mustang modified native | 212 | 1272 | 23 | 3 | `[2.3809, 1.6875, 5.5422]` | 1.5727 | -1.3023 |
| Mustang modified `--downgrade-410` | 212 | 1272 | 23 | 3 | `[2.3809, 1.6875, 5.5422]` | 1.5727 | -1.3023 |
| Jeep native | 44 | 1254 | 24 | 2 | `[1.1562, 1.2506, 2.4375]` | 0.7812 | -0.7813 |
| Jeep `--downgrade-410` | 44 | 1254 | 24 | 2 | `[1.1562, 1.2506, 2.4375]` | 0.7812 | -0.7813 |

清洗结果：

- Mustang 两版：驾驶员根组（`racer2` / `racer`）及其 7/6 个后代组、6 个驾驶员 cube、`racer_green.png` / `driver.png` 纹理、21 条 animator 轨全部移除；剩余元素 0 个越界/0 个错位贴图索引。
- Mustang 两版：空组 `spoiler_b`、`right_chair`、`wheel_cover6` 自动清理；`left_front_wheel2`/`left_front_wheel` 等 4 个轮组识别并生成 `*_steer` 父组与 `ground_drive` 动画。
- Jeep：`shadow` 纹理与 1 个 shadow 面删除，纹理索引重映射后 44 elements / 1254 faces / 2 textures；`jeep-steeringwheel`、3 个车门与 4 个轮组绑定到 `ground_drive`。
- 导出 PNG：14 个文件（6 份输出）全部通过 PNG 签名 + IHDR 解析，尺寸均在 64–256 之间。
- 平台 `PackModelValidator.validate` 对 6 份输出全部 `OK` 且 `warnings=[]`。
- 输出 `.bbmodel` 采用紧凑 JSON；Mustang / Mustang modified / Jeep 的 native 输出分别为 199,386 / 213,859 / 296,549 bytes，均小于对应输入（226,631 / 246,246 / 331,935 bytes）。
- 额外用真实 `BBModel` 解析 6 份输出并与 `report.json` 的 `world_bbox` 对比，全部字段误差 < 0.002 方块（临时测试，不入库）。

## 3. 复现命令

```bash
python tools/prepare_ground_bbmodel.py <input.bbmodel> --out-dir <dir> \
  [--downgrade-410] [--strip-groups racer,racer2,driver] \
  [--strip-textures shadow] [--rotate-y-180] [--ground-center] [--bind-ground-vars]
```

`--rotate-y-180` 烘焙模式与不烘焙模式均受支持；不烘焙时 `report.json` / `vehicle.fragment.json` 会输出建议的 `model.yaw_offset: 180`。
