# Aerobatics 机身轴与原版客户端联调

2026-12-12。本地 Fly 构建 `26.37.69+26.2.aerobatics.2` 基于上游提交 `1f28b5d4690303a34591c3c208a20d9030432e48`。

## 问题和实现

原三轴输入对世界欧拉角逐轴累加，固定翼俯仰限制在 ±75°。同时，公开相机句柄原先只支持姿态跟随。

- 服务端与客户端额外协商机身轴能力后，固定翼使用四元数按机翼和机身方向施加旋转。沿用 `v4/control_axes` 包布局、驾驶权验证和原版实体代理。姿态回放对跨 ±180° 和接近垂直的角度衔接做了处理。
- 公开相机句柄允许胜出的控制提供方提交第三人称位置偏移和视线俯仰。客户端按合成镜头方向做遮挡检查。纯原版连接继续沿用默认实体和能力门控。

## 验证记录

- Fly 的 `docsCheck`、纯 API 构件检查、standalone 构件检查和 50 个选定的飞行求解、输入兼容及姿态回放用例通过。
- 装有 Fly 联调版与 Aerobatics 1.0.3 的本地集成服完成一次约 364.7° 固定翼回环。另测了侧倾后的机翼轴俯仰、旋翼视线俯仰和镜头偏移避障。
- 单独运行 Minecraft 26.2 专用服务器（Fabric Loader 0.19.3、Fabric API 0.159.0+26.2、Fly 联调版，无 HiOre）。官方 Mojang 26.2 客户端通过 `net.minecraft.client.main.Main` 启动，客户端目录无 `mods`，类路径无 Fabric 或 Mixin。测试只经本机回环地址连接，使用临时离线身份和测试载具包。

专用服日志节选

```text
[14:15:34] [main/INFO]: Loading Minecraft 26.2 with Fabric Loader 0.19.3
    - flymetothemcoo 26.37.69+26.2.aerobatics.2
[14:15:41] [Server thread/INFO]: Done (0.354s)! For help, type "help"
[14:15:53] [Server thread/INFO]: VanillaProbe joined the game
[14:15:53] [Server thread/INFO]: Summoned aerobatics:airplane (entityId=2, model=test_airplane.bbmodel, aabb=1.80x0.85x1.80).
[14:15:53] [Server thread/INFO]: VanillaProbe has the following entity data: "minecraft:happy_ghast"
```

服务器在连接成功后通过测试指令为该玩家生成并挂载飞机。读取原版玩家的 `RootVehicle.Entity.id` 得到 `minecraft:happy_ghast`。本次覆盖实际进服和代理骑乘。载具定制模型、仪表和机身轴操纵属于装有相应 Mod 的客户端功能。
