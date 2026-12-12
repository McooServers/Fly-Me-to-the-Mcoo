# 客户端命令根与服务端管理命令遮蔽修复

> 日期：2026-12-12
> 版本：`26.35.68+26.2`
> 范围：修复客户端本地 `flymetothemcoo` 根命令遮蔽服务端管理子命令；管理命令末位 ID 参数接受未加引号的命名空间 ID。

## 1. 现象

客户端安装本 Mod 时，`FlyMeToTheMcooClient.onInitializeClient()` 通过 `ClientCommandRegistrationCallback` 注册客户端根 `flymetothemcoo`（仅 `garage` / `mouseflight` / `hud`）。Fabric 客户端命令 API 会在本地优先解析该根，导致 `/flymetothemcoo give|list|reload|summon|store|remove` 在客户端被本地命令树拒绝（`Syntax exception for client-sided command`），请求无法发送到服务端；`/execute run flymetothemcoo ...` 可绕行。

附带问题：`give` 的 `defId` 使用 `StringArgumentType.string()`，Brigadier 的非引号字符串不接受 `:`，`/flymetothemcoo give @s example_biplane:biplane` 解析失败。

## 2. 根因

- Fabric `ClientCommandRegistrationCallback` 的客户端命令树与服务端命令树共享根字面量 `flymetothemcoo`；客户端解析器命中本地根后只认识 3 个客户端子命令，其余子命令在本地报语法错误，不会进入网络层。
- Brigadier 的 quoted-string（`StringArgumentType.string()`）在未加引号时字符集不含 `:`，因此命名空间 ID 必须加引号。

## 3. 修复

- 客户端根改为独立常量 `FlyMeToTheMcooClient.CLIENT_COMMAND_ROOT = "fmtm"`，注册 `/fmtm garage|mouseflight|hud`；不再注册客户端 `flymetothemcoo` 根，服务端根保持原名。
- `AdminVehicleCommands` 的 `give.defId` 与 `remove`/`summon`/`store` 的 `instanceId` 改为 `StringArgumentType.greedyString()`，取值统一经 core 纯 Java `CommandInput.unwrapQuotes`（trim + 剥离成对 `"`/`'`），`defId` 再经 `CommandInput.resolveDefinitionId` 补全命名空间；`give` 增加基于 `DefinitionManager.current().all()` 的 ID 补全。
- `ProxyEntityController` 中 dev 命令的末位 ID 参数（`proxy def`、`proxy summon`、`debug seedslot/storestats`）同样改为 greedy string 并复用 `CommandInput`。
- 文档同步：README 玩家命令表改为 `/fmtm ...` 并说明 `/flymetothemcoo` 为服务端管理命令；REQUIREMENTS FR-12 记录命令根独立决定与 ID 参数语义；PLAN 记录本次修复并升版本。

## 4. 验证

- `./gradlew.bat :flymetothemcoo-core:test --tests "dev.flymetothemcoo.core.CommandInputTest"`：通过，覆盖 trim、成对双/单引号剥离、不配对引号保持、null 与命名空间补全。
- `./gradlew.bat :flymetothemcoo-adapter-262:test --tests "dev.flymetothemcoo.adapter262.client.ClientCommandRootTest" --tests "dev.flymetothemcoo.adapter262.server.AdminCommandArgumentsTest"`：通过。
  - `ClientCommandRootTest` 断言客户端根常量为 `fmtm`、注册使用该常量且不使用服务端根。
  - `AdminCommandArgumentsTest` 用真实 Brigadier `CommandDispatcher` 证明 `StringArgumentType.string()` 对未加引号的 `example_biplane:biplane` 产生解析错误，而 `greedyString()` 可正常解析未加引号与引号两种形式。
- `./gradlew build`：通过（全量编译、单测、`verifyApiJar`、`verifyReleaseJar` 与 `docsCheck`）。
- `./gradlew docsCheck`：通过（`version=26.35.68+26.2, active_docs=7`）。
