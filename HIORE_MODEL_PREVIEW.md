# HiOre 3D 模型预览 — 契约与跨仓实施方案

> 状态：**已实现（2026-12-01）**：HiOre `26.45.52+26.2` 已发布（含 `setChromeVisible(false)` 无边框预览），FlyMe 已接入 `OreModelPreview` + 自定义 PIP；本文件作为契约保留。
> 关联：`REQUIREMENTS.md` FR-07 / D5，`FEASIBILITY.md` §4.5，`PLAN.md` Phase 0。
> 目标：让 FlyMetotheMcoo 的 `.bbmodel` 能在 HiOre GUI 中 3D 预览，同时不把载具/模型代码塞进 HiOre。

---

## 0. 结论

**可以“在本项目把功能做出来再合并到 HiOre”，但不建议把整块实现直接搬过去。**

推荐做法：

1. **契约先行**：先冻结 `OreModelPreview` + `IModelPreviewHandle` + `IGameObjectRenderer.submitModel` 的公开契约。
2. **HiOre 只放通用层**：控件生命周期、布局、输入、PIP 提交点、缩放/裁剪、占位/错误状态。
3. **FlyMetotheMcoo 放模型层**：`.bbmodel` 解析、纹理、动画、LOD、IA 派生渲染逻辑。
4. **先在本项目验证真实模型**，再把通用层合并进 HiOre 分支并发布；本项目升级 HiOre 依赖。

这样既能让“本项目的真实模型”驱动验证，又不需要让 HiOre 侧凭空猜载具模型格式。

---

## 1. 分层边界

```
FlyMetotheMcoo client
  ├─ 载具定义/模型缓存（.bbmodel + texture）
  ├─ IModelPreviewHandle 的平台实现（adapter）
  └─ IGameObjectRenderer.submitModel(...) 的平台实现（adapter）
        │
        ▼
HiOre components
  ├─ OreModelPreview 控件（纯 Java，不碰 MC）
  ├─ IModelPreviewHandle 标记接口（纯 Java）
  └─ IGameObjectRenderer.submitModel(...) 默认方法（纯 Java）
        │
        ▼
HiOre adapter-262
  └─ 通用 PIP 桥（把 submitModel 调用转成 26.2 PIP 渲染状态）
```

- HiOre **不解析** `.bbmodel`，不依赖 ImmersiveAircraft，不持有 `net.minecraft.*` 模型类型。
- FlyMetotheMcoo adapter 负责把 `.bbmodel` 变成可渲染对象；控件只拿一个不透明 handle。
- 控件不直接调用 `IRenderContext`/`GuiGraphicsExtractor`；只调用 `IGameObjectRenderer.submitModel`。

---

## 2. 公开 API 契约

> 纯 Java；不得泄漏 `net.minecraft.*` / `com.mojang.*` / `net.fabricmc.*`。所有新增 API 需登记 HiOre `ARCHITECTURE_INDEX.md` 与 `DESIGN_SYSTEM.md`。

### 2.1 `IGameObjectRenderer` 扩展

在 `dev.hiore.components.platform.IGameObjectRenderer` 增加**默认方法**，避免破坏现有实现与 `ComponentContext` 构造器：

```java
public interface IGameObjectRenderer {
    // existing: submitItem / submitFluid / submitEntity

    default void submitModel(IModelPreviewHandle handle, Rect2f rect,
                             float yaw, float pitch, float zoom, float partialTick) {
        // no-op：未实现平台只显示占位
    }

    interface IModelPreviewHandle {
        /** 稳定 key/哈希，用于缓存、诊断；不得包含用户输入路径。 */
        String key();

        /** 模型是否已解析并可渲染；false 时控件显示加载/占位。 */
        boolean isReady();
    }

    interface IItemHandle { /* existing */ }
    interface IFluidHandle { /* existing */ }
    interface IEntityHandle { /* existing */ }
}
```

理由：

- 不新增 `ComponentContext` 依赖，不破坏 HiOre 的构造器/测试。
- 现有 `Fabric26GameObjectRenderer` 只需实现 `submitModel`。
- 模型 handle 是平台对象；components 不关心其内部结构。

### 2.2 `OreModelPreview` 控件

```java
package dev.hiore.components;

public final class OreModelPreview extends OreWidget {
    public OreModelPreview(ComponentContext context);

    public void setModel(IGameObjectRenderer.IModelPreviewHandle handle);
    public IGameObjectRenderer.IModelPreviewHandle model();
    public void clearModel();

    public void setView(float yaw, float pitch);
    public float yaw();
    public float pitch();

    public void setZoom(float zoom);          // clamp 0.5 .. 2.0
    public float zoom();

    public void setAutoRotate(boolean auto);
    public boolean isAutoRotate();

    public void setInteractive(boolean interactive);
    public boolean isInteractive();

    public void setPlaceholderText(IText text); // 可选；null = 无文字

    public void setChromeVisible(boolean visible); // 默认 true；false = 无 WELL/边框/底色
    public boolean isChromeVisible();
}
```

行为：

- 尺寸：新增 `SizeToken.MODEL_PREVIEW`（建议 160×160 或 180×180），并允许布局覆盖。
- 背景：`chromeVisible = true`（默认）沿用 `OreEntityPreview` 的 `WELL` 底 + `BORDER_OUTER` + `WELL_SHADOW`/`WELL_RIM`；`false` 时不画 WELL/边框/底色，只提交模型（用于浏览器式布局的无边框展示）；占位文字/异常占位仍可显示，但不画占位底块。
- 空/未就绪：`chromeVisible = true` 时画占位块 + 可选文字；`false` 时仅显示可选文字；不刷屏日志；不抛异常。
- 交互：左键拖拽改 `yaw/pitch`；滚轮缩放；指针捕获；释放后阻尼；`update(dt)` 推进；`autoRotate` 时缓慢自转。
- 无障碍/焦点：不要求键盘；`setInteractive(false)` 时不消费输入。
- 故障隔离：渲染器异常只影响该控件，回退占位；不得中断整帧。
- 热路径：`renderBackground` 不分配对象、不改状态、不触发布局。

### 2.3 SceneBuilder / ComponentRegistry

```java
// SceneBuilder
public SceneBuilder modelPreview() { ... }
public SceneBuilder modelPreview(IGameObjectRenderer.IModelPreviewHandle handle) { ... }
```

- `ComponentRegistry` 以 `WidgetKey<OreModelPreview>` 注册，feature gate 可选。
- 不改变 HiOre 现有 29 控件计数；新增控件必须按 HiOre 流程更新索引/设计规范/注册表。

---

## 3. 渲染契约

### 3.1 调用点

- `OreModelPreview.renderBackground` 中：
  1. 画 WELL/边框；
  2. 若 `handle != null && handle.isReady()`，调用 `context.gameObjectRenderer().submitModel(handle, rect, yaw, pitch, zoom, partialTick)`；
  3. 否则画占位。
- `partialTick` 来自平台时间源；控件不得读 `System.nanoTime()`。

### 3.2 PIP 实现

- HiOre adapter 增加通用 PIP 桥：
  - 注册自定义 `PictureInPictureRenderer`（Fabric `PictureInPictureRendererRegistry`）。
  - 创建自定义 `PictureInPictureRenderState` 子类，承载 `IModelPreviewHandle`、rect、yaw/pitch/zoom、partialTick。
  - 通过 `GuiRenderState.addPicturesInPictureState(...)` 提交。
  - `GuiGraphicsExtractor.guiRenderState` 为私有字段；HiOre 已有反射访问 SDF `GuiRenderState` 的先例，可复用同一访问器/新增 accessor；不得使用 raw OpenGL。
- PIP renderer 内部：
  - 用 `PoseStack` 做 3D 变换；用 `SubmitNodeCollector.submitCustomGeometry` 或 `Model` 提交几何。
  - 不得自行设置 3D 投影矩阵；遵循 26.2 PIP 契约。
  - 不写全局渲染状态；退出恢复。
- 缩放/裁剪：
  - 使用 `OreGuiScale.renderScale`；PIP 使用绝对 GUI rect，必须乘 `renderScale`。
  - 控件内部不直接 pushClip；PIP 的可见区域由控件 rect/宿主裁剪决定；若需要边缘裁剪，由 HiOre 容器统一处理。
- 深度/排序：PIP 层由 `GuiRenderState` 管理；不得依赖 Z 值。

### 3.3 模型数据

- `IModelPreviewHandle` 由 FlyMetotheMcoo adapter 创建；内部持有：
  - 解析后的 `.bbmodel` 结构；
  - 纹理 id；
  - 动画/骨骼/LOD 信息；
  - 模型 hash（用于缓存）。
- 控件不读取这些字段；只判断 `isReady()` 和传回 renderer。
- 模型热加载/删除时，客户端缓存替换 handle；旧 handle 失效；控件下一帧显示占位/新模型。
- 卸载/关闭屏幕时，平台可释放临时 GPU 资源；HiOre 不管理模型生命周期。

---

## 4. 数据流

```
Server config/*.bbmodel + vehicle.json
  → Manifest (version + SHA-256)
  → DefinitionSync (registerLarge 分片, only missing)
  → Client ModelCache 校验/解析
  → IModelPreviewHandle（adapter 实现）
  → OreModelPreview.setModel(handle)
  → IGameObjectRenderer.submitModel(...)
  → 26.2 PIP renderer
```

- 模型未到达：显示代理实体（原版恶魂/矿车）或占位；GUI 显示“加载中”。
- 解析失败：回退旧缓存/占位；toast/日志一次，不刷屏。
- 删除定义：客户端清理缓存/handle；GUI 条目移除。

---

## 5. 验收标准

### 5.1 控件层（HiOre）

- `OreModelPreview` 单测：空 handle、未就绪、setModel/clearModel、拖拽 yaw/pitch、滚轮 zoom clamp、autoRotate、interactive=false、异常 renderer 隔离。
- 布局：`SizeToken.MODEL_PREVIEW` 参与 flex；窗口 resize 不崩。
- 视觉：`chromeVisible = true` 时 WELL 底/边框与 `OreEntityPreview` 一致；`false` 时不画 WELL/边框/底色，模型在控件矩形内裁剪正常；scale 1/2/3 无发丝断裂；面板边缘裁切正常。
- 文档：`ARCHITECTURE_INDEX`/`DESIGN_SYSTEM`/`PLAN` 更新；HiOre `./gradlew check` 全绿。

### 5.2 平台层（FlyMetotheMcoo）

- 真实渲染 `bamboo_hopper` 与 `biplane`；拖拽旋转、滚轮缩放、动画（螺旋桨）正常。
- 模型 hash 缓存命中；reload 后只重建变更模型。
- 26.2 PIP 状态正确加入 `GuiRenderState`；无 raw OpenGL；Sodium/Iris 至少一次不崩。
- 第一人称/驾驶员位置单独验证。
- 性能：单载具预览不掉帧；`renderBackground` 不每帧分配；模型不每帧重建。
- 安全：模型面数/纹理/大小上限；路径穿越拒绝。
- 复用边界：世界渲染可复用 ImmersiveAircraft 26.2 的 `DeferredRenderBuffer`/`BBModelRenderer`（GPL，留本项目 adapter）；HiOre 的通用控件/接口仍只依赖 `IModelPreviewHandle`，不得把 IA 代码复制进 HiOre。

### 5.3 跨仓验收

- HiOre 发布新版本（含 `OreModelPreview`）；FlyMetotheMcoo 依赖该版本，consumer-test 编译通过。
- HiOre 官方 example 有占位模型预览页；不依赖 FlyMetotheMcoo。
- 两仓许可文件/署名完整；HiOre 不含 GPL/IA 派生代码。

---

## 6. 跨仓实施流程（推荐）

### 方案 A：HiOre 先落通用层，本项目落模型层（推荐）

1. **HiOre 分支** `feature/model-preview`：
   - 新增 `IModelPreviewHandle`、`IGameObjectRenderer.submitModel` 默认方法；
   - 新增 `OreModelPreview` + `SizeToken.MODEL_PREVIEW` + `SceneBuilder.modelPreview` + `ComponentRegistry`；
   - 更新 `ARCHITECTURE_INDEX`/`DESIGN_SYSTEM`/`PLAN`；
   - 单测 + example 占位页；`./gradlew check`；
   - adapter 通用 PIP 桥（可用占位模型验证）。
2. **FlyMetotheMcoo**：
   - 实现 `IModelPreviewHandle` 与 `.bbmodel` 解析/渲染；
   - 实现 `Fabric26GameObjectRenderer.submitModel`；
   - 接入 GUI；Gate G3 验证真实模型。
3. **合并/发版**：
   - HiOre 分支合并、发布新版本；
   - FlyMetotheMcoo 升级依赖，删除临时 staging 代码（如有）。

优点：没有两份代码；HiOre API 先稳定；本项目只做模型层。

### 方案 B：本项目先做 staging，再搬通用层

1. 在 FlyMetotheMcoo 建 `staging/hiore-model-preview` 包，只放通用控件/接口（**不得 import IA/GPL 代码**）。
2. 在 adapter 做 `.bbmodel` 渲染与 PIP 验证。
3. 验证通过后，把 staging 的通用代码移到 HiOre 分支；本项目改为依赖 HiOre 发布版。

优点：符合“在本项目开发完再合并”的直觉。
缺点：需要一次迁移；若 staging 混入 IA 派生代码，会污染 HiOre 许可。

> 推荐 A；如果坚持 B，必须保持 staging 包“零 IA/GPL 依赖”，只搬通用层。

### 方案 C：本项目 fork/内嵌预览控件

- 不推荐。会产生 HiOre 分叉、双份维护、主题/缩放契约漂移。

---

## 7. 许可边界（必须遵守）

- HiOre：**LGPL-3.0-only**。进入 HiOre 的通用控件/接口代码必须可由本项目作者以 LGPL-3.0 提供；不得包含 ImmersiveAircraft 派生代码/模型/纹理。
- FlyMetotheMcoo：因复用 IA 代码/模型，整体 **GPL-3.0-only**。`.bbmodel` 解析、IA 派生物理/渲染逻辑留在本项目 adapter，**不复制进 HiOre**。
- 同一作者可以对自己原创的通用代码做双许可；但 IA 派生部分仍受 GPL 约束，不能因此“洗白”进 LGPL 项目。
- 跨仓合并前检查：无 IA import、无 IA 模型/纹理、无 GPL 头；HiOre 侧只依赖 `IModelPreviewHandle` 标记接口。

---

## 8. 风险

| 风险 | 说明 | 缓解 |
| :--- | :--- | :--- |
| PIP 入口不公开 | `GuiGraphicsExtractor.guiRenderState` 私有；`addPicturesInPictureState` 需反射/accessor | 复用 HiOre 既有反射访问器；Gate G3 spike；失败则降级 2D 缩略图 |
| 26.2 渲染契约 | 自定义 PIP renderer + `SubmitNodeCollector` 复杂度 | 先做最小立方体/单模型 spike；不做 raw OpenGL |
| 许可污染 | GPL/IA 代码进入 HiOre | 分层：通用控件 LGPL；模型层 GPL 留在本项目；合并前审查 |
| API 破坏 | `IGameObjectRenderer` 改动影响现有实现 | 用 default 方法；`ComponentContext` 不变；consumer-test 编译 |
| 视觉/缩放 | PIP 与 GUI scale/裁剪不一致 | 使用 `OreGuiScale.renderScale`；scale 1/2/3 逐项截图 |
| 版本阻塞 | HiOre 发布节奏影响本项目 | 先本地 `publishToMavenLocal`/composite build；契约冻结后并行 |

---

## 9. 明确不在本期

- 不在 HiOre 内解析 `.bbmodel` 或依赖 ImmersiveAircraft。
- 不注册自定义 `EntityType`/`ParticleType`/`SoundEvent`。
- 不做多模型场景、骨骼编辑器、材质编辑器。
- 不做 2D 缩略图生成流水线（仅作为 PIP 失败时的降级备选）。
- 不做跨版本同时兼容（`adapter-262` 单一目标）。