# 固定翼翼尖尾迹

版本 `26.42.78+26.2`。Minecraft Java 26.2，Fabric Loader 0.19.3，Java 25。

## 现象

固定翼用原版烟花粒子拼出翼尖尾迹，飞行中可见独立亮点，难以辨认连续走向和下游卷绕。

## 根因

`VehicleTrailController` 只生成带随机散布的短时粒子。粒子各自运动，无法把翼尖上一帧与下一帧连成随航迹保留的带面。初次改用原版实体半透明发光层实测后，尾迹仍显灰暗，该层的顶点着色器会计算方向光照。

## 修复

在装 mod 客户端解耦移植 IA 26.2 `Trail` 的环形历史与 `TrailRenderer` 的半透明连片。使用 26.2 原版半透明信标渲染层和自行生成的横向透明渐变，保留方块的深度遮挡。带面起点使用同帧的机体插值姿态，历史采样留在世界坐标。速度升高后可见带面变长，翼尖后的两侧逐渐反向卷绕，下游轻微下沉、扰动并淡出。远处降低卷绕细节。装 mod 的客户端用既有 v4 数据本地绘制尾迹，原版客户端只接收代理实体。

卷绕方向与下游下沉参考相反自旋的翼尖涡对。高速处的卷绕可见度是游戏视觉调校，同寿命下速度主要影响历史航迹长度。[FAA 尾流资料](https://www.faa.gov/air_traffic/publications/atpubs/aip_html/chap7_section_4.html) · [NASA Glenn 翼尖涡资料](https://www1.grc.nasa.gov/beginners-guide-to-aeronautics/downwash-effects-on-lift/)

## 验证

- 离线 Gradle 9.8.2 的 `test build docsCheck verifyReleaseJar verifyApiJar` 通过，436 项测试零失败。新用例覆盖历史长度随速度变化、长采样间隔断线、落地淡出、位置跳变断线、远坐标滚转贴合、近端细线、远端淡出和双侧反向卷绕。
- 本机回环专用服运行 `26.41.78+26.2`，加载七个现有载具包。`26.42.78+26.2` 客户端以 Sodium `0.9.2+mc26.2`、Iris `1.11.4+mc26.2` 默认渲染模式加入。探针让日蚀按两档速度直线飞行并录取客户端历史。收到 7.64 m/s 遥测时，24 tick 采样跨度为 9.60 格，截图可见两条细直尾迹。收到 38.22 m/s 遥测时，相同采样跨度为 48.00 格，截图可见翼尖连线与下游卷绕。客户端记录 `WAKE CLIENT PASSED`，双端正常退出。
- 截图和日志保存在本地 `build/wing-wake/`，截图位于 `client/screenshots/wing-wake-slow.png` 与 `client/screenshots/wing-wake-fast.png`。本地试飞客户端安装了与验证一致的 JAR，SHA-256 为 `973069738e8b345759bc56beeb9c0828cae49cfc0f91ec965c3b2f29ea61b3e1`。
