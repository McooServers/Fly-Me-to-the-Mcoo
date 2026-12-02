# HiOre 3D 模型预览 — 交给 HiOre 侧的需求（Handoff，已归档）

> **状态：已归档（Archived，2026-12-02）**。该跨仓 Handoff 需求已随 HiOre `26.45.52+26.2`（含 `OreModelPreview` 与 `setChromeVisible`）完成交付与集成，本文件仅留作历史追溯。
> 现行精简契约参考见根目录 `HIORE_MODEL_PREVIEW.md`。

> 历史背景：目标读者为 HiOre 仓库的开发者/Agent；背景项目为 Fly Me to the Mcoo（Minecraft 26.2 Fabric，GPL-3.0-only）。本文只定义 **HiOre 通用层**；`.bbmodel` 解析、载具模型、IA 派生代码全部留在 Fly Me to the Mcoo 的 adapter，**不得**进入 HiOre。

---

## 1. 目标

HiOre 目前只有 `OreEntityPreview`（只渲染原版实体）。Fly Me to the Mcoo 需要在 GUI 中预览自定义 `.bbmodel` 载具，因此 HiOre 需要新增一个**通用 3D 模型预览控件**：

- 只负责控件生命周期、布局、输入、PIP 提交点、缩放/裁剪/占位/错误隔离；
- 不解析 `.bbmodel`，不依赖 ImmersiveAircraft，不持有任何 `net.minecraft.*` 模型类型；
- 真正的模型渲染由使用方（Fly Me to the Mcoo adapter）通过平台接口注入。

## 2. 组件层 API（`hiore-components`，纯 Java）

### 2.1 `IModelPreviewHandle`

在 `dev.hiore.components.platform.IGameObjectRenderer` 中新增嵌套接口（或独立接口，位置保持 components 层）：

```java
interface IModelPreviewHandle {
    /** 稳定缓存 key/哈希；不得包含用户输入路径。 */
    String key();

    /** 模型是否已解析、纹理是否可用。false 时控件显示占位。 */
    boolean isReady();
}
```

### 2.2 `IGameObjectRenderer.submitModel`

新增 **default 方法**，避免破坏现有 adapter/测试：

```java
default void submitModel(IModelPreviewHandle handle, Rect2f rect,
                         float yaw, float pitch, float zoom, float partialTick) {
    // no-op：平台未实现时控件显示占位
}
```

### 2.3 `OreModelPreview`

建议新增控件（第 30 个）：

```java
public final class OreModelPreview extends OreWidget {
    public OreModelPreview(ComponentContext context);

    public void setModel(IModelPreviewHandle handle);
    public IModelPreviewHandle model();
    public void clearModel();

    public void setView(float yaw, float pitch);
    public float yaw();
    public float pitch();

    public void setZoom(float zoom);        // clamp 0.5 .. 2.0
    public float zoom();

    public void setAutoRotate(boolean auto);
    public boolean isAutoRotate();

    public void setInteractive(boolean interactive);
    public boolean isInteractive();

    public void setPlaceholderText(IText text); // 可选

    public void setChromeVisible(boolean visible); // 默认 true；false = 无 WELL/边框/底色
    public boolean isChromeVisible();
}
```

行为：

- 默认尺寸：新增 `SizeToken.MODEL_PREVIEW`（建议 160×160），允许布局覆盖。
- 背景沿用 `OreEntityPreview` 的 `SURFACE_SUNKEN` / `WELL_SHADOW` / `WELL_RIM` / `BORDER_OUTER`，不新造视觉体系；`setChromeVisible(false)` 时不画这些底色/边框，只提交模型（虚线仅设计标注，不绘制）。
- 空/未就绪：`chromeVisible = true` 时画占位块 + 可选文字；`false` 时仅显示可选文字；不刷屏日志、不抛异常。
- 左键拖拽改 yaw/pitch；滚轮缩放；释放后阻尼；`update(dt)` 推进；可选自动旋转。
- `setInteractive(false)` 不消费输入。
- `renderBackground` 中调用 `context.gameObjectRenderer().submitModel(...)`；不直接触碰 `IRenderContext` 之外的 MC 类型。
- 渲染器异常只隔离当前控件，回退占位；不得中断整帧。
- `renderBackground` 不分配对象、不改状态、不触发布局。

### 2.4 SceneBuilder / ComponentRegistry

```java
public SceneBuilder modelPreview() { ... }
public SceneBuilder modelPreview(IModelPreviewHandle handle) { ... }
```

- `ComponentRegistry` 注册 `WidgetKey<OreModelPreview>`。
- 更新 `ARCHITECTURE_INDEX.md` 控件计数（29 → 30）、API 章节、`DESIGN_SYSTEM.md` 的 SizeToken/控件规范、`PLAN.md`。
- 公开 API 变更必须同步 Wiki。

## 3. 平台层接口（`hiore-adapter-262`）

### 3.1 `IModelPreviewRenderer`

放在 adapter（可以使用 MC 类型），由使用方实现：

```java
package dev.hiore.adapter262;

public interface IModelPreviewRenderer {
    void submit(IGameObjectRenderer.IModelPreviewHandle handle,
                GuiGraphicsExtractor extractor,
                Rect2f rect,
                float yaw, float pitch, float zoom,
                float partialTick);
}
```

- 接口由 Fly Me to the Mcoo 的客户端 adapter 实现；HiOre 通用层不依赖它。
- `Fabric26GameObjectRenderer.submitModel(...)` 将调用转给该 renderer。
- `IModelPreviewHandle` 是唯一跨层数据；renderer 实现可自行判断 handle 的具体类型（例如 FlyMe 的 `BbModelHandle`）。

### 3.2 HiOreHost 注入

不要改 `ComponentContext` 构造器（避免破坏调用方）。建议：

```java
public static HiOreHost mount(Screen screen, SceneModel scene, IModelPreviewRenderer modelPreviewRenderer)
```

现有 `mount(screen, scene)` 保持兼容，内部传 `null`（控件显示占位）。mount 时把 renderer 传给 `Fabric26GameObjectRenderer`。

### 3.3 渲染约定

- 使用 **26.2 PIP**：自定义 `PictureInPictureRenderer` + `PictureInPictureRenderState` + `GuiRenderState.addPicturesInPictureState`。
- `GuiGraphicsExtractor.guiRenderState` 为私有字段；HiOre 已有反射访问 SDF 的 accessor，可复用/新增 accessor。
- `PoseStack` 做 3D；`SubmitNodeCollector.submitCustomGeometry` 提交几何。
- 禁止 raw OpenGL；不得自行设置 3D 投影矩阵。
- 使用 `OreGuiScale.renderScale` 换算 PIP 的绝对 GUI rect。
- `partialTick` 用于动画采样。
- 控件 rect 的裁剪/边缘由宿主容器处理；PIP 不得泄漏到其他控件。

## 4. 使用方接入示例（Fly Me to the Mcoo）

```java
ComponentContext context = ...;
OreModelPreview preview = new OreModelPreview(context);
preview.setModel(myModelHandle); // FlyMe adapter 实现
preview.setView(0f, 15f);
preview.style().width(160).height(160);
```

FlyMe 侧实现：

```java
public final class FlyMeModelPreviewRenderer implements IModelPreviewRenderer {
    @Override
    public void submit(IModelPreviewHandle handle, GuiGraphicsExtractor extractor,
                       Rect2f rect, float yaw, float pitch, float zoom, float partialTick) {
        // FlyMe 自己解析 .bbmodel、建纹理、提交 PIP；不进入 HiOre
    }
}
```

`HiOreHost.mount(screen, scene, new FlyMeModelPreviewRenderer())`。

## 5. 验收标准

### 控件层

- 单测：空 handle、未就绪、setModel/clearModel、拖拽 yaw/pitch、滚轮 zoom clamp、autoRotate、interactive=false、renderer 异常隔离。
- 布局：`SizeToken.MODEL_PREVIEW` 参与 flex；窗口 resize 不崩。
- 视觉：`chromeVisible = true` 时 WELL/边框与 `OreEntityPreview` 一致；`false` 时无底色/边框，模型裁剪正常；GUI scale 1/2/3 无发丝断裂；面板边缘裁切正常。
- HiOre `./gradlew check` 全绿；`ARCHITECTURE_INDEX`/`DESIGN_SYSTEM`/`PLAN` 更新。

### 平台层

- FlyMe 用真实 `bamboo_hopper.bbmodel` 与 `biplane.bbmodel` 在控件中显示；拖拽/缩放/动画正常。
- PIP 状态正确进入 `GuiRenderState`；无 raw OpenGL；Sodium/Iris 至少一次不崩。
- 模型 hash 缓存命中；reload 后只重建变更模型。
- 控件不因模型加载失败而中断整帧。

## 6. 明确不做

- 不在 HiOre 内解析 `.bbmodel`；
- 不依赖 ImmersiveAircraft；
- 不注册任何自定义 MC registry；
- 不新增原始 OpenGL 渲染；
- 不把 IA 派生模型/纹理/渲染代码复制进 HiOre。

## 7. 许可边界

- 进入 HiOre 的通用控件/接口代码由本项目作者以 **LGPL-3.0-only** 贡献；
- Fly Me to the Mcoo 的 `.bbmodel` 解析、IA 派生渲染仍为 **GPL-3.0-only**，留在本项目 adapter；
- 合并前检查：无 IA import、无 IA 模型/纹理、无 GPL 头。

## 8. 风险

| 风险 | 说明 | 缓解 |
| :--- | :--- | :--- |
| `GuiGraphicsExtractor.guiRenderState` 私有 | 自定义 PIP 需要反射/accessor | 复用 HiOre 既有反射访问器；先做最小 PIP spike |
| 26.2 PIP 契约 | 自定义 PIP renderer/state 复杂 | 先用占位模型验证生命周期；再做真实模型 |
| GUI scale/裁剪 | PIP 与控件缩放不一致 | 使用 `OreGuiScale.renderScale`；scale 1/2/3 逐项截图 |
| API 破坏 | `IGameObjectRenderer` 改动 | 用 default 方法；`ComponentContext` 不变；consumer-test 编译 |
| 许可污染 | GPL/IA 代码进入 HiOre | 分层：通用控件 LGPL，模型层 GPL 留本项目 |