# T4-G6 验证证据：双端打包、HiOre 服务端隔离与 GPL/LGPL 合规（2026-12-10）

## 1. 测试环境与版本

- **游戏与平台**：Minecraft Java Edition **26.2**，Fabric Loader **0.19.3**，Fabric API **0.161.0+26.2**，Java **25**
- **基线版本**：`26.13.5+26.2`（`gradle.properties`）
- **HiOre**：`dev.hiore:hiore-adapter-262:26.45.52+26.2`，客户端独立 jar：
  `D:\WorkSpace\HiOre\hiore-adapter-262\build\libs\hiore-26.45.52+26.2-standalone.jar`
- **最终产物**：`flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.13.5+26.2-standalone.jar`
- **独立运行目录**：全部位于 `build/t4-verify/`（gitignored）
  - 服务端：`build/t4-verify/server/`（官方 Mojang server jar + 解压出的 39 个官方 libraries + Fabric Loader 0.19.3 + Fabric API + standalone jar，无 HiOre）
  - 原版客户端：`build/t4-verify/client-vanilla/`（官方 Mojang client jar + 官方 libraries，零 Fabric/Mixin/mods）
  - Fabric 客户端无 HiOre：`build/t4-verify/client-fabric-nohiore/`
  - Fabric 客户端含 HiOre：`build/t4-verify/client-fabric-hiore/`

## 2. 代码与配置改动

1. **`fabric.mod.json`**：`depends` 移除 `"hiore": "*"`；新增
   `"recommends": { "hiore": ">=26.45.52+26.2" }`。专用服务器不再因缺少客户端 GUI 库拒绝启动。
2. **`build.gradle`**：
   - 删除 5 个 `include "dev.hiore:hiore-*"`，保留 `implementation` 供编译与开发运行；
   - 保留 `include "org.mariuszgromada.math:MathParser.org-mXparser:5.2.1"`；
   - 新增 `include project(':flymetothemcoo-core')`，由 Loom 生成 synthetic `fabric.mod.json`
     并注入 `"jars"` 数组；
   - `standaloneJar` 改为从 Loom 处理后的 `jar` 复制，保留 `fabric.mod.json` 的 `"jars"`
     和 `META-INF/jars/*`，不再手工重复嵌套。
3. **HiOre 客户端隔离**：
   - 新增 `client/hiore/HiOreSupport.java`（无 `dev.hiore.*` 引用，负责 `isModLoaded("hiore")`
     判定与聊天提示）和 `HiOreScreens.java`（唯一构造 HiOre 屏幕的类，仅在 HiOre 可用时类加载）；
   - `ClientGuiState`、`FlyMeToTheMcooClient`、Garage/Preview 的打开路径全部经过该桥接；
   - `PictureInPictureRendererRegistry` 仅在 HiOre 可用时注册；无 HiOre 时 Garage/预览不可用，
     但驾驶、HUD、世界模型渲染继续工作。
4. **DevHooks 门控**：
   - 新增 `DevHooks`：所有开发钩子要求 `-Dflymetothemcoo.devHooks=true`；
   - T1/T2/T3 probe、`GuiAutoPilot`、`garage`/`garage.demo`/`preview` 自动打开、
     `autodrive`、客户端 `preview`/`camera`/`hitbox` 子命令均受门控；
   - 服务端 `/flymetothemcoo` 只保留正式 `reload` 子命令，`proxy`/`testplace`/`debug` 等
     仅在 `devHooks` 开启时注册。生产日志明确输出 `Development hooks disabled`。
5. **合规文档**：
   - `NOTICE` 新增 mXparser 5.2.1（Mariusz Gromada，双重许可，非商业用途 BSD 2-Clause，
     Jar-in-Jar 内置并保留其 `META-INF/LICENSE`）；
   - `README.md` 按 Server / Client / Vanilla client 重写安装说明，明确 HiOre 为可选、
     **单独安装**的客户端依赖（`>=26.45.52+26.2`），且不包含内部开发文档引用。

## 3. 构建与单元测试

命令：

```text
./gradlew clean :flymetothemcoo-adapter-262:standaloneJar check --console=plain
```

结果：

```text
> Task :docsCheck
docsCheck OK (version=26.13.5+26.2, active_docs=6)
> Task :flymetothemcoo-adapter-262:test
> Task :flymetothemcoo-adapter-262:check
> Task :flymetothemcoo-core:test
BUILD SUCCESSFUL
```

- `DevHooksTest`：6/6 通过（默认关闭、单钩子属性不足以启用、gate+钩子启用、
  显式 false 覆盖、整数钩子门控与非法值回退）。
- 其余既有测试全部通过；`-Xlint:all,-classfile -Werror` 零警告。

## 4. standalone jar 审计

```text
$ ls -la flymetothemcoo-adapter-262/build/libs
flymetothemcoo-26.13.5+26.2-standalone.jar   821117 bytes
flymetothemcoo-adapter-262-26.13.5+26.2.jar  824085 bytes

$ unzip -l flymetothemcoo-26.13.5+26.2-standalone.jar | grep -E "LICENSE|NOTICE|META-INF/jars/"
    35149  LICENSE
     1460  NOTICE
        0  META-INF/jars/
   436070  META-INF/jars/MathParser.org-mXparser-5.2.1.jar
    52181  META-INF/jars/flymetothemcoo-core-26.13.5+26.2.jar
```

- `LICENSE`/`NOTICE` 各一份，位于 jar 根。
- `META-INF/jars/` 仅 2 个嵌套 jar；**零 `hiore-*`**。
- 根 jar 内无 `dev/hiore/` 库类（仅本项目 `dev/flymetothemcoo/.../client/hiore/` 桥接类）。
- `fabric.mod.json` 关键字段：

```json
"depends": {"fabricloader": ">=0.19.3", "fabric-api": "*", "minecraft": "~26.2"},
"recommends": {"hiore": ">=26.45.52+26.2"},
"jars": [
  {"file": "META-INF/jars/MathParser.org-mXparser-5.2.1.jar"},
  {"file": "META-INF/jars/flymetothemcoo-core-26.13.5+26.2.jar"}
]
```

- 嵌套 core 的 synthetic 元数据：

```json
{"schemaVersion": 1, "id": "dev_flymetothemcoo_flymetothemcoo-core",
 "version": "26.13.5+26.2", "name": "flymetothemcoo-core",
 "custom": {"fabric-loom:generated": true}}
```

## 5. 独立专用服务器（无 HiOre）

启动命令（在 `build/t4-verify/server/`，官方 server jar + 官方 libraries + Fabric Loader）：

```text
java -Xmx2G -cp "<loader-classpath>;<server-libraries-classpath>" \
  net.fabricmc.loader.impl.launch.server.FabricServerLauncher nogui
```

`mods/` 仅：

```text
fabric-api-0.161.0+26.2.jar
flymetothemcoo-26.13.5+26.2-standalone.jar
```

关键日志：

```text
[12:43:01] Loading Minecraft 26.2 with Fabric Loader 0.19.3
 - 模组 'Fly Me to the Mcoo' (flymetothemcoo) 26.13.5+26.2 建议安装 hiore 的 26.45.52+26.2 及以上版本，但没有安装它！
 - flymetothemcoo 26.13.5+26.2
    |-- dev_flymetothemcoo_flymetothemcoo-core 26.13.5+26.2
    \-- org_mariuszgromada_math_mathparser_org-mxparser 5.2.1
[12:43:07] Fly Me to the Mcoo protocol 2 initialized (2 vehicle definitions; no registry entries).
[12:43:07] Development hooks disabled (enable with -Dflymetothemcoo.devHooks=true).
[12:43:11] Done (2.240s)! For help, type "help"
```

零 `NoClassDefFoundError`、零客户端类错误。RCON 验证（`build/t4-verify/rcon.py`）：

```text
> /flymetothemcoo
Unknown or incomplete command. ...
> /flymetothemcoo reload
Reloaded 2 vehicle definitions (errors=0, removed=0, proxiesRemoved=0, instancesRemoved=0).
> /flymetothemcoo proxy air
Incorrect argument for command...tothemcoo proxy air<--[HERE]
> /flymetothemcoo debug storestats "flymetothemcoo:bamboo_hopper"
Incorrect argument for command...
> /list
There are 0 of a max of 5 players online:
```

证明正式命令可用、dev/test 命令在默认生产启动中不存在。

## 6. 官方原版 26.2 客户端连接

启动命令（零 Fabric / 零 mods / 官方 `net.minecraft.client.main.Main`）：

```text
java -Xmx2G -cp "<vanilla-classpath>" net.minecraft.client.main.Main \
  --username T4Vanilla --version 26.2 --gameDir . \
  --assetsDir <fabric-loom-assets> --assetIndex 26.2-32 --accessToken 0 \
  --quickPlayMultiplayer 127.0.0.1:25566
```

服务端日志：

```text
[12:48:38] T4Vanilla[/127.0.0.1:9099] logged in with entity id 14 at (-7.5, 74.0, -4.5)
[12:48:38] T4Vanilla joined the game
```

`/list`：`There are 1 of a max of 5 players online: T4Vanilla`。
客户端仅出现离线账号的 401 authlib / Realms / profile-key 提示；服务端与客户端均无 registry、
自定义 payload 或协议异常，连接保持。

## 7. Fabric 客户端 Case 5B：无 HiOre

`mods/`：Fabric API + standalone（无任何 HiOre）。启动：

```text
java -Xmx2G -Dfabric.gameJarPath.client=<minecraft-client.jar> \
  -Dflymetothemcoo.devHooks=true \
  -Dflymetothemcoo.t2probe=true -Dflymetothemcoo.t2probe.out=<capture> \
  -cp "<fabric-classpath>" net.fabricmc.loader.impl.launch.knot.KnotClient \
  --username T4FabricNoHiore --version 26.2 --gameDir . \
  --assetsDir <assets> --assetIndex 26.2-32 --accessToken 0 \
  --quickPlayMultiplayer 127.0.0.1:25566
```

关键日志：

```text
Loading 52 mods:
 - flymetothemcoo 26.13.5+26.2
    |-- dev_flymetothemcoo_flymetothemcoo-core 26.13.5+26.2
    \-- org_mariuszgromada_math_mathparser_org-mxparser 5.2.1
HiOre not detected: Garage/3D preview GUI disabled; driving, HUD and world vehicle rendering remain active.
Connecting to 127.0.0.1, 25566
[Server] T4FabricNoHiore logged in ... joined the game
[System] [CHAT] Fly Me to the Mcoo: the Garage and 3D preview GUI require the HiOre client mod
  (>= 26.45.52+26.2). Install HiOre in your mods folder and restart.
  Driving, HUD and world vehicle rendering still work without it.
HiOre 26.45.52+26.2 is not installed; the Garage/3D preview GUI is unavailable.
```

零 `dev.hiore` 类加载错误、零 `NoClassDefFoundError`、零崩溃。服务端通过指定玩家身份召唤
`bamboo_hopper` 后，客户端探针输出：

```text
[12:55:43] [t2probe] state bindings=1 cachedModels=2 cachedTextures=2 riding=true
[12:55:43] [t2probe] saved screenshot ...\t4-nohiore-world.png
```

服务端 RCON（以玩家身份）继续验证物理/状态链路：

```text
> execute as T4FabricNoHiore at T4FabricNoHiore run flymetothemcoo drive 1.0 0.0 -0.2 40
Drive input applied for 40 ticks.
> execute as T4FabricNoHiore at T4FabricNoHiore run flymetothemcoo state
speed=11.96 fuel=82.2/100.0 health=100.0/100.0 powered=true pos=-3.55,74.68,57.50
rot=(yaw=-1.1,pitch=-1.0,roll=-0.0) engine=1.00 onGround=false maxY=256.0 bb=3.00x1.50x3.00
```

即无 HiOre 客户端已完成世界模型绑定、骑乘与 HUD 数据链路；HUD/控制代码不引用 HiOre
（T3 已有完整实机证据，本任务消除 HiOre 依赖后无回归）。

## 8. Fabric 客户端 Case 5A：含 HiOre

`mods/`：Fabric API + standalone + `hiore-26.45.52+26.2-standalone.jar`。

- 启动加载 **53 mods**，包含 `hiore 26.45.52+26.2` 与 `flymetothemcoo`，无缺失/冲突。
- 自动打开 Garage：

```text
[hiore] sdf pipeline sortKey=97
[hiore] screen host attached to VehicleGarageScreen
[hiore] scene mounted on VehicleGarageScreen
```

- 自动打开 3D 预览（`-Dflymetothemcoo.preview=true -Dflymetothemcoo.preview.model=biplane`）：

```text
Loaded distributed .bbmodel flymetothemcoo:objects/bamboo_hopper.bbmodel (58 objects, 1 textures)
Loaded distributed .bbmodel flymetothemcoo:objects/biplane.bbmodel (9 objects, 1 textures)
[hiore] screen host attached to VehiclePreviewScreen
[hiore] scene mounted on VehiclePreviewScreen
```

- 连接服务端成功（`T4FabricHiore joined the game`），二次连接 `deltaAssets=0 deltaBytes=0`；
  全程零异常、零类加载错误。HiOre 积分正常。

## 9. 清理

- 通过 RCON `/stop` 关闭服务器；`taskkill` 关闭所有客户端。
- 最终 `ps -W | grep /java`：无 Java 进程；`netstat`：25566/25576 无 LISTEN（仅 TIME_WAIT）。
- 所有临时运行目录与日志均位于 `build/t4-verify/`（gitignored）；仓库仅新增本证据文档。