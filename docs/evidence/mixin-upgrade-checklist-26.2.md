# MC 26.2 Mixin 与内部 API 升级回归清单

> 基线：Minecraft 26.2 / Fabric Loader 0.19.3 / FlyMeToTheMcoo `26.65.127+26.2`。
> 自动化守卫：`flymetothemcoo-adapter-262/src/test/java/dev/flymetothemcoo/adapter262/MixinUpgradeContractTest.java`。
> 本清单同时覆盖 23 个 Mixin、35 处注入/Accessor、1 个反射桥（`GuiRenderStateAccess`）与 3 条 AccessWidener 成员。

## 1. Mixin 全量清单（23 个 / 35 处）

脆弱度定义：**高** = 依赖 private/内部方法、深层调用链或精确的重载/序号；**中** = 方法签名稳定但注入点受实现细节影响；**低** = 公开/低频方法，升级通常不受影响。

| # | Mixin | 侧 | 注入/访问点 | 目标类与方法 | 脆弱度 |
| ---: | :--- | :--- | :---: | :--- | :--- |
| 1 | `ChunkMapMixin` | main | 1 × `@ModifyVariable` | `ChunkMap.addEntity(Entity)`（`STORE ordinal=0`） | 中 |
| 2 | `EntityDimensionsMixin` | main | 2 × `@Inject` + `@Shadow` | `Entity.getDimensions(Pose)`、`Entity.positionRider(Entity, Entity$MoveFunction)`；`setRot(float,float)`、`onGround` | 高 |
| 3 | `EntityRenderDistanceMixin` | main | 1 × `@Inject` | `Entity.shouldRenderAtSqrDistance(double)` | 低 |
| 4 | `HappyGhastSoundMixin` | main | 2 × `@Redirect` | `HappyGhast.addPassenger(Entity)`、`removePassenger(Entity)` → `Level.playSound(...)` | 高 |
| 5 | `LivingEntityDimensionsMixin` | main | 1 × `@Inject` | `LivingEntity.getDimensions(Pose)`（final 覆写） | 中 |
| 6 | `LivingEntityDismountMixin` | main | 1 × `@Redirect` | `LivingEntity.dismountVehicle(Entity)` → `Entity.getDismountLocationForPassenger` | 高 |
| 7 | `LivingEntityDamageMixin` | main | 1 × `@Inject` | `LivingEntity.hurtServer(ServerLevel, DamageSource, float)` | 中 |
| 8 | `LivingEntitySpearMixin` | main | 1 × `@Redirect` | `LivingEntity.stabAttack(EquipmentSlot, Entity, float, boolean, boolean, boolean)` → `Entity.isPassenger` | 中高 |
| 9 | `PlayerMixin` | main | 1 × `@Inject` + 1 × `@ModifyArg` | `Player.wantsToStopRiding()`、`Player.updatePlayerPose()`（`setPose`） | 中 |
| 10 | `VehicleEntityDamageMixin` | main | 1 × `@Inject` | `VehicleEntity.hurtServer(ServerLevel, DamageSource, float)` | 中 |
| 11 | `CameraMixin` | client | 5 × `@Inject`/`@Redirect` + 大量 `@Shadow` | `Camera.alignWithEntity(float)`（HEAD、`getMaxZoom` INVOKE、`move` ordinal=0、TAIL）、`Camera.update(DeltaTracker)`（TAIL）；阴影 `rotation/forwards/up/left/matrixPropertiesDirty/entity/level/position/cullFrustum`、`calculateFov/getMaxZoom/setRotation/setPosition/move/isDetached/xRot/yRot/getCameraEntityPartialTicks/getViewRotationMatrix/createProjectionMatrixForCulling` | 高 |
| 12 | `EntityInterpolationMixin` | client | 1 × `@Inject` | `Entity.moveOrInterpolateTo(Optional<Vec3>, Optional<Float>, Optional<Float>)` | 中 |
| 13 | `EntityMoveMixin` | client | 1 × `@Inject` | `Entity.move(MoverType, Vec3)` | 中 |
| 14 | `EntityOldPosMixin` | client | 1 × `@Inject` | `Entity.setOldPosAndRot()` | 中 |
| 15 | `GameRendererMixin` | client | 1 × `@Inject` + 1 × `@ModifyArgs` | `GameRenderer.renderLevel(DeltaTracker)`（HEAD）、`bobHurt(CameraRenderState, PoseStack)` | 高 |
| 16 | `HudMixin` | client | 2 × `@Inject` | `Hud.extractCrosshair(GuiGraphicsExtractor, DeltaTracker)`（HEAD/RETURN） | 中 |
| 17 | `HudOverlayMessageMixin` | client | 1 × `@ModifyVariable` | `Hud.setOverlayMessage(Component, boolean)` | 低 |
| 18 | `KeyMappingClickCountAccessor` | client | 2 × `@Accessor` | `KeyMapping.clickCount`（int，读/写） | 低 |
| 19 | `LivingEntityRendererMixin` | client | 2 × `@Inject` | `LivingEntityRenderer.extractRenderState(LivingEntity, LivingEntityRenderState, float)`、`setupRotations(LivingEntityRenderState, PoseStack, float, float)` | 高 |
| 20 | `LivingEntityRenderStateMixin` | client | 0（接口实现） | `LivingEntityRenderState` 增加 `@Unique` 姿态字段 | 低 |
| 21 | `LocalPlayerMixin` | client | 2 × `@Inject` | `LocalPlayer.getViewYRot(float)`、`LocalPlayer.isCrouching()` | 中 |
| 22 | `MouseHandlerMixin` | client | 1 × `@Inject` | `MouseHandler.turnPlayer(double)`；阴影 `accumulatedDX/accumulatedDY` | 低 |
| 23 | `PilotKeyDispatchMixin` | client | 2 × `@Inject` | `KeyMapping.click(InputConstants$Key)`、`KeyMapping.set(InputConstants$Key, boolean)`；阴影 `forAllKeyMappings` | 中高 |

**统计**：23 个 Mixin 类（main 10 + client 13），35 处注入/Accessor（main 13 + client 22，其中 `KeyMappingClickCountAccessor` 的读写两个 `@Accessor` 各计 1 处）。`MixinUpgradeContractTest#mixinInventoryMatchesDocumentedCounts` 会在数量变化时立即失败。

## 2. 反射桥与 AccessWidener

### 2.1 `GuiRenderStateAccess`（唯一反射桥）

位置：`flymetothemcoo-adapter-262/src/client/java/dev/flymetothemcoo/adapter262/client/gui/preview/GuiRenderStateAccess.java`。

| 反射目标 | 期望 | 失败策略 |
| :--- | :--- | :--- |
| `GuiGraphicsExtractor#guiRenderState` | private field，类型 `net.minecraft.client.renderer.state.gui.GuiRenderState` | fail-closed：模型预览回退占位，不抛异常 |
| `GuiGraphicsExtractor#scissorStack` | private field，类型 `GuiGraphicsExtractor$ScissorStack` | fail-closed |
| `GuiGraphicsExtractor$ScissorStack#peek()` | public，返回 `ScreenRectangle` | fail-closed，日志限一次 |

`MixinUpgradeContractTest#guiRenderStateReflectionPointsExist` 直接通过 `Class.forName(..., false, loader)` 校验上述字段/方法，绝不初始化 GUI 类。

### 2.2 AccessWidener 三条成员

文件：`flymetothemcoo-adapter-262/src/main/resources/flymetothemcoo.accesswidener`。

| 成员 | 描述符 | 用途 |
| :--- | :--- | :--- |
| `RenderType.create(String, RenderSetup)` | `(Ljava/lang/String;Lnet/minecraft/client/renderer/rendertype/RenderSetup;)Lnet/minecraft/client/renderer/rendertype/RenderType;` | 附加灯光/光束渲染管线 |
| `RenderPipelines.MATRICES_FOG_SNIPPET` | `Lcom/mojang/blaze3d/pipeline/RenderPipeline$Snippet;` | 复用原版矩阵/雾 snippet |
| `RenderPipelines.register(RenderPipeline)` | `(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)Lcom/mojang/blaze3d/pipeline/RenderPipeline;` | 注册自定义管线 |

`MixinUpgradeContractTest#accessWidenerMembersExist` 同时校验文件恰有 3 条 `accessible` 成员，且成员在 26.2 类路径上真实存在。

## 3. 升级 MC 26.3 / 新建 `adapter-<ver>` 检查表

### 第一步：自动化单测前置（必须全绿再进入实机）

1. `./gradlew :flymetothemcoo-adapter-262:test --tests "*MixinUpgradeContractTest"`：23/35 清单、目标签名、JSON 注册、反射点与 3 条 AccessWidener 全部通过。
2. `./gradlew build`：`-Xlint:all -classfile -Werror` 零警告，`verifyReleaseJar`/`verifyApiJar` 通过。
3. 若第 1 步失败：按失败项逐条核对新版 `javap -p` 签名；**禁止**先改测试期望来“通过”升级，必须先确认新版本的真实 API。

### 第二步：高危 Top 5 人工复核

| 优先级 | 区域 | 复核内容 |
| ---: | :--- | :--- |
| 1 | `CameraMixin` | `Camera.alignWithEntity(float)` 的调用顺序、`getMaxZoom/move` 重载与 `ordinal=0`、`update(DeltaTracker)` 的 TAIL 时机 |
| 2 | `GameRendererMixin` | `renderLevel(DeltaTracker)` 参数、`bobHurt(CameraRenderState, PoseStack)` 的 INVOKE 描述符 |
| 3 | `EntityDimensionsMixin` | `positionRider(Entity, Entity$MoveFunction)` 是否仍为 protected 重载；座位 `SeatTransform` 输入输出单位 |
| 4 | `LivingEntityDismountMixin` | `dismountVehicle(Entity)` 的 private 可见性、`getDismountLocationForPassenger` 重定向目标 |
| 5 | `LivingEntityRendererMixin` | `extractRenderState`/`setupRotations` 的泛型擦除签名与 TAIL 调用链 |

### 第三步：`runClient` 最小 8 项实机冒烟

1. **启动与渲染**：进入单人世界/服务器无 Mixin 崩溃；代理模型、纹理、LOD 正常。
2. **相机**：AIR 第一/第三人称、座舱偏移、第三人称碰撞回拉正常；GROUND 车身姿态与相机无抖动。
3. **地面驾驶**：WASD、轮式转向、漂移、手刹、悬挂/台阶，无穿墙或卡死。
4. **直升机**：总距、俯仰/滚转/偏航、`rotor_status` 遥测与 HUD 正常。
5. **飞船**：起降程序 0–7 阶段、`ship_program` 下行、撞墙 `ship_throttle_cut` 正常。
6. **上下车**：Shift/R 键提示、下机位置、`dismount` 通道与服务端校验正常。
7. **执行器与 HUD**：门/灯光/起落架、`actuatorFlags` 遥测、HUD 数据刷新正常。
8. **持久化/重连**：退出重进、代理丢失/实例丢失自愈、`.bak` 生成且未被覆盖；日志无 `event=store.corrupt_root`。

> 实机证据建议保存到 `docs/evidence/`，并记录 MC 版本、Loader 版本、mod 版本、测试日期与关键日志事件。
