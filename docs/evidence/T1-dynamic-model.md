# T1 验证证据：单代理类型多模型动态渲染绑定（2026-12-09）

## 1. 测试环境与版本

- **游戏与平台**：Minecraft Java Edition **26.2**，Fabric Loader **0.19.3**，Fabric API **0.161.0+26.2**，Java **25**
- **客户端渲染环境**：Iris `1.11.4+mc26.2`（NVIDIA GeForce RTX 3060 / OpenGL 3.3.0）
- **基线版本**：`26.12.5+26.2`（`gradle.properties`）
- **测试端配置**：
  - 专用服务端：`:flymetothemcoo-adapter-262:runServer`（`127.0.0.1:25565`，RCON `127.0.0.1:25575`）
  - 装 mod 客户端：`T1Pilot`（`:flymetothemcoo-adapter-262:runClient`，启用 `-Dflymetothemcoo.t1probe=true` 与 GPU `Screenshot.takeScreenshot`）
  - 纯净原版客户端：`T1Vanilla`（官方 Mojang 26.2 `minecraft-client.jar` + 89 个原版依赖 jar，零 Fabric Loader / 零 Mixin / 零 FlyMe）

---

## 2. 核心设计改动

1. **纯 Java 绑定状态管理（`flymetothemcoo-core`）**：
   - 新增 `ProxyModelRegistry`（`bind` / `unbind` / `clear` / `get` / `definitionOf` / `isBound` / `size` / `snapshot` / `resolveModelFile` / `isSafeModelFileName`），统一维护 `entityId ↔ (definitionId, modelFile)` 映射、路径安全校验与未就绪回退策略。
2. **服务端动态同步与清理（`flymetothemcoo-adapter-262` `main`）**：
   - `VehicleNetworking`：`ProxyConfigPayload` 新增 `String modelFile`，并新增 `ProxyRemovePayload(int entityId)`（`flymetothemcoo:proxy_remove`）。
   - `VehicleRuntime`：`buildConfigPayload()` 下发 `definition.modelFile()`。
   - `VehicleRuntimeRegistry`：绑定 `EntityTrackingEvents.STOP_TRACKING` 与 `despawn`/`storeVehicle` 的 `notifyRemoved(Entity)`，全路径严格通过 `ServerPlayNetworking.canSend` 隔离原版客户端。
   - `ProxyEntityController`：新增 `/flymetothemcoo proxy def <definitionId>` 与 `/flymetothemcoo store` 验证子命令。
3. **客户端按实例动态解析与回退（`flymetothemcoo-adapter-262` `client`）**：
   - 移除 `FlyMeToTheMcooClient` 与 `ProxyModelRenderer` 中 `HAPPY_GHAST -> bamboo_hopper.bbmodel`、`MINECART -> biplane.bbmodel` 的硬编码构造函数参数。
   - `ClientProxyStateRegistry` 嵌入 `ProxyModelRegistry` 并监听 `ProxyRemovePayload`；`ProxyModelRenderer` 渲染时通过 `ClientProxyStateRegistry.resolveModelId(entity)` 动态查询对应模型，结合 `ClientModelCache` 与 `BBModelLoader`（含 `MISSING` 防刷屏回退），映射未到或模型不可用时安全回退原版代理渲染。

---

## 3. 单元测试与构建验证

运行 `./gradlew check --console=plain`（含 `:docsCheck`、`:flymetothemcoo-core:test`、`:flymetothemcoo-adapter-262:test`）：

- **`ProxyModelRegistryTest`**（4 个测试用例）：
  - 同一代理类型绑定多个不同定义（`bamboo_hopper` + `biplane`）；
  - 同 `entityId` 覆盖更新绑定；
  - `unbind` / `clear` 后安全回退；
  - 模型不可用或非安全路径（`isSafeModelFileName`）时安全回退。

---

## 4. 双端同屏渲染、移除清理与原版隔离实机证据

### 4.1 双端入服与同世界同代理多模型召唤

清理 `run/world/dimensions/minecraft/overworld/entities` 与 `data/flymetothemcoo` 后启动干净服务端（`Done (0.468s)!`），`T1Vanilla` 与 `T1Pilot` 依次连入同一世界后通过 RCON 并排召唤两架同用 `minecraft:happy_ghast` 代理的不同 `AIR` 载具：

```text
> execute as T1Pilot at T1Pilot run flymetothemcoo proxy def bamboo_hopper
Summoned flymetothemcoo:bamboo_hopper (entityId=78, model=bamboo_hopper.bbmodel, aabb=3.00x1.50x3.00).
> execute as T1Vanilla at T1Vanilla run flymetothemcoo proxy def biplane
Summoned flymetothemcoo:biplane (entityId=79, model=biplane.bbmodel, aabb=1.75x0.85x1.75).
```

服务端查询两具 `flymetothemcoo:proxy` 实体 NBT 均满足隔离约束（幼年快乐恶魂 + 红色发光队列）：

- `entityId=78`（`flymetothemcoo:bamboo_hopper`）：`Age: -32768`, `Glowing: 1b`, `NoAI: 1b`, `NoGravity: 1b`, `Silent: 1b`, `Invulnerable: 1b`, `PersistenceRequired: 1b`, `Tags` 含 `flymetothemcoo:type:air`。
- `entityId=79`（`flymetothemcoo:biplane`）：`Age: -32768`, `Glowing: 1b`, `NoAI: 1b`, `NoGravity: 1b`, `Silent: 1b`, `Invulnerable: 1b`, `PersistenceRequired: 1b`, `Tags` 含 `flymetothemcoo:type:air`。
- 计分板队伍 `team list` 包含 `[flymetothemcoo_air]`。

### 4.2 装 mod 客户端动态绑定日志与双机型同屏截图

`T1Pilot`（Spectator 视角）成功动态加载两份模型并捕获 `[t1probe]` 日志与同屏渲染截图：

```text
[22:29:14] [Render thread/INFO] (flymetothemcoo/bbmodel) Loaded .bbmodel flymetothemcoo:objects/bamboo_hopper.bbmodel (58 objects, 1 textures)
[22:29:14] [Render thread/INFO] (flymetothemcoo/bbmodel) Loaded .bbmodel flymetothemcoo:objects/biplane.bbmodel (9 objects, 1 textures)
[22:29:15] [Render thread/INFO] (flymetothemcoo/t1probe) [t1probe] BOUND entityId=78 type=happy_ghast def=flymetothemcoo:bamboo_hopper modelId=flymetothemcoo:objects/bamboo_hopper.bbmodel objects=58
[22:29:15] [Render thread/INFO] (flymetothemcoo/t1probe) [t1probe] BOUND entityId=79 type=happy_ghast def=flymetothemcoo:biplane modelId=flymetothemcoo:objects/biplane.bbmodel objects=9
[22:29:16] [Render thread/INFO] (flymetothemcoo/t1probe) [t1probe] saved screenshot d:\WorkSpace\FlyMetotheMcoo\docs\evidence\t1-two-air-models.png
```

![同用 HappyGhast 代理的 bamboo_hopper（左）与 biplane（右）同屏动态渲染](t1-two-air-models.png)

### 4.3 收纳移除与 `ProxyRemovePayload` 清理验证

执行 `execute as T1Vanilla at T1Vanilla run flymetothemcoo store` 收纳 `biplane` 后，服务端向追踪者下发 `ProxyRemovePayload(79)`，`T1Pilot` 立即清理对应绑定并保留 `bamboo_hopper`：

```text
[22:29:33] [Server thread/INFO] (Minecraft) [T1Vanilla: Stored flymetothemcoo:biplane]
[22:29:34] [Render thread/INFO] (flymetothemcoo/t1probe) [t1probe] AFTER_REMOVE remainingCount=1 entityId=78 def=flymetothemcoo:bamboo_hopper modelId=flymetothemcoo:objects/bamboo_hopper.bbmodel
[22:29:34] [Render thread/INFO] (flymetothemcoo/t1probe) [t1probe] saved screenshot d:\WorkSpace\FlyMetotheMcoo\docs\evidence\t1-after-remove.png
```

![收纳 biplane 后仅保留 bamboo_hopper 且移除映射无残留](t1-after-remove.png)

### 4.4 纯净原版 26.2 客户端零污染与兼容性结论

- 服务端初始化日志：`Fly Me to the Mcoo protocol 2 initialized (2 vehicle definitions; no registry entries).` 与 `Proxy controller registered (unified adapter, owner-only, glowing teams, no registry entries).`。
- 原版 26.2 客户端 `T1Vanilla` 全程正常收包运行（仅存在离线账号 401 authlib 与原版 `minecraft:entity.salmon.ambient` 空音效警告），零同步 registry 报错、零自定义 payload 下发与协议异常断线。
