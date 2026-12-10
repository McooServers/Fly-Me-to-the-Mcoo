# Phase 4B — 8 屏机库 GUI、跨 Mod 切换抽屉与客户端设置实机证据

> 版本：`26.19.6+26.2`（2026-12-10，含视觉复修）
> 范围：HiOre `26.52.60+26.2` 升级、8 屏 GUI 1:1 复刻、二层弹窗、跨 Mod 切换抽屉、`ClientSettings`、`DefView` 展示字段与原地状态刷新。
> 关联：`PLAN.md` §3.2 Wave 4B、`GUI_DESIGN_MAPPING.md`、`HIORE_GUI_EXTENSION_REQUIREMENTS.md`。

---

## 1. 构建与单测

| 检查 | 结果 |
| :--- | :--- |
| `./gradlew test` | **138 tests, 0 failed**（core 69 + adapter 69，含新增 `ClientSettingsTest`、`GuiLogicTest` 与扩展 `ProtocolV3CodecTest`） |
| `./gradlew :flymetothemcoo-adapter-262:standaloneJar` | 成功，产物 `build/libs/flymetothemcoo-26.19.5+26.2-standalone.jar` |
| 模块边界 | `core` 仍零 MC/Fabric/Gson 依赖；`HiOreSupport` 无 `dev.hiore.*` import（由 `GuiLogicTest` 断言） |
| 依赖隔离 | 5 个 `dev.hiore:*` 依赖保持 `implementation`，未 `include`；专用服务器路径不受影响 |

## 2. 实机截图探针

- 启动条件：`-Dflymetothemcoo.devHooks=true -Dflymetothemcoo.phase4b.capture=true`
- 客户端：Fabric 26.2 开发客户端 + HiOre `26.52.60+26.2` + Sodium `0.9.2` + Iris `1.11.4`；窗口 `1600×900`、`guiScale=2`（物理 2×，逻辑 `800×450`、`fitScale=1.0`）。
- 为规避 26.2 在标题界面尚未绑定物品组件（`Components not bound yet`），探针改为进入快速单人存档后自动打开 `VehicleGarageScreen.demo()`，并分别在每个动作前/后留出稳定帧。
- 输出目录：`docs/evidence/phase4b-screenshots/`。

| 截图 | 覆盖内容 | 像素抽样结论（1600×900） |
| :--- | :--- | :--- |
| `01_warehouse.png` | 仓库页：3D 预览、右侧状态面板、双进度条、开关、召唤/收纳、收藏星标 | 标题栏 `#454647`、标签栏 `#232425`、选中条 `#3C8527`；右侧文本/进度条与 5 个悬浮图标均可见 |
| `02_all_vehicles.png` | 全部载具 `640×360` 弹窗：5 列卡片、模型预览框、锁图标、搜索框与类型过滤、右侧滚动指示 | 弹窗标题栏、3 张卡片（2 个模型预览）、空搜索框与过滤段均落在设计坐标区域 |
| `03_unlock_l2.png` | 解锁弹窗二层叠加在全部载具弹窗之上 | 中心 `320×180` 标题/简介/材料槽/按钮可见；`OreModal` 层栈保持 2 层 |
| `04_favorites.png` | 收藏载具弹窗：仅收藏的 `bamboo_hopper` 一张卡片 | 列表标题、单卡片模型、搜索/过滤与滚动指示正常 |
| `05_maintenance.png` | 维护弹窗：耐久/燃料进度条、维修/燃料材料槽、修复/加注按钮 | 绿色耐久条、橙色燃料条与 PRIMARY 按钮均可见 |
| `06_stats.png` | 统计弹窗：单实例 6 项累计统计 | 载具名与 6 行标签/数值文本可见 |
| `07_settings.png` | 设置页三栏 A–E 分组、3 个滑条、分隔线、同步服务端模型按钮 | 左侧 HUD/告警/第一人称、中栏 3 滑条、右栏同步按钮与缓存统计文本可见 |
| `08_about.png` | 关于页居中说明、GPL-3.0-only、IA/HiOre 致谢、作者署名 | 说明区文本在 `[229,113]` 居中区域清晰可见 |
| `09_mod_switcher.png` | 左上 `☰` 打开的 HiOre 跨 Mod 切换抽屉 | 160 宽抽屉、标题、条目图标/文本与当前项高亮可见 |

> 截图核验使用 Pillow 对关键区域做颜色/连通性抽样；`1600×900` 窗口 + `guiScale=2` 下 UI 主体精确占满 `800×450` 逻辑画布（物理 2×）。

## 2.1 视觉复修（二次审查后）

- 标题层级：中文标题统一 1.85×、ASCII 标题 2.0× 缩放，仓库/解锁/维护/统计载具名与设置分组 A–E 标题达到约 14–16 逻辑像素；关于页使用 `FLY ME TO THE MCOO!` + 动态 `v26.19.7+26.2`。
- 跨屏清理：移除页面/弹窗导航的 `GarageFeedbackBar` 提示，仅服务端操作结果触发；标签栏先画 1px `#141415` 再画 2px `#3C8527`，补 y=20 连续分隔线并本地化标签。
- 对齐修复：右侧 `62 / 100`、`35 / 100` 严格右对齐到 `x=776`；维护进度条改为 `200×5` 且数值右对齐到内容右缘；禁用按钮按 HiOre `offsetY=2` 补偿，禁用文字提升到 `#C8C9CC`。
- 列表/卡片：卡片名称 `TypeRole.BODY` 居中（含锁图标组合），模型有效缩放约 0.65×，第三台演示载具复用 `biplane.bbmodel`，滚动条内缩至 `x=634,w=4` 且单页不画亮白滑块，搜索框加占位提示并加宽类型分段控件。
- 设置/关于：`%s` 改为 `GarageTexts.tr(key, fallback, args)` 真实格式化；HUD 四角改 2×2 按钮且右边缘 ≤222；三栏 `COL_W=178`、滑块/数值右对齐、LOD 文案统一；关于页按 343px 自动折行并展示动态 Mod 版本。
- 高清采集：`1600×900` + `guiScale=2` 重采全部 9 屏；所有截图尺寸均为 1600×900，日志无未捕获异常。

## 2.2 收尾微调（第三轮）与像素复核

第三轮按「卡片模型留白、搜索占位、维护分隔线、设置分组间距、重复模型资源」五项微调，全部以 Pillow 逐像素抽样复核：

| 项 | 改动 | 像素复核结论 |
| :--- | :--- | :--- |
| 卡片模型 | `VehicleCardWidget` 模型 `zoom 0.84 → 0.65`、`yaw 22 → -12`，预览窗右移 4 逻辑并等量收窄（`MODEL_SHIFT_X`） | `02/04` 卡片：`bamboo_hopper` 四边留白 `L=8/R=13/T=79/B=45` 物理像素，`biplane` `L=22/R=29/T=78/B=59`，最宽模型不再吞掉卡片边框，模型宽由 177px 收至 175px 且居中 |
| 搜索占位 | `VehicleListModal` 占位提示 `y 316 → 319` | `02/04` 搜索框（物理 `y 758–796`）内文字行 `770–785`，中心 `777.5` 与框中心 `777` 对齐 |
| 维护分隔线 | 标题下 1px 分隔线由 `#2A2B2C @ y+25` 改为 `#313233 @ y+26` | `05` 中 `#313233` 连续 608 逻辑宽，位于 `y=362–363` 物理，与统计弹窗分隔线同级可见 |
| 设置分组 B | 标题 `160 → 176`，两个开关 `184/212 → 200/228` | `07` 绿色开关带 `486–507` 与 `542–563` 物理，间距 56px；B 组标题到首开关 48px，与 A 组节奏一致 |
| 重复模型资源 | 删除 `objects/glow_glider.bbmodel`，`GuiItemHelper` 对 `glow_glider` 回退 `objects/biplane.bbmodel` | 资源目录仅余 `biplane`/`bamboo_hopper` 两个 `.bbmodel`，demo 第三台仍正常出图 |

> 说明：`submitModel` 的 PIP 透视会让旋转后的轮廓相对 AABB 中心偏左，因此保留 `yaw=-12` 并给预览窗做 2 逻辑像素平移；`zoom=0.65` 是在「最宽模型 ≥8px 留白」约束下实测得到的最大值。

## 3. 已接入行为

- **原地刷新**：`ClientGuiState.onState` 命中已打开的 `VehicleGarageScreen` 时调用 `updateState`，不重建屏幕；打开中的列表/解锁/维护/统计弹窗、选中载具、搜索词与类型过滤保持。
- **客户端设置**（`config/flymetothemcoo/client.json`，损坏回退默认）：HUD 开关/四角、低燃料与低耐久告警音、第一人称载具模型显隐、MouseFlight 默认与灵敏度、第三人称距离倍率、LOD 距离倍率、预览自动旋转、操作反馈；分别接入 `VehicleHud`/`VehicleHudState`、`ProxyModelRenderer`、`MouseFlight`、`CameraMixin` 与 GUI。
- **协议展示字段**：`DefView` 新增 `description`（优先 `display.description_key`，客户端经 `ClientPackLangOverlay` 解析）、`maxSpeed`、`maxAltitude`、`maxHealth`、`maxOwned`、`hasAfterburner`；`ProtocolV3CodecTest` 已覆盖往返。
- **手动同步**：设置页按钮调用 `ClientModelCache.requestManualSync()`，在握手就绪时发送 `SyncRequestPayload`，由服务端重校验 Manifest 并差量下发。
- **跨 Mod 抽屉**：`HiOreScreenRegistry` 注册 `flymetothemcoo:garage`（图标 `tab_warehouse.png`），`☰` 调用 `HiOreHost.openModSwitcher`；仅 HiOre 存在时注册。
- **T4 隔离**：所有 HiOre 屏幕构造与注册集中在 `HiOreScreens`；`HiOreSupport` 不含 `dev.hiore.*` import，无 HiOre 时驾驶/HUD/世界渲染不受影响。

## 4. 复核命令

```powershell
.\gradlew test
.\gradlew :flymetothemcoo-adapter-262:standaloneJar
# 实机探针（开发环境）
$env:JAVA_TOOL_OPTIONS="-Dflymetothemcoo.devHooks=true -Dflymetothemcoo.phase4b.capture=true"
.\gradlew :flymetothemcoo-adapter-262:runClient --args="--quickPlaySingleplayer Phase4B --width 1600 --height 900"
```

## 5. 踩坑与非平凡技术细节

### 5.1 HiOre 嵌套裁剪泄漏导致二层弹窗不可见

- **现象**：列表弹窗打开后叠加解锁 `OreModal`，日志显示两个模态均在 overlay 栈中、内容渲染回调也执行，但截图中解锁面板/按钮完全不可见；单独打开解锁弹窗则正常。
- **根因**：HiOre `26.52.60` 的 `Fabric26RenderContext.popClip()` 在弹出后 `enable(clips[depth])` 复用了**刚被弹出的裁剪矩形**，而不是父层矩形。卡片名称使用的嵌套 `pushClip` 在列表弹窗内容内结束后，空/窄裁剪仍留在帧内，后续 overlay（解锁层）被裁剪掉。`scissor=0,0,0,0` 的渲染诊断确认了该点。
- **修复**：移除 FlyMe 侧自定义控件的嵌套 `pushClip`（卡片名称改为本地测量省略号后直接绘制，不再依赖 `submitTextClipped` 裁剪），使 HiOre 的裁剪栈回到单层；同时保留 `OreModal` 自身的单层内容裁剪。
- **验证**：同一探针在 `03_unlock_l2.png` 中确认解锁层标题、材料槽与按钮可见；解锁内容渲染 `scissor=480,290,320,160`，不再为空。

### 5.2 标题界面构造 `ItemStack` 崩溃

- **现象**：在 TitleScreen 直接打开演示机库后，进入解锁弹窗时崩溃：`NullPointerException: Components not bound yet`（`ItemStack` → `Holder.Reference.components()`）。
- **根因**：26.2 的物品组件由集成服务器数据包加载后绑定；标题界面阶段尚未完成，`new ItemStack(Item)` 不可用。
- **修复**：探针改为进入单人存档（`--quickPlaySingleplayer`）后再打开演示机库；截图目录默认解析为仓库根 `docs/evidence/phase4b-screenshots/`。
- **验证**：多轮实机探针（含最终复核）无再发崩溃；最终 9 张截图全部生成且客户端正常 `stop()`。

### 5.3 异步截图与 UI 动作同帧导致错位

- **现象**：早期探针在调用 `Screenshot.takeScreenshot` 后同一 tick 立即关闭弹窗，截图反映的是关闭后的画面（03 与 02 画布几乎相同）。
- **根因**：截图写入为异步回调，UI 变更发生在同帧/下一帧前，画面状态与期望不一致。
- **修复**：将探针拆成“动作阶段 → 稳定等待 → 截图阶段 → 稳定等待 → 下一动作”，截图后至少保留 10 tick 再改变 UI 状态。
- **验证**：各屏最终截图均对应正确层级与页面。

### 5.4 `DefView` 描述字段与既有 schema 测试契约

- **现象**：直接让 `DefinitionLoader` 用 `description_key` 覆盖 `description` 会导致既有 `PackZipLoaderTest` 对原始描述的断言失败。
- **根因**：测试保护的是定义解析的原始文本语义，而 GUI 需要的是“key 优先”的展示语义。
- **修复**：保持 `VehicleDefinition.description` 原样；把 `description_key` 放入 `performanceSummary` 的保留键 `__description_key`，由 `VehicleService.buildState` 生成 `DefView.description` 时优先读取，客户端统一 `ClientPackLangOverlay.resolve`。
- **验证**：`PackZipLoaderTest` 恢复通过；`ProtocolV3CodecTest` 新增字段往返断言通过。

### 5.5 HiOre 组件坐标与滚动 PIP

- **现象**：自绘状态面板与模态 chrome 最初按绝对逻辑坐标绘制，位置漂移到标题栏/被模态内容裁剪；列表卡片放在 `OreScrollPane` 内时 PIP 模型不随内容滚动。
- **根因**：模态内容根以 `contentRect` 为原点；`Fabric26GameObjectRenderer.submitModel` 不携带 `OreScrollPane` 的 transform；`IRenderContext.submitTexture` 的 `blit` 使用目标宽高作为纹理宽高，可正确拉伸整张 48×48 PNG。
- **修复**：所有模态自绘文本/进度条改用 `bounds()` 相对坐标；列表改为 5×2 固定分页 + 自定义滚动指示，避免 PIP 滚动错位；卡片 PIP 以 `extract` 当前 pose 为坐标来源。
- **验证**：`05/06/07/08` 文本与控件均落在设计区域；`OreItemSlot` 的真实物品图标在解锁/维护弹窗中可见。