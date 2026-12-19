# N-10 客户端渲染热路径零分配重构与微基准

> **日期**：2026-12-19 ｜ **版本**：`26.65.129+26.2` ｜ **范围**：`DeferredRenderBuffer` 及 `ProxyModelRenderer` / `VehicleLightRenderer` / `ShipPlumeRenderer` / `WingWakeRenderer`

## 1. 结论

- `DeferredRenderBuffer` 已从“每顶点 `new Vertex(...)` + `List.copyOf` + 每次 `submit` 的 `new PoseStack()`”重构为**扁平原始数组 + 延迟回放安全的受限对象池**。
- 每个顶点固定 **8 个 float**（`x,y,z,u,v,normalX,normalY,normalZ`）与 **3 个 int**（`rgba`、`overlay`、`light`），录制过程**零逐顶点对象分配**。
- `submit(SubmitNodeCollector)` 把当前已录制数组封装为轻量 `Batch`，立即把 `RecordingVertexConsumer` 切换到新的空槽位；`Batch` 回调回放完成后把数组块归还给每线程 `ArrayDeque` 池。同帧多载具延迟提交**互不串扰**。
- 池上限：最多 **16 个空闲块/线程**，单块最多 **4,096 顶点**；超限块直接丢弃，防止内存常驻膨胀。
- MC 26.2 实现核实：`SubmitNodeCollection#submitCustomGeometry(PoseStack, RenderType, CustomGeometryRenderer)` 在提交时执行 `poseStack.last().copy()`（已用 `javap -c` 核实），因此共享一个只读恒等 `PoseStack` 是安全的；**每次 submit 不再 `new PoseStack()`**。

## 2. 微基准实测

运行方式：`.\gradlew.bat :flymetothemcoo-adapter-262:test --tests "*DeferredRenderBufferTest" --rerun-tasks --console=plain`，数据取自 `DeferredRenderBufferTest.benchmarkRecordsHonestFrameTimingsWithoutHardTimingAssertions` 的 JUnit 标准输出（Windows 11 / Java 25 / JUnit JVM；20 帧 flat-pool、10 帧 legacy-object；每个载具 2,000 顶点；无图形桌面 FPS 采样）。

| 载具数 | 实现 | 平均单帧耗时（多次运行范围） | 单帧分配字节 | 相对旧实现 |
| ---: | :--- | ---: | ---: | :--- |
| 50 | legacy-object（旧 `Vertex` 对象） | 4.17–4.89 ms | ≈9.72 MB | 基线 |
| 50 | flat-pool（本次） | **1.30–1.53 ms** | **≈6.05 MB** | 耗时 **约 −63%~−73%**，分配 **−37.8%** |
| 100 | legacy-object（旧 `Vertex` 对象） | 4.30–5.18 ms | ≈19.43 MB | 基线 |
| 100 | flat-pool（本次） | **3.12–3.57 ms** | **≈14.93 MB** | 耗时 **约 −21%~−37%**，分配 **−23.1%** |

> 时间数据为无 GUI 的 JUnit JVM 多次全量构建运行范围，受 JIT/机器负载影响明显；分配字节数为同口径稳定值（`ThreadMXBean#getThreadAllocatedBytes`）。

> 说明：100 辆 × 2,000 顶点 = 200,000 顶点/帧；扁平数组的 44 B/顶点是延迟提交必须保留的顶点数据本体（约 8.8 MB/帧），因此剩余分配主要来自这批并发 `Batch` 的存储，而不是逐顶点对象。旧实现除顶点对象外还要承担 `ArrayList` 扩容、`List.copyOf` 与 200,000 个 `Vertex` 对象的对象头/引用开销。

## 3. 回归验证

`DeferredRenderBufferTest`（7 用例，全部通过）：

1. `everyVertexAttributeMatchesTheLegacyObjectImplementationBitForBit`：用冻结的旧实现作为逐位参考，覆盖 `x/y/z`、两种 `setColor` 重载、`u/v`、`setUv1`/`overlay`、`setUv2`/`light`、`normalX/Y/Z` 及默认值；所有 float 以 `Float.floatToRawIntBits` 比较，所有 int 精确比较。
2. `deferredCallbacksFromAReusedBufferStayCompletelyIndependent`：录车载具 A → `submit` 仅缓存回调 → 复用同一 buffer 录车载具 B → `submit` → 先执行 B 后执行 A，逐顶点断言 A/B 数据独立。
3. `separateBuffersKeepIndependentChunksWhenCallbacksRunOutOfOrder`：两个 buffer 交错提交、反序回放。
4. `deferredReplayReturnsChunksAndWarmRunsReuseThemWithoutNewAllocations`：预热后连续 12 帧不再新增 chunk 分配，池计数不超过上限。
5. `oversizedChunksAreDroppedInsteadOfRetainedForever`：超过 `MAX_POOLED_VERTICES` 的块不进入池。
6. `multipleRenderTypesStaySeparateAndEmptyBuffersSubmitNothing`：多 RenderType 分组与空 buffer 不提交。
7. 微基准：只打印数据，不做易抖动的硬时间断言（遵循 N-14 教训）。

## 4. 关联热路径清理

- `ProxyModelRenderer` / `ModelPreviewPipRenderer`：`DeferredRenderBuffer` 改为 renderer 字段复用，`begin()` 清理上一次异常中断残留，避免每帧每载具重建 buffer 与内部 map。
- `VehicleLightRenderer`：按灯列表身份缓存 `byName` 索引（`WeakHashMap`），`containerCenter`、bone 局部坐标、flare/beam 的 `Vector3f` 改为渲染线程 scratch；移除每帧 `new HashMap`、`new ArrayList` 与逐灯/逐段向量分配，视觉数学不变。
- `ShipPlumeRenderer` / `WingWakeRenderer`：复核确认已使用静态/线程局部 scratch 工作区，本次仅保留既有实现，不改变着色与几何。

## 5. 实机证据边界

本证据包含**微基准实测与分配分析**；当前为无图形桌面环境，未执行 `runClient` 的实机 FPS/帧时间采样（Sodium/Iris 兼容仍需实机复验）。实机复验时应使用与 N-01 相同的专用客户端/世界配置，记录 P50/P95 帧时间与 `DeferredRenderBuffer` 相关 GC 分配，再与本表对照。
