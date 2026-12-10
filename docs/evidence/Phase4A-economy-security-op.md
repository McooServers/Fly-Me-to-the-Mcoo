# Phase 4A — 经济与安全运行时验证证据（2026-12-10）

版本：`26.17.5+26.2`（`gradle.properties` 的 `mod_version`；`docsCheck` 同步确认）。
目标环境：Minecraft **26.2** / Fabric Loader **0.19.3** / Fabric API **0.161.0+26.2** / Java **25.0.4 (Zulu)**。
专用服务器：`127.0.0.1:25590`，RCON `127.0.0.1:25595`（密码 `p4averify`）；flat 世界、peaceful、creative。
客户端：
- Test 1：官方原版 `net.minecraft.client.main.Main`（零 Fabric、零 mods、零 HiOre）。
- Test 2：`net.fabricmc.loader.impl.launch.knot.KnotClient` + Fabric API + `flymetothemcoo-26.17.5+26.2-standalone.jar` + HiOre `26.45.52+26.2` + Sodium/Iris；`-Dflymetothemcoo.devHooks=true -Dflymetothemcoo.autotest.phase4a=true`。

所有游戏目录位于 `build/phase4a-verify/`（gitignored），启动前强制写入完整 `options.txt`：
`onboardAccessibility:false`、`skipMultiplayerWarning:true`、`joinedFirstServer:true`、`pauseOnLostFocus:false`
（模板来自游戏自身生成的 `client-prod/options.txt`，`version:4903`，保留全量键）。

---

## 1. 构建与单测

命令：

```text
./gradlew :flymetothemcoo-adapter-262:standaloneJar check --console=plain
```

结果：`BUILD SUCCESSFUL`；`docsCheck OK (version=26.17.5+26.2, active_docs=7)`；产物
`flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.17.5+26.2-standalone.jar`。

单测（强制重跑）：

```text
./gradlew :flymetothemcoo-core:test :flymetothemcoo-adapter-262:test --rerun-tasks --console=plain
```

| 模块 | 测试类 | 用例数 | 失败 | 错误 | 跳过 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `flymetothemcoo-core` | 21 | 69 | 0 | 0 | 0 |
| `flymetothemcoo-adapter-262` | 12 | 59 | 0 | 0 | 0 |
| **合计** | **33** | **128** | **0** | **0** | **0** |

约束复核：
- `flymetothemcoo-core/src/main/java` 中 `net.minecraft` / `net.fabricmc` / `com.google.gson` 引用数 = **0**。
- `Phase4AAutopilot.ENABLED = DevHooks.flag("flymetothemcoo.autotest.phase4a")`；`DevHooksTest` 覆盖“仅 gate 不足以启用、gate + 单项属性才启用”。

---

## 2. Test 1 — 生产模式专用服务器（无 devHooks、无 HiOre）

启动命令：`python build/phase4a-verify/launch_server.py`（不带 `--devHooks`）。
服务端启动日志（`build/phase4a-verify/server-test1.log`）：

```text
[17:52:15] [main/INFO]: Vehicle definitions reloaded: 5 definition(s), 14 pack asset(s), 0 removed, 0 error(s), version 1796896335495
[17:52:15] [main/INFO]: Fly Me to the Mcoo protocol 3 initialized (5 vehicle definitions; no registry entries).
[17:52:15] [main/INFO]: Development hooks disabled (enable with -Dflymetothemcoo.devHooks=true).
```

服务端加载 45 个 mod（无 HiOre；Fabric 仅打印“建议安装 hiore”的提示，不阻塞启动）。
原版客户端 `P4Op` 加入：`[17:52:34] P4Op joined the game`（另见完整日志）。

RCON 命令结果（`build/phase4a-verify/test1-rcon-flow.log`，每次命令独立连接）：

| 命令 | 结果 |
| :--- | :--- |
| `flymetothemcoo list` | `Loaded definitions: 5`（含 `p3:sky_plane`、`p3:hover_quad`、`p4tag:tag_plane`、`bamboo_hopper`、`biplane`） |
| `flymetothemcoo list P4Op` | `player=P4Op unlocked=0 ... instances=0` |
| `flymetothemcoo give P4Op bamboo_hopper` | `Gave Bamboo Hopper (3df1217f-781f-4ba5-a42f-57c0800fd937) to P4Op` |
| `flymetothemcoo give P4Op "p4tag:tag_plane"` | `Gave ... (79730e89-eba0-4924-a292-0eb2b88b2dd9) to P4Op`（已拥有另一个定义仍可发放：`max_owned` 按定义计数） |
| `flymetothemcoo summon P4Op <bamboo>` | `Summoned flymetothemcoo:bamboo_hopper for P4Op` → `state=ACTIVE` |
| `flymetothemcoo summon P4Op <tag>` | `Summoned p4tag:tag_plane for P4Op`；服务端日志 `Auto-stored previous active vehicle 3df1217f-...` → bamboo 变 `STORED` |
| `flymetothemcoo store P4Op` | `Stored p4tag:tag_plane (...) for P4Op` |
| `flymetothemcoo remove P4Op <bamboo>` | `Removed instance 3df1217f-... (flymetothemcoo:bamboo_hopper) from P4Op` |
| `flymetothemcoo reload` | `Reloaded 5 vehicle definitions (errors=0, removed=0, proxiesRemoved=0, instancesRemoved=0).` |

结构化审计日志（`build/phase4a-verify/test1-server-events.log`）：

```text
event=admin.give actor=Rcon target=P4Op def=flymetothemcoo:bamboo_hopper instance=3df1217f-781f-4ba5-a42f-57c0800fd937
event=admin.give actor=Rcon target=P4Op def=p4tag:tag_plane instance=79730e89-eba0-4924-a292-0eb2b88b2dd9
event=admin.summon actor=Rcon target=P4Op instance=3df1217f-... def=flymetothemcoo:bamboo_hopper proxy=14
Auto-stored previous active vehicle 3df1217f-... for owner e1c5b0be-eeeb-3e7b-8da7-9ca92608001b
event=admin.summon actor=Rcon target=P4Op instance=79730e89-... def=p4tag:tag_plane proxy=15
event=admin.store actor=Rcon target=P4Op instance=79730e89-... def=p4tag:tag_plane
event=admin.remove actor=Rcon target=P4Op instance=3df1217f-... def=flymetothemcoo:bamboo_hopper proxy=false
event=admin.reload actor=Rcon loaded=5 errors=0 removed=0 proxiesRemoved=0 instancesRemoved=0
```

dev-only 命令在服务端**未注册**（4/4 均被 Brigadier 拒绝）：

```text
>>> /flymetothemcoo proxy air          → Incorrect argument for command
>>> /flymetothemcoo bench              → Incorrect argument for command
>>> /flymetothemcoo debug              → Incorrect argument for command
>>> /flymetothemcoo proxy fuel set 5   → Incorrect argument for command
```

> 注：`give` 的 `defId` 是 `StringArgumentType.string()`，Brigadier 的无引号字符串不接受 `:`；命名空间 ID 需加引号（或无命名空间短名）。这是原版命令参数语义，不是缺陷；RCON 与客户端命令均适用。

---

## 3. Test 2 — Fabric 客户端 + devHooks 服务器（经济与安全实机流程）

服务器：`python build/phase4a-verify/launch_server.py --devHooks`，日志
`Development hooks ENABLED (...)`、`Dev benchmark hooks registered (...)`。
客户端：`build/phase4a-verify/client-fabric`（Fabric API + 本 mod + HiOre + Sodium/Iris），
`launch_client.py --kind fabric --dev --wait-phase4a 300`，在 300 s 有界超时内出现
`[phase4a] COMPLETE`；客户端与服务器均无 crash-report。

### 3.1 客户端真实 `GuiRequestPayload` → `GuiStatePayload` 结果

摘自 `client-fabric/logs/latest.log` 的 `[gui]` 行（对应 autopilot 每个阶段）：

| 阶段 | 请求 | 服务端返回 |
| :--- | :--- | :--- |
| 初始打开 | `OPEN` | `OK` / 已打开机库 |
| 研究（0 级） | `RESEARCH p4tag:tag_plane` | `INSUFFICIENT_XP` / 经验等级不足 |
| 研究（5 级） | `RESEARCH p4tag:tag_plane` | `OK` / 已解锁 tag plane（`levels=2`，余 3 级） |
| 仅 bamboo 提交 | `SUBMIT_MATERIALS` | `MATERIALS_MISSING`；客户端下一阶段核对 `bamboo=8`（**零部分扣除**） |
| bamboo+planks 提交 | `SUBMIT_MATERIALS` | `OK` / 已提交 16 件制造材料；随后 `bamboo=0 planks=0`（**原子扣除**） |
| 制造 | `CRAFT` | `OK` / 已制造；实例 `STORED` |
| 空中召唤 | `SUMMON` | `AIRBORNE` / 请先落地再召唤 |
| 地面召唤 | `SUMMON` | `OK` / 已召唤 |
| 加注 | `REFUEL`（`#minecraft:coals`，charcoal） | `OK` / `已加注 +80 燃料（#minecraft:coals）` |
| 维修 | `REPAIR`（`#minecraft:planks`，spruce_planks） | `OK` / `已修复 ... 至 100/100` |
| 收纳 | `STORE` | `OK` / 已收纳 |
| 再次召唤/收纳 | `SUMMON` / `STORE`（vanilla、tag） | `OK` / `OK` |
| 限流 burst | 同一 tick 10×`OPEN` | `burst-0..7` = `OK`（8 个），`burst-8..9` = `RATE_LIMITED`（**8+2**） |
| 重放 | 同一 `requestId` 连续两次 `OPEN` | 第 1 次 `OK`，第 2 次 `REPLAY_REJECTED` |
| 非法动作 | action `-1`、`10` | 均 `INVALID_REQUEST` |

### 3.2 服务端经济审计事件

`build/phase4a-verify/test2-server-events.log`：

```text
event=economy.research player=P4Pilot def=p4tag:tag_plane levels=2
event=economy.submit player=P4Pilot def=p4tag:tag_plane items=16
event=economy.craft player=P4Pilot def=p4tag:tag_plane instance=41282104-ba5e-4f9d-a817-1e8c8ce17e7c
event=economy.summon player=P4Pilot instance=41282104-... def=p4tag:tag_plane proxy=20
event=economy.refuel player=P4Pilot instance=41282104-... item=#minecraft:coals count=1 gain=80.0 fuel=85.0
event=economy.repair player=P4Pilot instance=41282104-... health=100.0 items=4
event=economy.store player=P4Pilot instance=41282104-... def=p4tag:tag_plane
event=admin.give actor=Rcon target=P4Pilot def=flymetothemcoo:bamboo_hopper instance=b3b6d706-...
event=economy.summon player=P4Pilot instance=b3b6d706-... def=flymetothemcoo:bamboo_hopper proxy=22
event=economy.store player=P4Pilot instance=b3b6d706-... def=flymetothemcoo:bamboo_hopper
event=economy.summon player=P4Pilot instance=41282104-... def=p4tag:tag_plane proxy=23
event=economy.store player=P4Pilot instance=41282104-... def=p4tag:tag_plane
```

最终 `flymetothemcoo list P4Pilot`（`build/phase4a-verify/test2-final-stats.log`）：

```text
instances=2
  instance=41282104-... def=p4tag:tag_plane state=STORED health=100.0 fuel=85.0
    stats=[distance=3.3,fuelUsed=0.0,repairItems=4,refuel=1,summon=2,repair=1]
  instance=b3b6d706-... def=flymetothemcoo:bamboo_hopper state=STORED health=100.0 fuel=100.0
    stats=[distance=1.7,fuelUsed=0.0,repairItems=0,refuel=0,summon=1,repair=0]
```

`repairCount=1`、`repairMaterialsUsed=4`、`refuelCount=1`、`summonCount=2` 均按实机操作递增；
tag 载具燃料落盘为 85（预置 5 + 1 个 `#minecraft:coals` 的 80），维修后耐久 100。

### 3.3 安全门

| 项 | 证据 |
| :--- | :--- |
| GUI 请求 8/5 s 令牌桶 | 实机 burst：8×`OK` + 2×`RATE_LIMITED` |
| 重放窗口（256/30 s） | 实机：`OK` + `REPLAY_REJECTED` |
| 非法 action（`-1`/`10`） | 实机：两次 `INVALID_REQUEST` |
| 控制包 25/s + 5 s 日志节流 | `ControlRateLimiterTest`：精确 25/滚动秒、超出拒绝、5 s 内仅一次日志槽、玩家隔离与 `remove` 清理 |
| owner 校验 | `VehicleService.lookup` 先校验 `instance.owner()`，不匹配 `NOT_OWNER`；客户端/服务端仅能对自有实例操作（单测与代码路径） |

`ControlPayload` 本轮未实机压测（autopilot 不发送驾驶输入），由上述单测覆盖 25/s 与日志节流。

---

## 4. 本轮发现并修复的问题（非平凡）

1. **`max_owned` 统计范围错误**
   - 现象：P4Op 已拥有 1 个 `bamboo_hopper` 后，`give P4Op "p4tag:tag_plane"` 返回
     `Player already owns 1/1 instances of p4tag:tag_plane`，但实际没有该定义实例。
   - 根因：`AdminVehicleCommands.give`、`VehicleService.submit/craft`、`buildState.craftable`
     使用 `store.ownedBy(owner).size()`（全部载具）与单个定义的 `max_owned` 比较。
   - 修复：`VehicleStore.ownedCount(owner, definitionId)`（过滤 `DESTROYED` 且按 `definitionId`），
     四处调用改为按定义计数。
   - 验证：Test 1 连续 give 两种定义均成功；Test 2 已有一个 tag 实例后 RCON give vanilla 成功。

2. **autopilot 未在获得经验后重新研究**
   - 现象：第一轮 Test 2 给 5 级后 `SUBMIT` 仍返回 `LOCKED`，后续全部 `UNKNOWN_INSTANCE`。
   - 根因：autopilot 只在无经验时发过一次 `RESEARCH`，未在给经验后重新研究。
   - 修复：`Phase4AAutopilot` 新增“RESEARCH with 5 levels”阶段，之后才提交/制造。
   - 验证：第二轮 `RESEARCH` → `OK`（`levels=2`），`SUBMIT`/`CRAFT` 顺序正确。

3. **召唤第二辆时空中判定阻止自动收纳验证**
   - 现象：`SUMMON tag plane (expect auto-store vanilla)` 返回 `AIRBORNE`（玩家骑 vanilla、
     载具离地，`onGround=false`）。
   - 根因：GUI 召唤按 D 规则拒绝空中召唤；玩家骑乘时 `onGround` 为 false。
   - 修复：autopilot 先 `STORE vanilla` 下马，等待落地后再 `SUMMON tag`；自动收纳本身已由
     Test 1 的 RCON 双召唤实机证明（`Auto-stored previous active vehicle`）。
   - 验证：最终 Test 2 `STORE vanilla` → `OK`，落地后 `SUMMON tag` → `OK`。

4. **dev 命令层级与 `setFuel` 未同步持久化**
   - 现象：`flymetothemcoo proxy fuel set 5` 在服务端不存在（`help` 显示 `proxy (air|ground|def)`，
     `fuel/damage/state` 在根级）；即使执行根级 `fuel set 5`，随后的 `REFUEL` 仍返回 `FUEL_FULL`。
   - 根因：`proxy` 的 `.then(...)` 链在 `def` 后提前闭合，后续命令被挂到根节点（设计如此，
     Phase 2/3 证据一直使用 `flymetothemcoo fuel set` / `flymetothemcoo state`）；`setFuel`/`addFuel`
     只改运行时 solver，未写回 `VehicleInstance`/`VehicleStore`，而 `REFUEL` 预检查读取 store。
   - 修复：dev 注入改用根级 `fuel set` / `damage`（与历史证据一致）；`setFuel`/`addFuel` 同步
     `runtime.instance().setFuel(...)` 并 `store.setDirty()`；`damage` 优先作用于玩家当前骑乘实例
     （而非 map 中第一个实例）。
   - 验证：注入 `Fuel: 5/100` / `Damaged p4tag:tag_plane to 60` 后，`REFUEL` → `OK (+80, 85)`，
     `REPAIR` → `OK (100/100, items=4)`，stats 递增并落盘。

5. **命令根 `requires` 的 26.2 序列化用法**
   - 现象：客户端命令树中 `flymetothemcoo` 子节点不可见（前一轮 `Incorrect argument ... at position 15`）。
   - 根因（部分确认）：根节点使用裸 lambda `source -> source.permissions().hasPermission(...)`；
     26.2 的命令树包期望 `Commands.hasPermission(PermissionCheck)` 形式。
   - 修复：改为 `.requires(Commands.hasPermission(Commands.LEVEL_MODERATORS))`。
   - 验证：服务端 `help flymetothemcoo` 完整；RCON 全部正式/dev 命令可解析。**客户端聊天中
     自定义命令子树的独立验证仍未完成**（前一轮客户端 `flymetothemcoo give` 仍被客户端侧拒绝；
     最终轮 autopilot 已不依赖客户端自定义命令，经济/安全流程用 RCON 权威注入完成）。列为后续单独排查项。

6. **客户端启动环境（已在前序会话定位，本轮固化进脚本）**
   - `onboardAccessibility:true` 会使 `--quickPlayMultiplayer` 停在无障碍引导界面；
     完整 `options.txt` 模板 + 启动前强制覆盖关键键可稳定跳过。
   - `--gameDir` 若传相对路径且 JVM cwd 也在该目录，Minecraft/Fabric 会二次拼接
     （`client/build/phase4a-verify/client/...`，mods/options 丢失）；脚本改为绝对路径。
   - 所有客户端启动均有 ≤120 s 的 join 超时、autopilot ≤300 s 超时，超时即打印日志尾部并终止，
     不无限轮询。

---

## 5. 复跑方式（临时目录，均被 `.gitignore` 覆盖）

```text
python build/phase4a-verify/prepare_phase4a.py
python build/phase4a-verify/launch_server.py [--devHooks]
python build/phase4a-verify/launch_client.py --kind vanilla|fabric --game-dir ... \
    --username ... --server-log ... [--dev] [--wait-phase4a N] --hold
python build/phase4a-verify/test1_flow.py          # Test 1 RCON 命令面
python build/phase4a-verify/test2_inject.py        # Test 2 RCON 预置（fuel/damage/give）
python build/phase4a-verify/rcon.py "<command>"
```

## 6. 清理

最终 `RCON stop` + `taskkill` 客户端 + `./gradlew --stop` 后：

```text
tasklist java.exe      → 没有运行的任务匹配指定标准。
netstat (25590/25595)  → ports free
```

无残留服务端/客户端进程，无端口监听；所有临时日志、classpath、截图均在 `build/phase4a-verify/`。