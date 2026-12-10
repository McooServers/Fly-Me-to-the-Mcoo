# Phase 2（Wave 2B）验证证据：协议 v3、全服 SHA-256 去重资产分发与实机验收

> 对应 `VEHICLE_PACK_SPEC.md` §1.2 / §1.3 / §5 / §6 / §10.2；版本 `26.15.5+26.2`。
> 所有结论均来自本机真实运行日志、JUnit 输出与实机截图；临时运行目录位于 `build/phase2-verify/`（已 gitignore）。

## 1. 测试环境与版本

| 项 | 值 |
| :--- | :--- |
| 游戏版本 | Minecraft Java Edition **26.2** |
| Fabric Loader / API | **0.19.3** / **0.161.0+26.2** |
| Java | Zulu OpenJDK **25** |
| 产物 | `flymetothemcoo-26.15.5+26.2-standalone.jar`（Loom `standaloneJar`） |
| 专用服务端 | `build/phase2-verify/server/`，`127.0.0.1:25568`，RCON `25578`（**无 HiOre**） |
| Fabric 客户端 | `build/phase2-verify/client-hiore/`，HiOre `26.45.52+26.2` + 本 mod（用户名 `Phase2Pilot`） |
| 原版客户端 | `build/phase2-verify/client-vanilla/`，官方 Mojang 26.2 `net.minecraft.client.main.Main`，零 Fabric / Mixin / mods（`Phase2Vanilla`） |
| v2 兼容服务端 | `build/phase2-verify/server-v2/`，旧产物 `flymetothemcoo-26.14.5+26.2-standalone.jar`（协议 **2**），`25569` |
| 世界 | 平坦世界，固定种子 `4242`，`pause-when-empty-seconds=0`，`max-tick-time=-1` |

服务端启动命令（`build/phase2-verify/server/`）：

```text
java -Xmx3G -Dflymetothemcoo.devHooks=true \
  -cp "$(cat ../loader-classpath.txt);$(cat ../server-libraries-classpath.txt)" \
  net.fabricmc.loader.impl.launch.server.FabricServerLauncher nogui
```

Fabric 客户端启动命令（`build/phase2-verify/client-hiore/`）：

```text
java -Xmx2G -Dfabric.gameJarPath.client=C:/Users/Aliot/.gradle/caches/fabric-loom/26.2/minecraft-client.jar \
  -Dflymetothemcoo.devHooks=true -Dflymetothemcoo.t2probe=true \
  -Dflymetothemcoo.t2probe.out=D:/WorkSpace/FlyMetotheMcoo/build/phase2-verify/captures \
  -cp "$(cat ../fabric-client-classpath.txt)" \
  net.fabricmc.loader.impl.launch.knot.KnotClient \
  --username Phase2Pilot --version 26.2 --gameDir . --assetsDir "$(cat ../assets-dir.txt)" \
  --assetIndex 26.2-32 --accessToken 0 --quickPlayMultiplayer 127.0.0.1:25568
```

## 2. 实现摘要

1. **纯 Java 资产索引与双限速调度（`flymetothemcoo-core`，零 MC/Fabric/Gson）**
   - `GlobalAssetIndex` + `AssetIndexEntry`：按 SHA-256 全服去重 `MODEL`/`TEXTURE`/`LANG`，同内容跨定义只保留一条，输出按哈希稳定排序。
   - `AssetTransferScheduler`：每玩家 `≤ 2 资产/tick` 且 `≤ 256 KiB/tick`；全服 `≤ 1 MiB/tick`；每 tick 轮转起始玩家（round-robin）；队头单资产超过预算时允许独占该 tick，4–8 MiB 模型不会死锁。
   - `AssetDiff` 改为按 SHA-256 去重；新增 `CooldownGate`（`SyncRequest` 1/5 s）与 `PackLang` 严格解析器。
2. **协议 v3（`flymetothemcoo:v3/*`）**
   - `ClientHelloPayload`（`capabilities` bitset、最多 512 哈希）→ `ServerHelloAckPayload`（`OK` / `PROTOCOL_MISMATCH` / `SERVER_DISABLED` / `SERVER_FULL`、16 hex `serverCacheKey`、features）。
   - `ManifestPayload`（`manifestVersion`、`serverCacheKey`、定义资产摘要、全服去重 `assets[]`，原始 ≤ 512 KiB）；`AssetDataPayload`（无 `definitionId`，`registerLarge(8 MiB)`，SHA-256 内容寻址）；`SyncRequestPayload`（服务端 1/5 s 限流）。
   - 全部 v3 标识版本化；服务端只注册 v3；客户端注册 v2 已知 S2C 标识的**只丢弃**接收器。
   - 所有 S2C 发送前一律 `ServerPlayNetworking.canSend`。
   - `GuiRequestPayload` 移除 DESTROY 语义：`ACTION_DESTROY = -1`（仅为旧 PoC 屏幕编译保留），服务端返回 `INVALID_REQUEST`，不执行删除。
3. **客户端缓存与 lang 覆盖**
   - 缓存路径 `config/flymetothemcoo/cache/<serverCacheKey>/<sha256>.bin`；`serverCacheKey` 按服务器地址持久化映射，热重连无需等待 Ack 即可上报已知哈希。
   - 收到 `AssetDataPayload` 校验 SHA-256/大小/kind/文件名后才落盘与应用；模型与纹理按 SHA-256 去重，多个定义文件名映射到同一 blob（共享纹理只注册一次 `DynamicTexture`）。
   - `lang/*.json` 解析为客户端 `ClientPackLangOverlay`；GUI 显示键按游戏语言解析（`zh_cn` → `en_us` 回退），不污染原版语言注册表。
   - `ManifestPayload` 更新时裁剪模型/纹理/lang 与过期 `.bin`；断线清内存、保留磁盘缓存。

### 2.1 非平凡问题记录（实机发现并修复）

- **现象**：首版 v3 冷同步复测中，共享纹理 `shared_sky.png` 被发送 2 次，另有 3 个已发送资产重复；服务端共发送 15 次而非 11 个唯一资产。
- **根因**：客户端在首次 `ServerHelloAck` 后得知 `serverCacheKey` 并重发 Hello；服务端把每个 Hello 的 `knownHashes` 当作**替换**已发送集合，清空了本连接内已经发送的哈希，调度器随后把已发送/在途资产当作缺失重新入队。
- **修复**：服务端将 Hello 哈希与连接内已发送集合**合并**（不降级）；客户端在 `serverCacheKey` 切换时把已校验的内容寻址 blob 带入新 key（同 SHA-256 即同字节），保证重发 Hello 的声明真实可命中。
- **验证**：最终冷同步 `serverAssets=11`，实际发送 **11 次**、`shared_sky.png` **1 次**；第二次 Hello 日志 `knownHashes=6 deltaAssets=5`，无重复。

## 3. 构建与单元测试

命令与结果：

```text
./gradlew :flymetothemcoo-adapter-262:standaloneJar check --console=plain

> Task :docsCheck
docsCheck OK (version=26.15.5+26.2, active_docs=7)
...
BUILD SUCCESSFUL
```

- `-Xlint:all,-classfile -Werror` 编译零警告。
- `flymetothemcoo-core`：**40 tests / 0 failures**；`flymetothemcoo-adapter-262`：**32 tests / 0 failures**。
- 新增 `AssetTransferSchedulerTest`：
  - 两定义共享纹理 → 1 个 `AssetIndexEntry`、1 次传输；
  - 每人 `2 资产/256 KiB` 与单大资产独占；
  - 100 个并发冷加入玩家：每 tick 全局 `≤ 1 MiB`、每玩家 `≤ 2/256 KiB`，300 个资产全部完成（< 200 tick），**每名玩家均在 100 tick 内被服务过，无饥饿**；
  - 2 MiB 单资产独占 tick 且不阻塞。
- 新增 `PackLangAndCooldownTest`：lang 扁平映射/非法值/重复键拒绝、locale 回退、5 s 同步冷却。
- 更新 `ProtocolBandwidthTest`，新增 `ProtocolV3CodecTest`：
  - 全部标识精确为 `flymetothemcoo:v3/<name>`；
  - Hello/Ack（含 4 种 reason）/Manifest/AssetData/SyncRequest 往返；
  - 共享纹理在 manifest 中仅 1 条；
  - > 512 KiB manifest 编码抛出 `MANIFEST_TOO_LARGE`，不截断；
  - AssetData 解码拒绝 > 8 MiB body；
  - SyncRequest 5 s 限流。

## 4. 场景 1：第三方包冷同步 + 全局共享纹理去重 + lang 同步

磁盘包（仅存在于服务端 `config/flymetothemcoo/packs/`，`pack_format=1`、`schema_version=3`）：

- `alpha_craft.zip` → `alpha:sky_hopper`（真实 bamboo 模型、`shared_sky.png`、`lang/zh_cn.json` + `lang/en_us.json`）
- `beta_craft.zip` → `beta:crimson_biplane`（真实 biplane 模型、**同一字节** `shared_sky.png`、两组 lang）

全服唯一资产 **11 个、248,944 B**：2 个第三方模型 + 2 组第三方 lang + 1 份共享纹理 + 2 个内置 legacy 定义模型/纹理；两条定义引用同一纹理哈希，Manifest 中该哈希**只出现一次**。

冷同步日志（客户端缓存目录已删除）：

```text
[15:03:18] [Render thread/INFO]: [modelcache] join addressKey=78ee67a9cacd47fa serverKey= diskHashes=0
[15:03:18] [Render thread/INFO]: [modelcache] sent ClientHello attempt=1 serverKey= knownHashes=0 capabilities=13
[15:03:18] [Render thread/INFO]: [modelcache] handshake accepted cacheKey=94340ebb1e9fdcb9 features=7
[15:03:18] [Render thread/INFO]: [modelcache] manifest version=1796886181460 defs=4 assets=11 cacheHits=0 pendingDownload=11 prunedModels=0 prunedTextures=0
[15:03:23] [Render thread/INFO]: [modelcache] manifest version=1796886181460 defs=4 assets=11 cacheHits=11 pendingDownload=0 prunedModels=0 prunedTextures=0
```

```text
[15:03:18] [Server thread/INFO]: [packsync] hello player=Phase2Pilot protocol=3 capabilities=13 knownHashes=0 serverAssets=11 deltaAssets=11 deltaBytes=248944 manifestDeferred=false
[15:03:18] [Server thread/INFO]: [packsync] tick players=1 assets=2 bytes=38549 (globalCap=1048576, perPlayerCap=262144)
[15:03:18] [Server thread/INFO]: [packsync] tick players=1 assets=2 bytes=95222 (globalCap=1048576, perPlayerCap=262144)
[15:03:18] [Server thread/INFO]: [packsync] tick players=1 assets=2 bytes=12379 (globalCap=1048576, perPlayerCap=262144)
[15:03:18] [Server thread/INFO]: [packsync] tick players=1 assets=2 bytes=153 (globalCap=1048576, perPlayerCap=262144)
[15:03:18] [Server thread/INFO]: [packsync] tick players=1 assets=2 bytes=51365 (globalCap=1048576, perPlayerCap=262144)
[15:03:18] [Server thread/INFO]: [packsync] tick players=1 assets=1 bytes=51276 (globalCap=1048576, perPlayerCap=262144)
[15:03:18] [Server thread/INFO]: [packsync] hello player=Phase2Pilot protocol=3 capabilities=13 knownHashes=6 serverAssets=11 deltaAssets=5 deltaBytes=102794 manifestDeferred=true
[15:03:18] [Server thread/INFO]: [packsync] sent player=Phase2Pilot kind=texture file=shared_sky.png sha256=5bf41c301b28d98479981e263ebb8eaad9a83da2942f9112b67745bebbb1441a bytes=299
```

- 全连接实际 `sent player=Phase2Pilot` 共 **11 条**；`shared_sky.png` 恰好 **1 条**（`grep -c` 结果 1）。
- 每 tick 最多 2 个资产，最大 95,222 B（< 256 KiB）；全服 1 MiB 上限未触发。
- 客户端逐一应用 11 个资产，`registered DynamicTexture shared_sky.png` **仅一次**；`Loaded distributed .bbmodel` 覆盖 4 个模型；客户端缓存最终 11 个 `.bin`。
- 客户端 GUI 自动打开（HiOre）并从 lang 覆盖解析名称；截图见文末。
- 世界双载具渲染：`alpha:sky_hopper` 与 `beta:crimson_biplane` 分别挂到两个 `happy_ghast` 代理；客户端 `T2VerificationProbe` 输出 `bindings=2`、`cachedModels=4`、`cachedTextures=3`，并抓取 `phase2-two-vehicles-cold.png`。

## 5. 场景 2：热重连零差量

保留 `config/flymetothemcoo/cache/94340ebb1e9fdcb9/*.bin` 重启客户端：

```text
[15:01:30] [Render thread/INFO]: [modelcache] sent ClientHello attempt=1 serverKey=94340ebb1e9fdcb9 knownHashes=11 capabilities=13
[15:01:30] [Render thread/INFO]: [modelcache] handshake accepted cacheKey=94340ebb1e9fdcb9 switched=false features=7
[15:01:30] [Render thread/INFO]: [modelcache] manifest version=1796886072022 defs=4 assets=11 cacheHits=11 pendingDownload=0 prunedModels=0 prunedTextures=0
```

```text
[15:01:30] [Server thread/INFO]: [packsync] hello player=Phase2Pilot protocol=3 capabilities=13 knownHashes=11 serverAssets=11 deltaAssets=0 deltaBytes=0 manifestDeferred=false
```

服务端 `deltaAssets=0 deltaBytes=0`，客户端 `cacheHits=11 pendingDownload=0`，零 `AssetDataPayload`；D13 后重连同样为 `knownHashes=8 / deltaAssets=0`。

## 6. 场景 3：单包 lang 热更新 + `/flymetothemcoo reload`

仅替换 `alpha_craft.zip` 的 `lang/zh_cn.json`（`阿尔法天跃者·改` → `阿尔法天跃者·终`），执行 `flymetothemcoo reload`：

```text
>>> /flymetothemcoo reload
Reloaded 3 vehicle definitions (errors=0, removed=0, proxiesRemoved=0, instancesRemoved=0).

[14:57:18] [Server thread/INFO]: [packsync] reload player=Phase2Pilot removedDefs=0 deltaAssets=1 deltaBytes=79
[14:57:18] [Server thread/INFO]: [packsync] sent player=Phase2Pilot kind=lang file=zh_cn.json sha256=820219a0a096e008138c2dc968e2dcbcd2ce8db59e3865feb4eac46bc2ed1933 bytes=79
[14:57:18] [Render thread/INFO]: [modelcache] manifest version=1796885838812 defs=3 assets=8 cacheHits=7 pendingDownload=1 prunedModels=0 prunedTextures=0
[14:57:18] [Render thread/INFO]: [modelcache] applied kind=lang file=zh_cn.json sha256=820219a0a096e008138c2dc968e2dcbcd2ce8db59e3865feb4eac46bc2ed1933 bytes=79
```

只发送变更的 **1 个 lang 资产（79 B）**；其他模型/纹理/语言零传输。

## 7. 场景 4：六类负面包全部隔离（合法包保持可用）

将 7 个恶意/异常包放入 `packs/`（6 类 + 重复 ID）后 `reload`，得到 `Reloaded 3 vehicle definitions (errors=7)`，精确结构化拒绝如下：

| # | 包 | 实测拒绝日志 |
| :---: | :--- | :--- |
| 1 | `broken_craft.zip`（非法 JSONC） | `event=pack.isolated pack=broken_craft.zip detail=event=pack.reject archive=broken_craft.zip reason=OBJECT_KEY_EXPECTED at offset 44` |
| 2 | `traversal_craft.zip`（`../escape.txt`） | `event=pack.isolated pack=traversal_craft.zip detail=event=pack.reject archive=traversal_craft.zip reason=Unsafe zip path segment in ../escape.txt` |
| 3 | `zzz_dup.zip`（声明 `alpha:sky_hopper`） | `event=pack.isolated detail=event=pack.reject reason=duplicate_definition_id id=alpha:sky_hopper owner=zip:alpha_craft.zip conflict=zip:zzz_dup.zip` |
| 4 | `big_model_craft.zip`（500 cubes / 3000 faces） | `event=pack.isolated pack=big_model_craft.zip detail=event=model.reject archive=big_model_craft.zip file=big.bbmodel reason=MODEL_TOO_MANY_FACES: 3000` |
| 5 | `big_texture_craft.zip`（4096×4096 IHDR） | `event=pack.isolated pack=big_texture_craft.zip detail=event=pack.reject reason=texture_invalid archive=big_texture_craft.zip file=bigtex.png detail=PNG dimensions out of bounds (4096x4096, max 2048)` |
| 6 | `symlink_craft.zip`（Unix symlink `0120000`） | `event=pack.isolated pack=symlink_craft.zip detail=event=pack.reject archive=symlink_craft.zip reason=UNSAFE_ARCHIVE: symbolic link entry models/link.bbmodel` |
| 6b | `executable_craft.zip`（`payload.class`） | `event=pack.isolated pack=executable_craft.zip detail=event=pack.reject archive=executable_craft.zip reason=EXECUTABLE_CONTENT_FORBIDDEN: payload.class` |

`Vehicle definitions reloaded: 3 definition(s), 8 pack asset(s), 0 removed, 7 error(s)`；合法的 `alpha:sky_hopper` 与内置定义全部保留，客户端 `manifest ... cacheHits=8 pendingDownload=0`（零资产变化）。

**旧快照保留**：把已加载的 `alpha_craft.zip` 覆写为损坏字节：

```text
[14:52:48] [Server thread/ERROR]: event=pack.isolated pack=alpha_craft.zip detail=event=pack.reject archive=alpha_craft.zip reason=ARCHIVE_INVALID: missing end of central directory
[14:52:48] [Server thread/INFO]: Vehicle definitions reloaded: 3 definition(s), 8 pack asset(s), 0 removed, 8 error(s), version 1796885568138
```

随后 `storestats alpha:sky_hopper` 返回 `instances=1 ... proxies=1`，客户端缓存与渲染绑定保持；恢复合法 `alpha_craft.zip` 后 reload 回到 `errors=7`，证明单包失败仅隔离该项且保留旧快照。

## 8. 场景 5：D13 删除包 + reload

删除 `beta_craft.zip`、`flymetothemcoo reload`：

```text
[15:01:51] [Server thread/INFO]: Vehicle definitions reloaded: 3 definition(s), 8 pack asset(s), 1 removed, 0 error(s), version 1796886111164
[15:01:51] [Server thread/INFO]: [d13] Purged removed definition(s) [beta:crimson_biplane]: dismounted=1, proxiesRemoved=1, instancesRemoved=1, craftSlotsCleared=1, unlocksRevoked=1, favoritesCleared=0
[15:01:51] [Server thread/INFO]: [packsync] reload player=Phase2Pilot removedDefs=1 deltaAssets=0 deltaBytes=0
```

```text
[15:01:51] [Render thread/INFO]: [modelcache] pruned stale disk blobs=3
[15:01:51] [Render thread/INFO]: [modelcache] manifest version=1796886111164 defs=3 assets=8 cacheHits=8 pendingDownload=0 prunedModels=1 prunedTextures=0
```

```text
>>> execute as Phase2Pilot run flymetothemcoo debug storestats "beta:crimson_biplane"
stats def=beta:crimson_biplane instances=0 craftSlots=0 unlocked=false proxies=0 mounted=false
```

- `ProxyRemovePayload(reason=D13)` 使客户端 `bindings` 从 2 降到 1；beta 模型与两组 beta lang 的 `.bin` 被裁剪（stale blobs=3），**共享纹理保留**（`prunedTextures=0`，其他 alpha 定义仍引用）。
- 缓存目录从 11 个 `.bin` 降为 8 个；零返还材料/经验；`favoritesCleared=0` 因为该测试 owner 未设置收藏（收藏清理路径由 `AssetDiffAndCleanupTest` 覆盖）。

### 8.1 D13 后重新投放同包（已知哈希不得残留）

D13 会同时剪掉客户端本地 blob；若服务端仍把已删除哈希视为“客户端已知”，日后同包重启会被错误跳过。最终代码在每次 Hello/重载时把服务端已知集合收缩到当前 Manifest 哈希集合，实测：

- 客户端磁盘仍有一份已被替换的 alpha lang 旧 blob（8 个哈希中 1 个已不在 Manifest）：服务端 `knownHashes=7 deltaAssets=1 deltaBytes=79`，只补发当前 lang，旧哈希被剔除。
- 重新放回 `beta_craft.zip` 并 reload：`deltaAssets=3 deltaBytes=38640`，只重新发送 beta 模型 + 2 个 beta lang；共享纹理因仍在 alpha Manifest 中**未重发**。

```text
[15:00:22] [Server thread/INFO]: [packsync] hello player=Phase2Pilot protocol=3 capabilities=13 knownHashes=7 serverAssets=8 deltaAssets=1 deltaBytes=79 manifestDeferred=false
[15:00:24] [Server thread/INFO]: [packsync] reload player=Phase2Pilot removedDefs=0 deltaAssets=3 deltaBytes=38640
[15:00:24] [Server thread/INFO]: [packsync] sent player=Phase2Pilot kind=model file=beta_crimson_biplane.bbmodel sha256=356988ec600ebb624e9d09b3047f67ee381d4f9f1e0a31f85413e347d3a60807 bytes=38479
[15:00:24] [Server thread/INFO]: [packsync] sent player=Phase2Pilot kind=lang file=zh_cn.json sha256=d8c97bd94ac5c6bbed61554c718116bead679ec6db2d518bcbe73e92a7225620 bytes=81
[15:00:24] [Server thread/INFO]: [packsync] sent player=Phase2Pilot kind=lang file=en_us.json sha256=e72d6d9c0cac3e6e358dee4259cab25c05cbeab39b9e1179d219f153e9827722 bytes=80
```

## 9. 场景 6：官方原版 26.2 客户端兼容

`Phase2Vanilla`（官方 Mojang 26.2，零 Fabric / 零 Mixin / 零 mods）在整个冷同步、热重连、负面包、D13 期间保持在线：

- 服务端 `ServerPlayNetworking.canSend` 隔离成立：`grep -c "packsync.*Phase2Vanilla"` = **0**，未向其发送 Manifest/Asset/HUD/GUI/Proxy 任何自定义 payload。
- 原版客户端日志除离线登录导致的 authlib/Realms `401` 常规提示外，**无** registry、payload、protocol 或 mod 相关错误；无断线。
- 服务端无 registry 条目注册（`no registry entries` 初始化日志），原版客户端正常游玩。

## 10. 附加：v3 客户端连接旧 v2 服务器的安全降级

使用旧产物启动协议 2 服务端（`25569`），v3 客户端连接后：

```text
[14:54:58] [Render thread/WARN]: event=protocol.disabled detail=server does not expose the v3 handshake (vanilla or v2 server) (vehicle C2S/GUI disabled; vanilla play continues)
[14:55:00] [Render thread/WARN]: event=protocol.legacy_server payload=proxy_config (discarded without executing v2 logic)
```

客户端在 3 次 1 Hz 探测后停止重试并禁用载具 C2S/GUI；旧服务端下发的 v2 `proxy_config` 由只丢弃接收器安全吞掉，连接未崩溃、原版游玩继续。

## 11. 实机截图

- 冷同步两架第三方载具同屏（`alpha:sky_hopper` 左 / `beta:crimson_biplane` 右，共用同一纹理哈希；客户端 `bindings=2`）：

![Phase 2 冷同步两架载具](phase2-two-vehicles-cold.png)

- D13 删除 `beta_craft.zip` 后只剩 alpha，客户端 `bindings=1`、共享纹理保留：

![Phase 2 D13 删除后](phase2-after-d13.png)

- 第三方包 lang 覆盖后的 HiOre 仓库 GUI（解析 `flymetothemcoo.vehicle.alpha_sky_hopper.name` → `阿尔法天跃者·改`；截图抓取时语言为 `zh_cn`）：

![Phase 2 第三方包 lang 覆盖](phase2-gui-pack-lang.png)

## 12. 清理与验收结论

- 通过 RCON `save-all flush` + `stop` 关闭两个验证服务端，终止全部客户端 JVM；
- 最终检查 `Get-Process java` 无输出；`netstat -ano | grep -E "2556[5-9]|2557[5-9]" | grep LISTEN` 无输出；
- 所有临时文件位于 `build/phase2-verify/`（gitignored）。

对照 `VEHICLE_PACK_SPEC.md` §10.2：

- [x] `pack_format=1` / `schema_version=3` 第三方包解析、单包隔离与旧快照保留；
- [x] Manifest 资产按 SHA-256 去重；`AssetDataPayload` 无定义绑定，共享纹理只传一次；
- [x] 客户端 `serverCacheKey` 隔离缓存、SHA-256 校验、断线清理、热重连零差量；
- [x] 每玩家 256 KiB/2 资产、全服 1 MiB/tick 轮转与 100 玩家无饥饿（JUnit）；
- [x] 六类负面包 + 重复 ID 实测拒绝，合法包保持可用；
- [x] D13 删除实例/代理/制造槽/解锁并裁剪客户端缓存，零返还；
- [x] 官方 Vanilla 26.2 客户端零 payload / registry / protocol 错误；
- [x] `standaloneJar check` 全绿、`docsCheck OK`。