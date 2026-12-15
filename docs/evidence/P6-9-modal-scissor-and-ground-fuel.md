# P6-9 — 列表弹窗裁剪修复与地面燃料定义（26.47.95+26.2）

> 批次：2026-12-15 P6-9 / Batch 15
> 范围：全部/收藏载具列表弹窗的搜索框、占位提示与类型筛选器被嵌套裁剪永久裁掉；三款地面载具包的 `fuel_system.accepted` 由预设字符串改为明确物品数组，并为平台侧保留 `vanilla_furnace_fuel` 图标/名称兜底。

## 1. 列表弹窗搜索框与类型筛选器消失

### 现象

打开「全部载具」或「收藏载具」列表弹窗后，底部 `y=314..334` 的搜索框（`searchField`）、「搜索载具...」占位提示（`searchHint`）与「全部 / 飞行载具 / 地面载具」分段筛选器（`typeFilter`）完全不可见，也无法输入或点击；列表卡片本身正常渲染。

### 根因（字节码确认）

- HiOre `Fabric26RenderContext.popClip()`（源码 + `javap -c` 双重确认）在裁剪深度从 2 退回 1 时执行的是 `enable(clips[1])`，即再次调用 `extractor.enableScissor(...)`，**没有**先调用 `extractor.disableScissor()`。
- MC 26.2 `GuiGraphicsExtractor.enableScissor(x0, y0, x1, y1)` 先按当前 pose 变换矩形，再 `ScissorStack.push`；`push` 会与当前栈顶取**交集**。`disableScissor()` 才是精确弹出一层。
- 帧内裁剪栈实际轨迹：
  1. `OreModal` 推入 `contentRect` → MC 栈 `[contentRect]`；
  2. `VehicleListModal.ListViewport` 推入视口 `y=8..304` → MC 栈 `[contentRect, viewport]`；
  3. `popClip()` 再次 `enable(contentRect)` → 交集仍为 `viewport`，栈变为 `[contentRect, viewport, viewport]`；
  4. 之后 `content.renderForeground()` 渲染的搜索行（`y=314..334`）全部被残留的 `viewport` 裁掉。
- `enableScissor` 传入的是**未乘 pose 的逻辑坐标**（`Fabric26RenderContext.enable(Rect2f)` 原样四舍五入后传入，pose 由 MC 自己应用），因此辅助方法必须传逻辑坐标，绝不能手工再乘一次 pose，否则会双重缩放。

### 修复

- `GarageGameObjectRenderer` 新增一对极薄原生裁剪方法：
  - `boolean pushNativeScissor(Rect2f logicalRect)`：空/null/退化矩形返回 `false`；否则按 HiOre 相同的 `Math.round` 规则把逻辑坐标转成像素边界并调用 `extractor.enableScissor(x0, y0, x1, y1)`，返回 `true`。
  - `void popNativeScissor()`：直接调用 `extractor.disableScissor()`，精确弹出一层；`extractor == null` 时安全 no-op。
- `VehicleListModal.ListViewport`：
  - 构造时缓存 `context.gameObjectRenderer()` 是否为 `GarageGameObjectRenderer`；
  - `renderBackground` / `renderForeground` 统一走 `renderCards(ctx, foreground)`：原生 renderer 可用时成对 `pushNativeScissor(bounds())` / `finally popNativeScissor()`；否则降级为 `ctx.pushClip/popClip`；
  - 卡片仍按 `intersects(card)` 只更新/渲染可见卡片，2D 边框、名字、半露卡片与 3D PIP 预览全部严格裁剪在 `[VIEWPORT_Y, VIEWPORT_Y + VIEWPORT_H] = y 8..304`。
- `ListChrome` 复核：高度 `MODAL_H - 20f = 340`，`contains` 只在 `x >= 630` 且 `y ∈ [8, 304)` 命中；搜索框 `x=14..444`、筛选器 `x=458..626`，均不在滚动条命中区，不会拦截点击或绘制。

### 验证

- `compileClientJava` 通过。
- 裁剪栈推/弹次数按字节码语义手工推演：本帧结束后 MC 栈恢复为空，搜索行区间不再与视口矩形相交；下一帧重新从 `contentRect` 开始，不再跨帧累积。
- 未运行 `runClient`（本机无外网代理，`downloadAssets` 会清空共享 Loom 资产缓存，任务简报明确禁止）。

## 2. 三款地面载具包燃料定义与图标兜底

### 现象与根因

- 8 款飞行载具包均在 `fuel_system.accepted` 中显式列出原版物品（煤、木炭、煤块、烈焰棒等），维护弹窗能显示真实物品图标。
- 三款地面包写成 `"accepted": "vanilla_furnace_fuel"`。服务端会把它展开为整张原版熔炉燃料表，但 `VehicleProtocol.FuelView.itemOrTag` 原样下发该预设字符串；客户端 `GuiItemHelper.stackFor("vanilla_furnace_fuel")` 把它当作物品 ID `minecraft:vanilla_furnace_fuel` 查询，得到 `ItemStack.EMPTY`，于是加注燃料槽显示为空格子、悬停也没有可用提示。

### 修复

- `tools/rebuild_ground_packs.py` 为三款包新增按车型差异化的 `fuel` 配置，并在 `patch_definition` 中原子替换 `fuel_system.accepted`（保留 `enabled/capacity/blocks_per_fuel`）：

| 载具包 | `blocks_per_fuel` | `accepted` |
| :--- | :--- | :--- |
| 福特野马65（STREET） | 70.0 | coal, charcoal, coal_block（fuel_value 1/1/9） |
| 福特野马65赛道版（RACE） | 45.0 | coal, coal_block, blaze_rod, blaze_powder（1/9/4/2） |
| 侏罗纪公园吉普（OFFROAD） | 80.0 | coal, charcoal, coal_block, blaze_rod（1/1/9/4） |

- 重打包使用 `.arts/ground-pack-work-b13` 的清洗模型与音频；与改动前的包逐文件 SHA-256 对比，**仅 `vehicle.jsonc` 变化**，模型/纹理/灯光/音频/CREDITS 全部字节一致。三包已同步到 `载具包/` 与 `flymetothemcoo-adapter-262/run/config/flymetothemcoo/packs/`，两份安装副本与构建产物哈希一致。
- 平台侧兜底（惠及未来仍写预设的第三方包）：
  - `GarageViewLogic`（纯 Java，可离线单测）新增 `isVanillaFurnaceFuel`、`iconItemId`、`VANILLA_FUEL_ICON_ID = minecraft:coal`、`VANILLA_FUEL_NAME_KEY`。
  - `GuiItemHelper.stackFor` 先经 `iconItemId` 解析：预设返回带 `CUSTOM_NAME` 的 `Items.COAL` 堆叠（`displayName` 同步返回可读名称），不再返回空栈；`handleFor` 的槽位图标与 `VehicleMaintenanceModal` 的悬停 tooltip 同时生效。
  - `zh_cn.json` / `en_us.json` 新增 `flymetothemcoo.gui.fuel.any_furnace_fuel`：`任意熔炉燃料` / `Any Furnace Fuel`。
- `examples/vehicle.example.jsonc` 的 `fuel_system.accepted` 改为显式物品数组（推荐写法），并注明预设字符串仍兼容且以煤炭图标兜底。

### 验证

- `GroundPacksEndToEndValidationTest`（真实包，6 项全部实际执行、0 跳过）新增断言：三包 `fuelItems()` 非空、物品与顺序精确匹配、`acceptedFuels()` 不含 `vanilla_furnace_fuel`、每项 `count >= 1` 且 `fuel_value > 0`。
- `GuiLogicTest.vanillaFurnaceFuelPresetResolvesToCoalIconAndReadableNameKey`：预设大小写/空白不敏感、null 与非预设安全、图标解析为 `minecraft:coal`、名称键正确、普通物品 id 与 `#tag` 原样透传。
- 语言文件 JSON 解析通过（各 187 个键）。

## 3. 完整回归

```powershell
.\gradlew.bat test docsCheck build --console=plain
```

结果记录：全模块 `TOTAL tests=686 failures=0 errors=0 skipped=0`；`docsCheck OK (version=26.47.95+26.2, active_docs=6)`；`verifyReleaseJar OK: flymetothemcoo-26.47.95+26.2-standalone.jar`、`verifyApiJar OK: flymetothemcoo-api-26.47.95+26.2.jar`。