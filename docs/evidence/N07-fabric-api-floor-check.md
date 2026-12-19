# N-07 fabric-api 最低版本下限真实兼容验证（2026-12-19）

## 1. 结论

**情况 A：`fabric-api 0.153.0+26.2` 100% 包含本项目编译产物引用的全部 Fabric API 符号。**

- 核验 `flymetothemcoo-adapter-262` main + client 共 **286 个 class 文件**；
- 扫描出 **45 个** `net/fabricmc/fabric/api/*` 类型引用；
- 扫描出 **40 条**成员签名引用（**25 个方法 + 15 个字段**）；
- 缺失类型：**0**；缺失成员：**0**。

因此保留 `fabric.mod.json`、`flymetothemcoo-adapter-262/build.gradle`（`verifyReleaseJar`）与 `README.md` 中的 `>=0.153.0+26.2` 声明，不收紧下限，继续维持对旧 26.2 生存服的兼容性。

## 2. 验证对象与来源

| 项 | 值 |
| :--- | :--- |
| Fabric Maven 坐标 | `net.fabricmc.fabric-api:fabric-api:0.153.0+26.2` |
| 来源 URL | `https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.153.0+26.2/fabric-api-0.153.0+26.2.jar` |
| 聚合 JAR 大小 | 2,513,721 bytes |
| 聚合 JAR SHA-256 | `2778426182035cc9923804b24a44a4a1fba9a2c01775fe0e187ecdc92a170b40` |
| 嵌套模块 JAR | **43 个**（`META-INF/jars/*.jar`，含 `fabric-sound-api-v1`、`fabric-networking-api-v1`、`fabric-resource-loader-v0/v1`、`fabric-rendering-v1` 等） |
| 项目编译产物 | `flymetothemcoo-adapter-262/build/classes/java/main`（139 个）+ `.../client`（147 个） |

## 3. 验证方法（字节码符号级）

1. 从 Fabric Maven 下载 `fabric-api-0.153.0+26.2.jar`，解压全部 43 个嵌套模块 JAR 到 `build/n07-check/extracted-0.1530/META-INF/jars/`；
2. 编写一次性 Python 常量池解析器 `build/n07-check/verify_fabric_api_refs.py`，逐一解析项目的 286 个 class 文件：
   - 提取 `CONSTANT_Class` 与 Signature/descriptor 中所有 `net/fabricmc/fabric/api/*` 类型；
   - 提取 `CONSTANT_Fieldref` / `CONSTANT_Methodref` / `CONSTANT_InterfaceMethodref` 的 owner + 成员名 + 描述符；
3. 解析 0.153.0 全部嵌套 JAR 的 class 文件，建立“类 → 字段/方法签名 + 父类/接口”索引；
4. 对每条引用逐个核验：类必须存在；成员必须在 owner 类或其父类/接口链中以相同名称 + 描述符存在；
5. 输出 `build/n07-check/refs-check-0.1530.json`，退出码 0 表示全部命中。

复跑命令：

```bash
python build/n07-check/verify_fabric_api_refs.py
```

## 4. 类型引用核验表（45 个，全部存在）

| # | Fabric API 类型 | 0.153.0+26.2 |
| ---: | :--- | :--- |
| 1 | `net/fabricmc/fabric/api/client/command/v2/ClientCommandRegistrationCallback` | 存在 |
| 2 | `net/fabricmc/fabric/api/client/command/v2/ClientCommands` | 存在 |
| 3 | `net/fabricmc/fabric/api/client/command/v2/FabricClientCommandSource` | 存在 |
| 4 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLevelEvents` | 存在 |
| 5 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLevelEvents$AfterClientLevelChange` | 存在 |
| 6 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents` | 存在 |
| 7 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents$EndTick` | 存在 |
| 8 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents$StartTick` | 存在 |
| 9 | `net/fabricmc/fabric/api/client/keymapping/v1/KeyMappingHelper` | 存在 |
| 10 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents` | 存在 |
| 11 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents$Disconnect` | 存在 |
| 12 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents$Join` | 存在 |
| 13 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking` | 存在 |
| 14 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$Context` | 存在 |
| 15 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$PlayPayloadHandler` | 存在 |
| 16 | `net/fabricmc/fabric/api/client/rendering/v1/PictureInPictureRendererRegistry` | 存在 |
| 17 | `net/fabricmc/fabric/api/client/rendering/v1/PictureInPictureRendererRegistry$Context` | 存在 |
| 18 | `net/fabricmc/fabric/api/client/rendering/v1/PictureInPictureRendererRegistry$Factory` | 存在 |
| 19 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElement` | 存在 |
| 20 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | 存在 |
| 21 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | 存在 |
| 22 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeExtract` | 存在 |
| 23 | `net/fabricmc/fabric/api/command/v2/CommandRegistrationCallback` | 存在 |
| 24 | `net/fabricmc/fabric/api/entity/event/v1/ServerLivingEntityEvents` | 存在 |
| 25 | `net/fabricmc/fabric/api/entity/event/v1/ServerLivingEntityEvents$AllowDamage` | 存在 |
| 26 | `net/fabricmc/fabric/api/event/Event` | 存在 |
| 27 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents` | 存在 |
| 28 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents$ServerStopped` | 存在 |
| 29 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents` | 存在 |
| 30 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents$EndTick` | 存在 |
| 31 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents$StartTick` | 存在 |
| 32 | `net/fabricmc/fabric/api/event/player/UseEntityCallback` | 存在 |
| 33 | `net/fabricmc/fabric/api/networking/v1/EntityTrackingEvents` | 存在 |
| 34 | `net/fabricmc/fabric/api/networking/v1/EntityTrackingEvents$StartTracking` | 存在 |
| 35 | `net/fabricmc/fabric/api/networking/v1/EntityTrackingEvents$StopTracking` | 存在 |
| 36 | `net/fabricmc/fabric/api/networking/v1/PacketSender` | 存在 |
| 37 | `net/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry` | 存在 |
| 38 | `net/fabricmc/fabric/api/networking/v1/PlayerLookup` | 存在 |
| 39 | `net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents` | 存在 |
| 40 | `net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents$Disconnect` | 存在 |
| 41 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking` | 存在 |
| 42 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context` | 存在 |
| 43 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$PlayPayloadHandler` | 存在 |
| 44 | `net/fabricmc/fabric/api/resource/v1/ResourceLoader` | 存在 |
| 45 | `net/fabricmc/fabric/api/resource/v1/reloader/SimpleReloadListener` | 存在 |

## 5. 成员签名核验表（40 条：25 方法 + 15 字段，全部存在）

| # | owner | 成员 | 描述符 | 种类 | 0.153.0+26.2 |
| ---: | :--- | :--- | :--- | :--- | :--- |
| 1 | `net/fabricmc/fabric/api/client/command/v2/ClientCommandRegistrationCallback` | `EVENT` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 2 | `net/fabricmc/fabric/api/client/command/v2/ClientCommands` | `argument` | `(Ljava/lang/String;Lcom/mojang/brigadier/arguments/ArgumentType;)Lcom/mojang/brigadier/builder/RequiredArgumentBuilder;` | 方法 | 存在 |
| 3 | `net/fabricmc/fabric/api/client/command/v2/ClientCommands` | `literal` | `(Ljava/lang/String;)Lcom/mojang/brigadier/builder/LiteralArgumentBuilder;` | 方法 | 存在 |
| 4 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLevelEvents` | `AFTER_CLIENT_LEVEL_CHANGE` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 5 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents` | `END_CLIENT_TICK` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 6 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents` | `START_CLIENT_TICK` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 7 | `net/fabricmc/fabric/api/client/keymapping/v1/KeyMappingHelper` | `getBoundKeyOf` | `(Lnet/minecraft/client/KeyMapping;)Lcom/mojang/blaze3d/platform/InputConstants$Key;` | 方法 | 存在 |
| 8 | `net/fabricmc/fabric/api/client/keymapping/v1/KeyMappingHelper` | `registerKeyMapping` | `(Lnet/minecraft/client/KeyMapping;)Lnet/minecraft/client/KeyMapping;` | 方法 | 存在 |
| 9 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents` | `DISCONNECT` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 10 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents` | `JOIN` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 11 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking` | `canSend` | `(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;)Z` | 方法 | 存在 |
| 12 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking` | `registerGlobalReceiver` | `(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;Lnet/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$PlayPayloadHandler;)Z` | 方法 | 存在 |
| 13 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking` | `send` | `(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V` | 方法 | 存在 |
| 14 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$Context` | `client` | `()Lnet/minecraft/client/Minecraft;` | 方法 | 存在 |
| 15 | `net/fabricmc/fabric/api/client/rendering/v1/PictureInPictureRendererRegistry` | `register` | `(Lnet/fabricmc/fabric/api/client/rendering/v1/PictureInPictureRendererRegistry$Factory;)V` | 方法 | 存在 |
| 16 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | `addLast` | `(Lnet/minecraft/resources/Identifier;Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElement;)V` | 方法 | 存在 |
| 17 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | `beforeExtract` | `(Lnet/minecraft/client/gui/screens/Screen;)Lnet/fabricmc/fabric/api/event/Event;` | 方法 | 存在 |
| 18 | `net/fabricmc/fabric/api/command/v2/CommandRegistrationCallback` | `EVENT` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 19 | `net/fabricmc/fabric/api/entity/event/v1/ServerLivingEntityEvents` | `ALLOW_DAMAGE` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 20 | `net/fabricmc/fabric/api/event/Event` | `register` | `(Ljava/lang/Object;)V` | 方法 | 存在 |
| 21 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents` | `SERVER_STOPPED` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 22 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents` | `END_SERVER_TICK` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 23 | `net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents` | `START_SERVER_TICK` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 24 | `net/fabricmc/fabric/api/event/player/UseEntityCallback` | `EVENT` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 25 | `net/fabricmc/fabric/api/networking/v1/EntityTrackingEvents` | `START_TRACKING` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 26 | `net/fabricmc/fabric/api/networking/v1/EntityTrackingEvents` | `STOP_TRACKING` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 27 | `net/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry` | `clientboundPlay` | `()Lnet/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry;` | 方法 | 存在 |
| 28 | `net/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry` | `register` | `(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;Lnet/minecraft/network/codec/StreamCodec;)Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$TypeAndCodec;` | 方法 | 存在 |
| 29 | `net/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry` | `registerLarge` | `(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;Lnet/minecraft/network/codec/StreamCodec;I)Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$TypeAndCodec;` | 方法 | 存在 |
| 30 | `net/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry` | `serverboundPlay` | `()Lnet/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry;` | 方法 | 存在 |
| 31 | `net/fabricmc/fabric/api/networking/v1/PlayerLookup` | `tracking` | `(Lnet/minecraft/world/entity/Entity;)Ljava/util/Collection;` | 方法 | 存在 |
| 32 | `net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents` | `DISCONNECT` | `Lnet/fabricmc/fabric/api/event/Event;` | 字段 | 存在 |
| 33 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking` | `canSend` | `(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;)Z` | 方法 | 存在 |
| 34 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking` | `registerGlobalReceiver` | `(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$Type;Lnet/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$PlayPayloadHandler;)Z` | 方法 | 存在 |
| 35 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking` | `send` | `(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V` | 方法 | 存在 |
| 36 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context` | `player` | `()Lnet/minecraft/server/level/ServerPlayer;` | 方法 | 存在 |
| 37 | `net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$Context` | `server` | `()Lnet/minecraft/server/MinecraftServer;` | 方法 | 存在 |
| 38 | `net/fabricmc/fabric/api/resource/v1/ResourceLoader` | `get` | `(Lnet/minecraft/server/packs/PackType;)Lnet/fabricmc/fabric/api/resource/v1/ResourceLoader;` | 方法 | 存在 |
| 39 | `net/fabricmc/fabric/api/resource/v1/ResourceLoader` | `registerReloadListener` | `(Lnet/minecraft/resources/Identifier;Lnet/minecraft/server/packs/resources/PreparableReloadListener;)V` | 方法 | 存在 |
| 40 | `net/fabricmc/fabric/api/resource/v1/reloader/SimpleReloadListener` | `<init>` | `()V` | 方法 | 存在 |

## 6. 补充说明

- `net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance` 在源码中仅用于 Javadoc `{@link}` 引用（`DynamicOggSoundInstance` 实际实现 `TickableSoundInstance`），javac 不生成字节码依赖，因此不在上述 45 个类型清单内；该类型本身在 0.153.0+26.2 的 `fabric-sound-api-v1-2.0.5+11a26f319e.jar` 中存在。
- 本次核验为**符号存在性**验证（类 + 字段/方法名 + 描述符 + 继承链），不替代 0.153.0 运行期行为回归；编译基线仍为 `0.161.0+26.2`（`gradle.properties` 的 `fabric_version` 未改动）。
