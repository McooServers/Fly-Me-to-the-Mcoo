# HiOre 通用 GUI 能力扩展需求规格（Handoff for HiOre Maintainer）

> **目标读者**：HiOre 仓库维护者（含 DeepSeek 等强执行模型）。本文所有模块名、包路径、类名与现有方法均已对照 **HiOre `26.45.52+26.2`** 实际源码核验，**无待定项、无二选一方案**，请严格按本文签名与验收标准逐项实现。
> **许可红线（必须遵守）**：HiOre 为 **LGPL-3.0-only** 通用前置 UI 库（客户端独立前置，不内嵌）。本文只定义**通用布局、容器、控件与跨 Mod 导航能力**；任何载具业务、`.bbmodel` 解析或 ImmersiveAircraft（GPL）代码**严禁**进入 HiOre。
> **架构红线**：`hiore-core`、`hiore-layout`、`hiore-theme`、`hiore-components` 必须保持纯 Java（**零 `net.minecraft.*` / `com.mojang.*` / `net.fabricmc.*` 依赖**）；所有 MC 26.2 渲染与按键桥接仅允许写在 `hiore-adapter-262`；**禁止 raw OpenGL**；所有既有公开构造器与方法签名必须保持 **100% 向后兼容**。

---

## 1. 背景与扩展总览

基于 `Fly Me to the Mcoo` 与 `Mcoo Flight Simulator` 等多个 HiOre 前端 Mod 的实际界面需求，现需在 HiOre `26.45.52+26.2` 基础上按顺序补齐 **6 项通用能力（E1–E6）**：

| 编号 | 能力名称 | 涉及模块 | 解决的核心缺口（已从 26.45.52 源码确认） |
| :--- | :--- | :--- | :--- |
| **E1** | `LayoutStyle` 补齐定位/约束 + `OreBox` 容器 | `hiore-layout`, `hiore-components` | 底层 Taffy 已内置 `position/inset/maxSize/flexShrink/wrap/margin`，但 `LayoutStyle` 未暴露；缺少任意尺寸无装饰透明容器 |
| **E2** | 基准画布等比自适应缩放（`FitPolicy.CONTAIN`） | `hiore-core`, `hiore-components`, `hiore-adapter-262` | `SceneTickDriver` 目前 1:1 居中不缩放，高 GUI Scale/小窗/竖屏必溢出；需打通渲染、输入逆变换、Clip 与 PIP 缩放 |
| **E3** | `OreModal` 通用内容弹窗与多层叠加布局 | `hiore-components` | 现有 `OreModal` 仅支持纯文本 + 写死 `OK` 按钮且点击内部即关闭；`OverlayManager` 未对弹窗子内容执行 `LayoutEngine` |
| **E4** | `OreItemSlot` 单数显示、动态数量着色与尺寸居中 | `hiore-components`, `hiore-adapter-262` | 现有 `showsCount()` 写死 `count > 1` 且颜色写死 `TEXT_PRIMARY`；`drawItem` 写死 `slotStyle.outer()` 忽略 `bounds()` |
| **E5** | 外部纹理提交、`OreIcons.MENU` 与 `OreIconButton` | `hiore-components`, `hiore-adapter-262` | `IRenderContext` 无纹理绘制口；`OreButton` 仅支持文本，无法承接无边框图标操作按钮 |
| **E6** | 跨 Mod 全局 GUI 切换器（MASA 风格） | `hiore-components`, `hiore-adapter-262` | 多 HiOre Mod 缺少统一注册表、单快捷键入口与左上角 `☰` 展开切换抽屉 |

---

## 2. 逐项详细技术规格（按签名直接实现）

---

### E1：`LayoutStyle` 定位/约束扩展与 `OreBox` 容器

#### E1.1 `dev.hiore.layout.LayoutStyle`（模块：`hiore-layout`）

在现有 `LayoutStyle` 中新增以下枚举、字段与链式方法（保留所有现有字段与默认值不变）：

```java
public enum Position {
    RELATIVE,
    ABSOLUTE
}

public enum Wrap {
    NO_WRAP,
    WRAP
}

// 新增字段默认值：
// position = Position.RELATIVE
// wrap = Wrap.NO_WRAP
// insetLeft = Float.NaN, insetTop = Float.NaN, insetRight = Float.NaN, insetBottom = Float.NaN
// maxWidth = Float.NaN, maxHeight = Float.NaN
// flexShrink = 1f
// margin = Insets.ZERO

public Position position();
public LayoutStyle position(Position value); // null -> throw NullPointerException

public Wrap wrap();
public LayoutStyle wrap(Wrap value); // null -> throw NullPointerException

public float insetLeft();
public float insetTop();
public float insetRight();
public float insetBottom();
public LayoutStyle inset(float left, float top, float right, float bottom);
public LayoutStyle left(float value);
public LayoutStyle top(float value);
public LayoutStyle right(float value);
public LayoutStyle bottom(float value);

public float maxWidth();
public LayoutStyle maxWidth(float value);
public float maxHeight();
public LayoutStyle maxHeight(float value);

public float flexShrink();
public LayoutStyle flexShrink(float value); // clamp >= 0f

public Insets margin();
public LayoutStyle margin(Insets value); // null -> Insets.ZERO
```

- **脏标记规则**：上述所有 setter 值发生变化时必须将 `dirty = true`；`copyFrom(LayoutStyle other)` 必须同步复制全部新增字段。

#### E1.2 `dev.hiore.layout.LayoutEngine#toTaffy(...)`（模块：`hiore-layout`）

在 `toTaffy(LayoutStyle source, boolean rootNode, float width, float height)` 中直接映射到底层已引入的 `dev.vfyjxf.taffy.style.*`：

```java
style.position = source.position() == LayoutStyle.Position.ABSOLUTE
        ? TaffyPosition.ABSOLUTE : TaffyPosition.RELATIVE;
style.flexWrap = source.wrap() == LayoutStyle.Wrap.WRAP
        ? FlexWrap.WRAP : FlexWrap.NO_WRAP;
style.flexShrink = source.flexShrink();
style.maxSize = TaffySize.of(dimension(source.maxWidth()), dimension(source.maxHeight()));
style.inset = TaffyRect.of(
        autoLength(source.insetLeft()),
        autoLength(source.insetRight()),
        autoLength(source.insetTop()),
        autoLength(source.insetBottom()));
Insets margin = source.margin();
style.margin = TaffyRect.of(
        LengthPercentageAuto.length(margin.left()),
        LengthPercentageAuto.length(margin.right()),
        LengthPercentageAuto.length(margin.top()),
        LengthPercentageAuto.length(margin.bottom()));
```

其中辅助方法：`private static LengthPercentageAuto autoLength(float v) { return Float.isNaN(v) ? LengthPercentageAuto.auto() : LengthPercentageAuto.length(v); }`。

#### E1.3 `dev.hiore.components.OreBox` 与 `SceneBuilder` 任意尺寸支持（模块：`hiore-components`）

1. 新增 `public final class OreBox extends OreWidget`：
   - 构造器：`public OreBox(ComponentContext context)`
   - 不绘制任何背景、边框或阴影，仅作为纯布局分组容器（`renderBackground` / `renderForeground` 直接调用 `super`）。
   - 提供便捷方法 `public OreBox clipChildren(boolean clip)` / `public boolean clipsChildren()`（默认 `false`；为 `true` 时在渲染子控件前后 `ctx.pushClip(bounds())` / `ctx.popClip()`）。
2. 在 `SceneBuilder` 中新增静态工厂：
   - `public static SceneBuilder create(float width, float height)`（要求 `width > 0 && height > 0`，允许使用方直接声明如 `800f, 450f` 的精确基准逻辑尺寸，不强行受限于 `SizeToken` 枚举）。
   - `public SceneBuilder box(float width, float height, SceneBuilder content)`（支持 `Float.NaN` 表示自动尺寸，挂载 `OreBox`）。

---

### E2：基准画布等比自适应缩放（`FitPolicy.CONTAIN`）

#### E2.1 `dev.hiore.api.FitPolicy`（模块：`hiore-core`）

```java
package dev.hiore.api;

public enum FitPolicy {
    /** 现有行为：1:1 居中渲染，不做缩放。 */
    NONE,
    /** 等比缩放使基准画布完整落入当前视口并居中留边。 */
    CONTAIN
}
```

#### E2.2 `SceneBuilder` & `SceneModel` 配置项（模块：`hiore-components`）

在 `SceneBuilder` 与 `SceneModel` 新增以下只读属性与链式 setter（默认值保持向后兼容）：

- `fitPolicy`：默认 `FitPolicy.NONE`；setter `public SceneBuilder fitPolicy(FitPolicy policy)`
- `minFitScale`：默认 `0.25f`；setter `public SceneBuilder minFitScale(float minScale)`（必须 `> 0f`）
- `maxFitScale`：默认 `1.0f`；setter `public SceneBuilder maxFitScale(float maxScale)`（必须 `>= minFitScale`）
- `fitMargin`：默认 `8f`（视口四周安全留白，单位为 HiOre 逻辑像素）；setter `public SceneBuilder fitMargin(float margin)`（clamp `>= 0f`）

#### E2.3 数学公式与四路贯通（模块：`hiore-adapter-262`）

在 `SceneTickDriver` 中维护当前帧计算出的 `FitTransform(float offsetX, float offsetY, float scale)`：

1. **计算规则**：
   - 若 `fitPolicy == FitPolicy.NONE`：保持现有逻辑完全不变，`scale = 1f`，`offsetX = (viewportW - sceneW) * 0.5f`，`offsetY = (viewportH - sceneH) * 0.5f`，`layoutViewport = [offsetX, offsetY, sceneW, sceneH]`。
   - 若 `fitPolicy == FitPolicy.CONTAIN`：
     - `availW = Math.max(1f, viewportW - fitMargin * 2f)`
     - `availH = Math.max(1f, viewportH - fitMargin * 2f)`
     - `rawScale = Math.min(availW / sceneW, availH / sceneH)`
     - `scale = Math.max(minFitScale, Math.min(maxFitScale, rawScale))`
     - `offsetX = (viewportW - sceneW * scale) * 0.5f`
     - `offsetY = (viewportH - sceneH * scale) * 0.5f`
     - **关键**：向 `ComponentTree.layout(...)` 传入的逻辑视口固定为 **`new Rect2f(0f, 0f, sceneW, sceneH)`**（绝不缩小 `sceneW/sceneH` 本身，防止内部布局重排塌陷！）。
2. **渲染贯通（`HiOreHost`）**：
   - 当 `fitPolicy == FitPolicy.CONTAIN` 时，渲染回调中先调用 `ctx.pushTransform(offsetX, offsetY, scale)`，再依次执行 `tree.renderBackground(ctx)` 与 `tree.renderForeground(ctx)`，在 `finally` 中调用 `ctx.popTransform()`。
   - 核验点：`Fabric26RenderContext#enable` 的 `enableScissor` 会自动应用当前 `extractor.pose()` 矩阵，无需二次乘 `scale`。
3. **输入坐标逆变换（`HiOreHost`）**：
   - 当 `fitPolicy == FitPolicy.CONTAIN` 且收到带坐标事件（`POINTER_DOWN`、`POINTER_MOVE`、`POINTER_UP`、`WHEEL`）时，将 `event.x()`、`event.y()` 逆变换为场景基准坐标：
     - `sceneX = (event.x() - offsetX) / scale`
     - `sceneY = (event.y() - offsetY) / scale`
   - 构造变换后的 `InputEvent` 再传给 `tree.dispatch(transformed)`；键盘与字符事件直接透传。
4. **PIP 3D 预览与物品渲染坐标贯通（`Fabric26GameObjectRenderer`）**：
   - 在 `Fabric26GameObjectRenderer` 新增包级方法 `void setFitTransform(float offsetX, float offsetY, float fitScale)`（默认 `0f, 0f, 1f`），由 `HiOreHost` 每帧同步。
   - `submitModel(handle, rect, yaw, pitch, zoom, partialTick)` 及 `submitEntity(...)` 在将 `rect` 传给 `IModelPreviewRenderer` 或 `GuiGraphicsExtractor.entity(...)` 前，若 `fitScale != 1f || offsetX != 0f || offsetY != 0f`，先将 `rect` 映射为 HiOre 视口空间矩形：
     - `mappedRect = new Rect2f(offsetX + rect.x() * fitScale, offsetY + rect.y() * fitScale, rect.width() * fitScale, rect.height() * fitScale)`
     - 再按既有逻辑乘 `OreGuiScale.renderScale()` 换算为 MC GUI 坐标。
   - `submitItem(item, rect, scale)`：因物品绘制走 `extractor.item(...)`（已受 `extractor.pose()` 的 `pushTransform` 影响），**不要**重复乘 `fitScale`（避免双重缩放！必须通过实机或单测核验）。

---

### E3：`OreModal` 通用内容容器弹窗与 `OverlayManager` 多层堆栈

#### E3.1 `dev.hiore.components.OreModal`（模块：`hiore-components`）

保留现有构造器 `public OreModal(ComponentContext context, IText title, IText body, ModalSize modalSize)` 行为不变；新增**自定义内容模式**：

```java
public OreModal(ComponentContext context, IText title, OreWidget content,
                float width, float height); // content != null, width > 0, height > 0

public OreWidget content();                     // 纯文本模式返回 null
public float modalWidth();
public float modalHeight();
public float headerHeight();                    // 默认 20f（标题栏开启时）；关闭标题栏时为 0f

public OreModal setShowHeader(boolean show);           // 默认 true
public OreModal setShowCloseButton(boolean show);      // 默认 true（依赖 showHeader）
public OreModal setCloseOnBackdropClick(boolean close);// 默认 true
public OreModal setOnClose(Runnable onClose);          // 弹窗从 open->false 时触发一次（包含 ESC、点 ×、点遮罩）
```

**自定义内容模式（`content != null`）的精确行为契约**：

1. **尺寸与居中**：
   - `w = Math.min(modalWidth, Math.max(1f, area.width() - Space.MD.value()))`
   - `h = Math.min(modalHeight, Math.max(1f, area.height() - Space.MD.value()))`
   - `modalX = Math.round(area.x() + (area.width() - w) * 0.5f)`
   - `modalY = Math.round(area.y() + (area.height() - h) * 0.5f)`
2. **外观绘制（不画写死的 `"OK"` 按钮）**：
   - 全视口半透明遮罩 `ColorRole.BACKDROP`；
   - 弹窗主体 `ColorRole.SURFACE_CARD` + 1px 外描边 `ColorRole.BORDER_OUTER`；
   - 若 `showHeader == true`：顶部绘制高 `headerHeight`（默认 `20f`）标题栏（底色 `ColorRole.SURFACE_RAISED_DEFAULT`、下底边 1px `ColorRole.BORDER_OUTER`、左侧 `title` 使用 `TypeRole.BODY` + `ColorRole.TEXT_PRIMARY` 垂直居中）；
   - 若 `showHeader && showCloseButton`：标题栏最右侧绘制 `12×12` 关闭图标 `OreIcons.CLOSE`（命中区 `[modalX + w - 18, modalY + 2, 16, 16]`，hover 时微亮）；
   - 内容区：`[modalX, modalY + headerH, w, h - headerH]`，在其内先 `content.renderBackground(ctx)` 再 `content.renderForeground(ctx)`（均在 `ctx.pushClip(contentRect)` 保护内）。
3. **输入与焦点路由（修复现有“点内部就关弹窗”问题）**：
   - 所有事件在 `isOpen() == true` 时一律由最顶层打开的 `OreModal` 拦截并消费（返回 `true`，绝不穿透给底层弹窗或底层主界面）；
   - `POINTER_DOWN`：
     1. 命中右上关闭按钮 → `setOpen(false)` 并返回 `true`；
     2. 落在弹窗矩形外（点击遮罩）→ 若 `closeOnBackdropClick` 则 `setOpen(false)`，始终返回 `true`；
     3. 落在弹窗内容区内 → 通过内部子 `ComponentTree`（或 `content.hitTest(x, y)`）路由至目标子控件（包括 hover、focus、pointer capture、scroll wheel、keyboard、charTyped！），**绝不自动关闭弹窗**。
   - **强烈建议实现方式**：在 `OreModal` 自定义内容模式下，内部直接持有一个子 `ComponentTree`（`private final ComponentTree contentTree`），由 `OreModal.layoutContent(Rect2f area)` 调用 `contentTree.layout(contentRect)`，输入事件全部转交给 `contentTree.dispatch(event)`，更新调用 `contentTree.update(deltaSeconds)`。这样按钮、文本框输入、滚动条、拖拽模型预览、焦点切换全部开箱即用，零重复代码！

#### E3.2 `dev.hiore.components.OverlayManager` 与 `ComponentTree`（模块：`hiore-components`）

1. 在 `ComponentTree.layout(Rect2f viewport)` 末尾新增 `overlayManager.layout(viewport)`，同时缓存 `lastViewport` 以便 `overlayManager.push(...)` 时立刻对新推入的弹窗执行一次布局（避免首帧闪烁为 `0×0`）。
2. 在 `OverlayManager` 中：
   - 新增 `public void layout(Rect2f viewport)`：遍历所有 `OreModal` 调用 `modal.setViewport(viewport)` 及 `modal.layoutContent()`。
   - **多层弹窗支持**：允许 `Layer.MODAL` 栈中同时存在多个打开的 `OreModal`（例如第 1 层 `640×360` 列表弹窗 + 第 2 层 `320×180` 解锁弹窗）：
     - `render(ctx)` 从底向上依次绘制全部打开的弹窗（上层遮罩自然压暗下层弹窗）；
     - `dispatch(event)` **仅派发给栈顶（最后一个 `isOpen() == true`）的弹窗**；
     - `closeTop()` 仅关闭栈顶弹窗并触发其 `onClose`，下层弹窗保持打开状态并自动恢复交互。

---

### E4：`OreItemSlot` 增强（单数显示 + 动态红绿着色 + 自适应尺寸居中）

#### E4.1 `dev.hiore.components.platform.IRenderContext`（模块：`hiore-components` + `hiore-adapter-262`）

新增默认方法以支持动态语义色（如缺料红 `#FFFF2929` / 齐备绿 `#FF4CD964`）而不污染主题枚举：

```java
default void submitTextArgb(IText text, float x, float y, TypeRole role, int argb) {
    submitText(text, x, y, role, ColorRole.TEXT_PRIMARY);
}
```

- 在 `Fabric26RenderContext` 中重写 `submitTextArgb`，使用传入的 `argb`（应用当前 `stack.opacity()` alpha 乘法）直接提交绘制。

#### E4.2 `dev.hiore.components.OreItemSlot`（模块：`hiore-components`）

保留现有构造器与默认行为，新增以下 API：

```java
public OreItemSlot setShowSingleCount(boolean show);  // 默认 false；true 时 count == 1 也会绘制右下角数量
public boolean isShowSingleCount();

public OreItemSlot setCountColor(ColorRole role);     // 设为主题色角色，并清除自定义 ARGB
public OreItemSlot setCountArgb(int argb);            // 设为自定义 ARGB（如 0xFFFF2929 红 / 0xFF55FF55 绿）
public OreItemSlot clearCountColor();                 // 恢复默认 ColorRole.TEXT_PRIMARY
```

**两处实现细节要求**：
1. `showsCount()` 改为：`return !empty && (showSingleCount ? count >= 1 : count > 1) && slotStyle != SlotStyle.OUTPUT_ONLY && slotStyle != SlotStyle.GHOST_FILTER;`
2. `drawItem(IRenderContext ctx)` 改为基于实际 `bounds()` 居中缩放绘制，不再写死 `slotStyle.outer()`：
   - `float outer = Math.min(bounds().width(), bounds().height());`
   - `float inner = Math.max(1f, outer - 2f * BORDER - 2f * INNER_PAD);`
   - `float x = bounds().x() + (bounds().width() - inner) * 0.5f;`
   - `float y = bounds().y() + (bounds().height() - inner) * 0.5f;`
   - `itemRect.set(x, y, inner, inner);`
   - `renderer.submitItem(item, itemRect, inner / ITEM_TEXTURE_SIZE);`
3. `renderForeground(IRenderContext ctx)` 绘制数量时：优先使用自定义 `countArgb` → `ctx.submitTextArgb(...)`；否则使用 `countColorRole`（默认 `ColorRole.TEXT_PRIMARY`）→ `text(ctx, ...)`。

---

### E5：外部纹理提交、`OreIcons.MENU` 与 `OreIconButton`

#### E5.1 `IRenderContext#submitTexture`（模块：`hiore-components` + `hiore-adapter-262`）

```java
/**
 * 绘制指定纹理资源（如 "flymetothemcoo:textures/gui/icons/action_maintenance.png"）到目标矩形。
 * 纹理缺失时必须静默降级为占位或空操作并限次记录日志，严禁抛异常中断整帧。
 */
default void submitTexture(String textureId, Rect2f rect, int tintArgb) {
    // no-op default
}
```

- `Fabric26RenderContext` 实现：
  - 将 `textureId` 解析为 `Identifier.tryParse(textureId)`；无效或资源不存在时记录一次 warn 并跳过；
  - 使用 MC 26.2 `GuiGraphicsExtractor` 公开的 `blit(RenderPipelines.GUI_TEXTURED, identifier, ...)` 将整张纹理（`u=0, v=0, regionW=texW, regionH=texH` 或适配 `rect`）绘制到 `rect`，应用 `tintArgb` 与当前 `stack.opacity()`；**禁止 raw OpenGL**。

#### E5.2 `OreIcons.MENU`（模块：`hiore-components`）

- 在 `dev.hiore.components.OreIcons` 新增 `public static final IconKey MENU = IconKey.of("hiore:menu");`，并在 `IconRegistry` 注册 16×16 三横线汉堡菜单像素位图，加入 `OreIcons.all()`。

#### E5.3 `dev.hiore.components.OreIconButton`（模块：`hiore-components`）

```java
public final class OreIconButton extends OreInteractive {
    public OreIconButton(ComponentContext context, IconKey iconKey, int iconSize, Runnable action);
    public OreIconButton(ComponentContext context, String textureId, int iconSize, Runnable action);

    public OreIconButton setIconKey(IconKey iconKey);
    public OreIconButton setTextureId(String textureId);
    public OreIconButton setIconColor(ColorRole role);         // 默认 ColorRole.ICON_PRIMARY
    public OreIconButton setHoverColor(ColorRole role);        // 默认 ColorRole.TEXT_PRIMARY
    public OreIconButton setHoverBackgroundVisible(boolean v); // 默认 true（悬浮绘制轻微圆角/方底，默认态无背景无边框）
    public OreIconButton setActive(boolean active);            // 默认 false（用于星标/选中态高亮，使用 ColorRole.ACCENT_DEFAULT）
    public boolean isActive();
    public OreIconButton setHitPadding(float padding);         // 默认 2f（扩大指针命中范围，不改变绘制尺寸）
}
```

- 默认尺寸：`style().width(iconSize).height(iconSize)`；若外层赋予更大宽高，图标在 `bounds()` 内水平/垂直居中绘制。
- `hitTest(float x, float y)`：使用 `bounds()` 四周外扩 `hitPadding` 判定（确保 `12×12` 小图标易点击）。
- `activate()`：调用 `action.run()` 并播放 `SoundRole.CLICK`。
- 注册到 `ComponentRegistry`（`WidgetKey<OreIconButton> KEY = WidgetKey.of("icon_button")`）并在 `SceneBuilder` 提供便捷方法 `iconButton(...)`。

---

### E6：跨 Mod 全局 GUI 切换器（MASA 风格）

#### E6.1 注册与切换服务 `dev.hiore.adapter262.HiOreScreenRegistry`（模块：`hiore-adapter-262`）

```java
package dev.hiore.adapter262;

public final class HiOreScreenRegistry {
    public record Entry(
            String id,                 // 唯一标识，建议 "<modid>:<screen>"，非空
            IText title,               // 抽屉内展示名，非空
            IconKey icon,              // 可选内置图标（与 textureIconId 二选一，均空时回退 OreIcons.DOT）
            String textureIconId,      // 可选外部纹理路径
            int priority,              // 排序权重，越小越靠前，同权重按 id 字典序
            BooleanSupplier available, // 为 null 视为始终可用；返回 false 时抽屉中隐藏且跳过打开
            Runnable opener            // 切换到该 Mod GUI 的回调，非空
    ) {}

    public static void register(Entry entry);          // 同 id 覆盖更新；线程安全
    public static void unregister(String id);
    public static List<Entry> entries();               // 返回不可变有序快照（全部）
    public static List<Entry> availableEntries();      // 仅返回 available.getAsBoolean() == true 的有序快照
    public static void recordOpened(String id);        // 记录最近打开的 entry id
    public static String lastOpenedId();
    public static boolean open(String id);             // 校验存在且 available 后调用 opener + recordOpened；抛异常隔离记日志返回 false
    public static boolean openLastOrDefault();         // 优先打开 lastOpenedId（若可用），否则打开 availableEntries() 第一个；无可用返回 false
}
```

#### E6.2 全局客户端快捷键（模块：`hiore-adapter-262`）

- 在 HiOre 客户端初始化入口通过 Fabric API 注册 1 个全局 `KeyMapping`：
  - 翻译键：`key.hiore.open_menu`，分类：`category.hiore`；
  - 默认键位：`InputConstants.UNKNOWN.getValue()`（默认未绑定，避免与原版或其他 Mod 冲突；玩家可在原版按键设置中绑定任意键）；
  - 游戏中按下且当前 `client.screen == null` 时调用 `HiOreScreenRegistry.openLastOrDefault()`。

#### E6.3 通用切换抽屉组件 `dev.hiore.components.OreModSwitcherDrawer`（模块：`hiore-components`）

```java
package dev.hiore.components;

public final class OreModSwitcherDrawer extends OreWidget {
    public record Item(String id, IText title, IconKey icon, String textureIconId, boolean current) {}

    public OreModSwitcherDrawer(ComponentContext context, List<Item> items,
                                Consumer<String> onSelect, Runnable onClose);

    public boolean isOpen();
    public void setOpen(boolean open);
    public void setViewport(Rect2f viewport);
}
```

- **外观与交互契约**：
  - 推入 `OverlayManager` 的 `Layer.MODAL`（与 E3 一致拦截底层事件、`ESC` 关闭、点右侧遮罩关闭）；
  - 停靠在视口左侧 `[viewport.x(), viewport.y(), 160f, viewport.height()]`，底色 `ColorRole.SURFACE_BASE`，右边框 1px `ColorRole.BORDER_OUTER`；
  - 顶部 `20px` 标题栏（`HiOre` / `模组菜单` + 右侧关闭 `×`）；下方垂直列表，每项高 `24px`，左 `12×12` 图标 + 文本，`current == true` 项左侧画 `3px` 宽 `ColorRole.ACCENT_DEFAULT` 竖高亮条；
  - 点击某一项时关闭抽屉并回调 `onSelect.accept(item.id())`；
  - 在 `hiore-adapter-262` 提供一行式绑定助手：`HiOreHost.openModSwitcher(String currentId)`，内部自动读取 `HiOreScreenRegistry.availableEntries()` 构建 `OreModSwitcherDrawer` 并推入当前 `ComponentTree.overlayManager()`，选中后调用 `HiOreScreenRegistry.open(selectedId)`。

---

## 3. 实施顺序与单元测试验收清单（供 DeepSeek 逐项打勾）

建议严格按 **E1 → E2 → E3 → E4 → E5 → E6** 顺序推进，每步补齐纯 Java 单测：

1. **E1 单测（`hiore-layout` + `hiore-components`）**：
   - `position(ABSOLUTE)` + `left/top/right/bottom` 精确定位不受兄弟流式节点影响；
   - `wrap(WRAP)` 多卡片自动折行；`flexShrink(0f)` 禁止压缩按钮至 `width == 0`；`maxWidth/maxHeight` 与 `margin` 生效；
   - `OreBox` 不画背景、`clipChildren(true)` 正确成对调用 `pushClip`/`popClip`。
2. **E2 单测（`hiore-adapter-262`）**：
   - `FitPolicy.NONE` 与旧行为 100% 一致；
   - `FitPolicy.CONTAIN` 在宽屏（`1920×1080`）、高缩放（`640×360`）、竖屏（`400×700`）下 `scale`、`offsetX`、`offsetY` 与 `minFitScale`/`maxFitScale` 数学断言；
   - 指针输入逆变换往返断言（屏幕点 → 基准点命中正确按钮）；
   - `Fabric26GameObjectRenderer` PIP 矩形映射断言（`offset + rect * fitScale` 再乘 `renderScale`），`submitItem` 不双重缩放。
3. **E3 单测（`hiore-components`）**：
   - 自定义内容 `OreModal` 点击内部按钮正常触发且**不关闭弹窗**；点击外部遮罩关闭（`closeOnBackdropClick=false` 时不关闭）；点右上 `×` 与 `ESC` 关闭并触发 `onClose`；
   - 两层 `OreModal` 叠加时输入仅路由给顶层，`closeTop()` 仅关闭顶层并恢复下层交互；
   - 视口 resize 后 `OverlayManager.layout(viewport)` 重新居中并刷新弹窗内容布局。
4. **E4 单测（`hiore-components`）**：
   - `setShowSingleCount(false)` 时 `count == 1` 不显示，`setShowSingleCount(true)` 时 `count == 1` 正常显示；
   - `setCountArgb(0xFFFF2929)` 走 `submitTextArgb` 且 `clearCountColor()` 恢复默认色；
   - 自定义 `22×22` 槽位 `drawItem` 居中尺寸断言。
5. **E5 单测（`hiore-components`）**：
   - `OreIcons.MENU` 已注册可绘制；
   - `OreIconButton` 支持 `IconKey` 与 `textureId` 两种模式、`hitPadding` 扩区命中、`setActive(true)` 渲染态、缺失纹理不抛异常。
6. **E6 单测（`hiore-components` + `hiore-adapter-262`）**：
   - `HiOreScreenRegistry` 按 `priority` 与 `id` 排序、`available == false` 过滤、`openLastOrDefault()` 逻辑与异常隔离；
   - `OreModSwitcherDrawer` 选中回调、当前项高亮、`ESC`/遮罩关闭。

---

## 4. 发版与跨仓交付标准

- `./gradlew check` 全绿（含所有既有测试与新增测试，零破坏性 API 变更）；
- 纯 Java 模块（`hiore-core`、`hiore-layout`、`hiore-theme`、`hiore-components`）零 `net.minecraft.*` / `net.fabricmc.*` import；
- 无 raw OpenGL，无任何 FlyMe / ImmersiveAircraft / GPL 代码或图标资源；
- 同步更新 HiOre 仓库内的 `ARCHITECTURE_INDEX.md`、`DESIGN_SYSTEM.md`（如有新增控件计数/Token）与版本号，并执行 `publishToMavenLocal`（及正常发版），供 `Fly Me to the Mcoo` 与 `Mcoo Flight Simulator` 升级依赖接入。
