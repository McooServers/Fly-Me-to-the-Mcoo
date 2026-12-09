# T2 验证证据：1 包 1 载具 `.zip` 磁盘资产真差量分发 + 单包隔离热加载 + D13 清理（2026-12-09）

## 1. 测试环境与版本

- **游戏与平台**：Minecraft Java Edition **26.2**，Fabric Loader **0.19.3**，Fabric API **0.161.0+26.2**，Java **25**
- **客户端渲染环境**：Iris `1.11.4+mc26.2`（NVIDIA GeForce RTX 3060 / OpenGL 3.3.0）
- **基线版本**：`26.13.5+26.2`（`gradle.properties`）
- **测试端配置**：
  - 专用服务端：`:flymetothemcoo-adapter-262:runServer`（`127.0.0.1:25565`，RCON `127.0.0.1:25575`）
  - 装 mod 客户端：`T2Pilot`（`:flymetothemcoo-adapter-262:runClient`，启用 `-Dflymetothemcoo.t2probe=true`）
  - 纯净原版客户端：`T2Vanilla`（官方 Mojang 26.2 `minecraft-client.jar` + 89 个原版依赖 jar，零 Fabric Loader / 零 Mixin / 零 FlyMe）

---

## 2. 核心设计实现

1. **纯 Java `.zip` 载具包与安全校验层（`flymetothemcoo-core` `core/pack/`）**：
   - `JsoncStripper`：有限状态机剥离 `//`、`/* ... */` 注释与尾逗号（保留字符串字面量及行号映射，未闭合块注释抛错）。
   - `PackSecurity`：限制归档大小（`<= 16 MiB`）、解压总体积（`<= 32 MiB`）、单条（`<= 8 MiB`）、条目数（`<= 64`）与路径深度（`<= 6`），拒绝 `..` / 绝对路径 / Windows 盘符 / 反斜杠 / `\0`；校验 PNG 文件头与 `IHDR` 尺寸（`<= 2048`）及 64 位 SHA-256 摘要。
   - `AssetDiff`、`PackReloadPlanner`、`PackCleanupPlan`、`PlayerProfile#removeDefinition`：差量比对、单包错误隔离 + 单包内部原子快照替换、D13 删除清理规划。
2. **服务端磁盘包加载、SHA-256 限速差量分发与 D13 执行（`adapter-262/main`）**：
   - `PackZipLoader` + `DefinitionManager#reloadWithReport`：从 `config/flymetothemcoo/packs/*.zip` 读取 1 包 1 载具 `.zip`（强校验 `author`、`license`、`type`、`research.levels`、非空 `craft`/`repair` 材料、`fuel_system` 单/多种燃料、包内 `.bbmodel` 与外置 `.png`）；单包损坏保留其旧快照（首次失败跳过），合法同级包原子生效。
   - `VehicleProtocol` + `PackSyncManager`：新增 C2S `ClientHelloPayload(protocolVersion, knownHashes)` 与扩展后的 `ManifestPayload` / `ModelDataPayload`；`PackSyncManager` 按每玩家每 tick 上限（`256 KiB` / `2 assets`）限速差量发送缺失或变更字节，全路径受 `ServerPlayNetworking.canSend` 隔离。
   - `VehicleCleanup`：reload 检测到包删除后，安全下机在线骑乘者、调用 `VehicleRuntimeRegistry.despawn` 下发 `ProxyRemovePayload` 并销毁代理，清除 `VehicleStore` 实例、玩家制造槽（不返还材料）与解锁状态。
3. **客户端按服磁盘缓存与 `DynamicTexture` 动态纹理（`adapter-262/client`）**：
   - `ClientModelCache`：按当前服务器哈希目录 `config/flymetothemcoo/cache/<serverKey>/<sha256>.bin` 校验本地缓存并在入服发送 `ClientHelloPayload`；收到 `ManifestPayload` 后按清单裁剪已删除模型与纹理（D13）、优先由本地校验通过的 `.bin` 直接水合；外置 `.png` 经 `NativeImage.read` → `DynamicTexture` 上传并注册至 `TextureManager`，经 `BBTexture#resolveLocation` 在 `BBModelRenderer` 中直接渲染，同时安全释放旧纹理。

---

## 3. 单元测试与构建验证

运行 `./gradlew check --console=plain` 全绿通过（`-Xlint:all,-classfile -Werror` 零警告）：

- `:docsCheck`：`docsCheck OK (version=26.13.5+26.2, active_docs=6)`
- `:flymetothemcoo-core:test`：
  - `JsoncStripperTest`：注释/尾逗号剥离与字符串内 `//`/`/* */`/转义引号保护、未闭合块注释拒绝；
  - `PackSecurityTest`：路径穿越 `../`/盘符/超深/NUL 拒绝、PNG `IHDR` 尺寸与魔数校验、SHA-256 验证；
  - `PackReloadPlannerTest`：损坏包保留旧快照与同级包原子更新、首次损坏跳过、重复定义 ID 隔离、删除包输出 `removedDefIds`；
  - `AssetDiffAndCleanupTest`：首次全量、重连零差量、单包改动仅发变更哈希、D13 仅清除已删定义实例与制造槽。
- `:flymetothemcoo-adapter-262:test`：
  - `PackZipLoaderTest`：真 `.zip` 磁盘包（JSONC + `.bbmodel` + 外置 `.png` + 多燃料 `["minecraft:coal", "minecraft:charcoal"]`）端到端加载、损坏更新隔离、删包上报 `removedDefIds`、路径穿越 `../escape.txt` 与缺 `license` 拒绝。

---

## 4. 实机 5 场景双端验证证据

测试前新建两份**仅存于磁盘 `config/flymetothemcoo/packs/`、不存在于 mod jar 内**的 `.zip` 载具包：
- `t2_sky_hopper.zip`（`t2pack:sky_hopper`，JSONC 注释 + 多燃料 `["minecraft:coal", "minecraft:charcoal"]` + 青蓝涂装 `textures/t2_sky_hopper_tex.png`）
- `t2_crimson_biplane.zip`（`t2pack:crimson_biplane`，JSONC 注释 + 绯红涂装 `textures/t2_crimson_biplane_tex.png`）

### 4.1 场景 A：首次冷入服按 tick 差量下发磁盘 `.zip` + `DynamicTexture` 渲染 + 原版零污染

```text
[22:43:10] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] hello player=T2Pilot protocol=2 knownHashes=0 serverAssets=8 deltaAssets=8 deltaBytes=291999
[22:43:10] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] sent player=T2Pilot kind=model def=t2pack:crimson_biplane file=t2_crimson_biplane.bbmodel sha256=9b7af98c4d6fc7f2c239db43ac600c046062508eec1acfd95c5829182556674a bytes=38481
[22:43:10] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] sent player=T2Pilot kind=texture def=t2pack:crimson_biplane file=t2_crimson_biplane_tex.png sha256=5644a53eb13dfa4dc9b0f90b78590f91a9e8a8eb1c325b5d65359cd29ff44d75 bytes=8950
[22:43:10] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] sent player=T2Pilot kind=model def=t2pack:sky_hopper file=t2_sky_hopper.bbmodel sha256=5d85862b2a2b326510ffb3c6c0fd4f621b304c8fe174879aba8e0df787e44e54 bytes=35502
[22:43:10] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] sent player=T2Pilot kind=texture def=t2pack:sky_hopper file=t2_sky_hopper_tex.png sha256=834a4d52c04970fb817cb1ff959056afeae668ca9c546a93dbb24d4a491b72c2 bytes=50488
```

`T2Pilot` 客户端日志确认完成本地缓存落盘与 `DynamicTexture` 注册，同时召唤 `t2pack:sky_hopper`（左，青蓝）与 `t2pack:crimson_biplane`（右，绯红）同屏渲染正确：

```text
[22:43:10] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] manifest version=1796827339331 defs=4 assets=8 cacheHits=0 pendingDownload=8
[22:43:10] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] registered DynamicTexture t2_crimson_biplane_tex.png -> flymetothemcoo:pack_tex/5644a53eb13dfa4d/t2_crimson_biplane_tex.png (sha256=5644a53eb13d, reload=true)
[22:43:10] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] registered DynamicTexture t2_sky_hopper_tex.png -> flymetothemcoo:pack_tex/834a4d52c04970fb/t2_sky_hopper_tex.png (sha256=834a4d52c049, reload=true)
[22:44:12] [Render thread/INFO] (flymetothemcoo/t2probe) [t2probe] state bindings=2 cachedModels=4 cachedTextures=4 riding=false
[22:44:12] [Render thread/INFO] (flymetothemcoo/t2probe) [t2probe] saved screenshot d:\WorkSpace\FlyMetotheMcoo\docs\evidence\t2-disk-packs-render.png
```

![首次冷同步后磁盘 .zip 包（左青蓝 sky_hopper，右绯红 crimson_biplane）渲染](t2-disk-packs-render.png)

### 4.2 场景 B：二次重连发送 0 字节（纯 SHA-256 哈希命中）

保留 `config/flymetothemcoo/cache/723ec3738011f541/*.bin`（8 份缓存文件）并重启 `T2Pilot` 连入同一服务端：

```text
[22:45:43] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] sent ClientHello serverKey=723ec3738011f541 knownHashes=8
[22:45:43] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] hello player=T2Pilot protocol=2 knownHashes=8 serverAssets=8 deltaAssets=0 deltaBytes=0
[22:45:43] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] manifest version=1796827339331 defs=4 assets=8 cacheHits=8 pendingDownload=0
```

服务端明确记录 `deltaAssets=0 deltaBytes=0`，客户端 `cacheHits=8 pendingDownload=0` 零网络资产传输完成恢复。

### 4.3 场景 C：单包纹理修改真差量热更新 + 损坏/穿越包错误隔离

1. 仅重绘并重新打包 `t2_sky_hopper.zip` 内的 `textures/t2_sky_hopper_tex.png` 为金黄色，执行 `/flymetothemcoo reload`：
   ```text
   [22:45:56] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] reload player=T2Pilot removedDefs=0 deltaAssets=1 deltaBytes=49821
   [22:45:56] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] sent player=T2Pilot kind=texture def=t2pack:sky_hopper file=t2_sky_hopper_tex.png sha256=6ff7d66a06553109a8fd16f8684a7f3e5dee24288d2c076da53bf6c4d4d4d67b bytes=49821
   [22:45:56] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] manifest version=1796827556585 defs=4 assets=8 cacheHits=7 pendingDownload=1
   [22:45:56] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] registered DynamicTexture t2_sky_hopper_tex.png -> flymetothemcoo:pack_tex/6ff7d66a06553109/t2_sky_hopper_tex.png (sha256=6ff7d66a0655, reload=true)
   ```
   仅下发变更的 **1 份 PNG（49821 字节）**，客户端实时刷新左机为金黄色，右机保持绯红不变：

   ![单包纹理修改 reload 后仅差量刷新 sky_hopper 为金黄色](t2-after-texture-reload.png)

2. 将 `t2_sky_hopper.zip` 覆写为损坏字节，并放入包含 `../escape.txt` 的恶意包 `t2_evil_traversal.zip` 后执行 `reload`：
   ```text
   [22:46:18] [Server thread/ERROR] (flymetothemcoo/proxy) Pack t2_evil_traversal.zip failed to load (isolated): Unsafe zip path segment in ../escape.txt
   [22:46:18] [Server thread/ERROR] (flymetothemcoo/proxy) Pack t2_sky_hopper.zip failed to load (isolated): Missing vehicle.jsonc / vehicle.json in zip root
   [22:46:18] [Server thread/INFO] (flymetothemcoo/proxy) Vehicle definitions reloaded: 4 definition(s), 8 pack asset(s), 0 removed, 2 error(s), version 1796827578392
   [22:46:18] [Server thread/INFO] (flymetothemcoo/packsync) [packsync] reload player=T2Pilot removedDefs=0 deltaAssets=0 deltaBytes=0
   ```
   两个异常包均被精准拦截隔离，`t2pack:sky_hopper` 保留先前有效的金黄色快照，世界中在飞载具完全不受影响。

### 4.4 场景 D：删除载具包 `reload` 的 D13 即时清理

让 `T2Pilot` 骑乘 `t2pack:crimson_biplane` 并写入解锁与制造槽：

```text
> execute as T2Pilot run flymetothemcoo debug storestats "t2pack:crimson_biplane"
stats def=t2pack:crimson_biplane instances=1 craftSlots=1 unlocked=true proxies=1 mounted=true
```

删除 `t2_crimson_biplane.zip` 与恶意包后执行 `/flymetothemcoo reload`：

```text
[22:46:32] [Server thread/INFO] (flymetothemcoo/proxy) Vehicle definitions reloaded: 3 definition(s), 6 pack asset(s), 1 removed, 1 error(s), version 1796827592189
[22:46:32] [Server thread/INFO] (flymetothemcoo/d13) [d13] Purged removed definition(s) [t2pack:crimson_biplane]: dismounted=1, proxiesRemoved=1, instancesRemoved=1, craftSlotsCleared=1, unlocksRevoked=1
> execute as T2Pilot run flymetothemcoo debug storestats "t2pack:crimson_biplane"
stats def=t2pack:crimson_biplane instances=0 craftSlots=0 unlocked=false proxies=0 mounted=false
[22:46:32] [Render thread/INFO] (flymetothemcoo/modelcache) [modelcache] pruned models=1 textures=1 defs=1
[22:46:33] [Render thread/INFO] (flymetothemcoo/t2probe) [t2probe] state bindings=1 cachedModels=3 cachedTextures=3 riding=false
[22:46:33] [Render thread/INFO] (flymetothemcoo/t2probe) [t2probe] saved screenshot d:\WorkSpace\FlyMetotheMcoo\docs\evidence\t2-after-d13-delete.png
```

`T2Pilot` 安全下机，`t2pack:crimson_biplane` 实例、代理、制造槽与客户端模型/纹理缓存即时归零清理，且被隔离保护的金色 `t2pack:sky_hopper` 仍正常保留：

![删除 crimson_biplane 后 reload 实时清理且隔离中的 sky_hopper 仍正常保留](t2-after-d13-delete.png)

### 4.5 纯净原版 26.2 客户端全流程隔离结论

纯净原版 26.2 客户端 `T2Vanilla` 全程与服务端保持连接，经历冷同步、热重载、损坏包与 D13 清理，日志中仅存在离线登录 401 authlib 常规提示，零自定义 payload 下发、零 registry 同步错误与协议断线。
