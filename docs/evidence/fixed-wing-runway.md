# 固定翼起飞滑跑与降落刹车

版本 `26.41.78+26.2`。Minecraft Java 26.2，Fabric Loader 0.19.3，Java 25。

## 现象

六架固定翼缺少单独的起飞滑跑和落地制动距离配置。首次试飞将日蚀设为 90 格滑跑与 80 格全刹。

## 根因

固定翼沿用 IA 的发动机推力、机翼升力、地面摩擦和 `brakeFactor`。两段行程都由这些参数共同决定，载具包无法直接指定距离。

## 修复

载具包通过 `physics.takeoff_roll_distance` 和 `physics.landing_brake_distance` 独立设置标称距离。服务端以固定翼抬轮参考速度与两段距离计算加减速度，保留发动机起转、服务端支撑面和方块碰撞。六个固定翼 ZIP 仅修改 `vehicle.jsonc`，逐条对比确认各包的模型、音效、纹理、清单和其他条目字节一致。

## 验证

离线执行 Gradle 9.8.2 的 `test build docsCheck verifyReleaseJar verifyApiJar` 通过，431 项测试零失败。单测覆盖距离差异、延后抬轮、中止和断油滑停，以及错类型、越界与热重载保留旧快照。

首次标定在 Minecraft 26.2 回环专用服用发布 JAR 读取全部七包。探针在平坦石质跑道上通过 `VehicleRuntime.debugInput` 输入全油门，并以代理实体位置测量从静止到首个离地 tick 的距离。六架固定翼离地后继续运行 20 tick，仍在爬升。随后在抬轮参考速度附近触地，从首次接地起全刹至水平速度为零。结果来自真实服务端载具解算，驾驶输入由探针提供。

| 载具包 | 配置起飞 / 刹车（格） | 实测起飞 / 刹车（格） | 接地速度（m/s） |
| :--- | ---: | ---: | ---: |
| `sky_hopper.zip` | 20 / 16 | 20.97 / 15.72 | 11.67 |
| `biplane.zip` | 28 / 22 | 28.85 / 21.66 | 14.00 |
| `skyhawk_blackred.zip` | 42 / 34 | 42.85 / 33.69 | 13.13 |
| `comanche_blackredstripe.zip` | 55 / 45 | 56.27 / 44.52 | 19.25 |
| `vulcanair_blackyellow.zip` | 72 / 62 | 73.47 / 61.51 | 19.25 |
| `eclipse_silver.zip` | 90 / 80 | 92.33 / 79.30 | 28.00 |

`ranger_blackstripe.zip` 保持垂直起降。专用服探针从静止抬升 0.55 格，水平位移 0.00 格。七条 `event=pack.loaded`、`RUNWAY PASSED`，进程正常退出（退出码 0）。日蚀的冷机起转和 20 Hz 离地积分使实测滑跑略长于标称值。落地距离随接地速度变化。

本地试飞服在无人在线时正常保存并重启，包加载日志包含七条 `event=pack.loaded`。服务端与试飞客户端 JAR 的 SHA-256 均为 `cd552bc66f2e2aa126e5bdae6f09c3fe8fb79406814b1e8fc009fe0f750c7455`。

## 轮刹与反推重标定

首次标定未按轮刹与反推的有效减速度区分。日蚀改用 45 格的全刹距离，其 28 m/s 接地参考速度对应约 8.71 m/s² 的综合减速度。五架螺旋桨机按各自接地参考速度和游戏内轮刹减速度，以 `d = v² / (2a)` 计算并四舍五入到整格。本轮仅调整六个 ZIP 内的 `physics.landing_brake_distance`。

| 载具包 | 接地速度（m/s） | 调校目标减速度（m/s²） | 本轮全刹配置（格） | 专用服实测（格） |
| :--- | ---: | ---: | ---: | ---: |
| `sky_hopper.zip` | 11.67 | 2.40 | 28 | 27.72 |
| `biplane.zip` | 14.00 | 2.35 | 42 | 41.67 |
| `skyhawk_blackred.zip` | 13.13 | 1.80 | 48 | 47.70 |
| `comanche_blackredstripe.zip` | 19.25 | 2.40 | 77 | 76.51 |
| `vulcanair_blackyellow.zip` | 19.25 | 2.10 | 88 | 87.51 |
| `eclipse_silver.zip` | 28.00 | 8.71 | 45 | 44.30 |

同一专用服探针复跑六组起飞与触地全刹，六架固定翼的全刹实测均距标称不到 1 格。Ranger 实测垂直抬升 0.55 格，水平位移 0.00 格。日志包含 `RUNWAY PASSED`，专用服正常退出。本地试飞服执行 `/flymetothemcoo reload` 后加载七个定义，错误数与删除数均为 0。

## 天鹰、科曼奇与弗尔甘全刹修订

按试飞反馈缩短三架螺旋桨机的落地滚行距离。三个 ZIP 各修改一个 `vehicle.jsonc` 内的 `physics.landing_brake_distance` 值，逐条比较确认其余 ZIP 内容字节一致。使用 Minecraft 26.2 回环专用服在同样的平坦跑道复测。

| 载具包 | 接地速度（m/s） | 全刹配置（格） | 专用服实测（格） |
| :--- | ---: | ---: | ---: |
| `skyhawk_blackred.zip` | 13.13 | 30 | 29.69 |
| `comanche_blackredstripe.zip` | 19.25 | 45 | 44.52 |
| `vulcanair_blackyellow.zip` | 19.25 | 55 | 54.51 |

探针记录 `RUNWAY PASSED`，本地试飞服热重载返回七个定义、零错误、零删除。更换后的三包与实测 ZIP 字节一致。
