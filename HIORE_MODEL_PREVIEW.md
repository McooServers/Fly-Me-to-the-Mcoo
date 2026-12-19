# HiOre 3D 模型预览 — 跨仓契约参考

> 状态：**已落地（历史基线 HiOre `26.45.52+26.2`）**；当前运行时依赖基线：`HiOre 26.53.62+26.2`。本文件只保留现行跨仓接口契约与许可边界；早期 Handoff 原稿已归档至 `docs/archive/HIORE_3D_PREVIEW_REQUIREMENTS.md`。
> 关联：`REQUIREMENTS.md`（FR-07 / D5）、`AGENTS.md`（铁律八 / 铁律十二）。

---

## 1. 分层与许可边界

```text
Fly Me to the Mcoo（adapter-262，GPL-3.0-only）
  ├─ 载具模型缓存（.bbmodel + 纹理）与动画/LOD 解析
  ├─ BbModelPreviewHandle（实现 IModelPreviewHandle）
  └─ FlyMeModelPreviewRenderer + ModelPreviewPipRenderer（实现 IModelPreviewRenderer，走 26.2 PIP）
        │
        ▼
HiOre（hiore-components / hiore-adapter-262，LGPL-3.0-only）
  ├─ OreModelPreview 控件（布局、拖拽旋转、滚轮缩放、裁剪、占位、chromeVisible 开关）
  ├─ IGameObjectRenderer.IModelPreviewHandle 标记接口 + submitModel(...) 默认方法
  └─ IModelPreviewRenderer 平台接口 + HiOreHost.mount(screen, scene, modelPreviewRenderer)
```

**许可红线**：
- HiOre 侧（**LGPL-3.0-only**）只放通用预览控件与不透明接口，**不得**解析 `.bbmodel`、不得引入 ImmersiveAircraft 派生代码/模型/纹理、不得带入 GPL 代码头。
- Fly Me to the Mcoo 侧（**GPL-3.0-only**）承载 `.bbmodel` 解析与自定义 PIP 渲染，不反向写入 HiOre。

---

## 2. 公开 API 契约

### 2.1 组件层（`hiore-components`，纯 Java，零 MC 依赖）

- **`IGameObjectRenderer`**：
  - 嵌套标记接口 `IModelPreviewHandle`：`String key()`（稳定缓存哈希，不含用户输入路径）、`boolean isReady()`（模型就绪状态）。
  - 默认方法 `default void submitModel(IModelPreviewHandle handle, Rect2f rect, float yaw, float pitch, float zoom, float partialTick)`（未实现平台为空操作）。
- **`OreModelPreview extends OreWidget`**：
  - 模型控制：`setModel(handle)` / `model()` / `clearModel()`
  - 视角与交互：`setView(yaw, pitch)` / `setZoom(zoom)`（clamp `0.5..2.0`）/ `setAutoRotate(boolean)` / `setInteractive(boolean)`
  - 视觉外观：`setPlaceholderText(IText)`、`setChromeVisible(boolean)`（默认 `true` 画 WELL/边框；`false` 无底色无边框，供浏览器式机库界面使用）
  - 尺寸与构建：`SizeToken.MODEL_PREVIEW`、`SceneBuilder.modelPreview(...)`、`ComponentRegistry` 注册。

### 2.2 平台适配层（`hiore-adapter-262`）

- **`IModelPreviewRenderer`**：
  ```java
  public interface IModelPreviewRenderer {
      void submit(IGameObjectRenderer.IModelPreviewHandle handle,
                  GuiGraphicsExtractor extractor,
                  Rect2f rect,
                  float yaw, float pitch, float zoom,
                  float partialTick);
  }
  ```
- **`HiOreHost.mount(Screen screen, SceneModel scene, IModelPreviewRenderer modelPreviewRenderer)`**：将使用方渲染器注入 `Fabric26GameObjectRenderer`；旧重载 `mount(screen, scene)` 保持兼容（未注入时控件仅显示占位）。

---

## 3. 26.2 PIP 渲染与稳定性约定

1. **渲染管线**：通过 Fabric `PictureInPictureRendererRegistry` 注册自定义 `PictureInPictureRenderer`，将 `PictureInPictureRenderState` 提交至 `GuiRenderState`（禁止 raw OpenGL、不得私自覆盖 3D 投影矩阵、不得污染全局渲染状态）。
2. **缩放与裁剪**：PIP 绝对矩形必须按 `OreGuiScale.renderScale` 换算；无边框（`setChromeVisible(false)`）下由控件矩形裁剪兜底，不得溢出遮挡相邻控件。
3. **热路径与容错**：`renderBackground` 不每帧分配对象、不改布局；单模型未就绪或渲染抛异常时只回退占位并限次记录日志，不得中断整帧。
4. **生命周期**：模型热加载或定义删除时，客户端模型缓存替换/失效对应 handle，控件下一帧自动切换新模型或占位；HiOre 不管理底层 GPU/模型资源生命周期。
5. **模型动画时钟**：FlyMe 在绘制每帧 PIP 时，以预览渲染器建立后的客户端单调时间换算动画 tick（20 tick/s）。主舞台与卡片共用此时钟，保留模型声明的转轴、方向和速率。世界 tick 与 HiOre 帧内插值不参与模型动画。
