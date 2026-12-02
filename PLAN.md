# PLAN.md — Fly Me to the Mcoo 进度与路线图

> 维护规则：
> 1. 本文件是**唯一活态进度事实源**，原地覆写；完成项只保留单行摘要，不写流水账。
> 2. 任意时刻仅展开 1 个 Active 阶段；其余阶段保持单行概览。
> 3. 不重复粘贴 D1–D17 决策表与历史调研（见 `REQUIREMENTS.md` §9 与 `docs/archive/FEASIBILITY.md`）。
> 4. 任何验证结论均须附 `docs/evidence/` 可复核证据。

---

## 1. 当前状态

- **日期**：2026-12-02
- **当前版本**：`26.10.5+26.2`（唯一事实源：`gradle.properties`；HiOre 依赖 `26.45.52+26.2`）
- **当前阶段**：**Stage 0 — 前期技术验证（PoC）收尾（Active）**
- **定位策略**：现有代码作为**前期技术验证原型**，已证实核心创意与 26.2 技术路径可行（G1–G5 与浏览器 GUI 主链路均有实机证据）；补完剩余 5 项关键技术验证（**T1–T5**）后，即**全面转向通用载具平台（1 包 1 载具 `.zip` 驱动、能搬尽搬 Immersive Aircraft）正式开发**。
- **同步状态**：已推送至 `origin/main`（SSH）并接入 Alioth 项目中枢（`flymetothemcoo`）。
- **下一步**：依次收尾 Stage 0 剩余技术验证 **T1 → T2 → T3 → T4（G6）→ T5**，然后进入 **Phase 1：冻结 `VEHICLE_PACK_SPEC.md`**。

---

## 2. 总体路线图

### 前期技术验证（PoC）
- [x] **Stage 0.1 — 前期调研与需求冻结**：IA 1.21.1/26.2 分支、HiOre、MC 26.2/Fabric API 核对，D1–D17 确认（2026-11-30 ~ 2026-12-02）。
- [ ] **Stage 0.2 — 技术验证（Active）**：G1–G5 核心原型已通过；待补完面向平台化的 5 项剩余技术验证（T1–T5），随后冻结原型代码。

### 通用载具平台化开发（PoC 退出后全面启动）
- [ ] **Phase 1 — 平台规格冻结**：落档 `VEHICLE_PACK_SPEC.md`（**1 包 1 载具 `.zip`**、`packs/*.zip`、`<pack_id>:<vehicle_id>`、仅服主手动投放、`license`/`author` 与必填经济/燃料/类型声明、绝对 Y 最大高度、自定义第一/第三人称相机、统一碰撞箱、五版本独立、schema v3 / 协议 v3）。
- [ ] **Phase 2 — 载具包引擎与资产分发层**：`.zip` 安全校验/单包隔离原子热加载、D13 删除清理、`.bbmodel`+外置纹理按 SHA-256 真差量分片与当前服务器隔离缓存。
- [ ] **Phase 3 — 完整移植 IA 核心（物理 / 动画 / 相机 / 统一碰撞箱）与多模型渲染**：贯彻能搬尽搬 IA 26.2（`AircraftEntity`/`EngineVehicle`/`VehicleStat`、`BBAnimationVariables`+mXparser、`MouseFlight`/`VehicleCameraTransform`/`CameraMixin`、`BoundingBoxDescriptor` 映射代理碰撞箱），动态 `entity ↔ definitionId` 绑定与伤害映射。
- [ ] **Phase 4 — 平台级机库 GUI、经济与安全收口**：多包筛选、研发/制造/维修/燃料/召唤/收纳、销毁 10s/二步确认服务端 token、限频防重放与 OP 管理命令。
- [ ] **Phase 5 — 兼容压测与正式发布**：原版+装 mod 混服稳定性、Sodium/Iris 复验、剥离开发测试钩子、100 实例/带宽最终验收、平台不内置第三方模型与 GPL/LGPL 合规发布。
- [ ] **Phase 6 — 生态扩展**：`GROUND` 地面载具解析器与操控物理、独立示例载具包。

---

## 3. Active 阶段：Stage 0.2 — 前期技术验证收尾

### 3.1 已完成的核心技术验证（G1–G5 + 原型 GUI）

| ID | 验证项 | 状态 | 可复核证据与结论 |
| :--- | :--- | :--- | :--- |
| G1 | 空 mod 服务端 + 原版 26.2 客户端进服 | done | `docs/evidence/G1-server-start.log`、`G1-build.txt`；零同步 registry 污染，原版客户端正常登录游玩 |
| G2 | 代理实体 + 单驾驶员 + owner-only + 红/黄发光 | done | `docs/evidence/G2-proxy.md`；幼年快乐恶魂（红）/矿车（黄）隔离、NBT 锁定与服务端 `UseEntityCallback` 校验通过（聚焦态手动右键留待复验） |
| G3 | `.bbmodel` 世界渲染 + HiOre `OreModelPreview` PIP + Sodium/Iris | done | `docs/evidence/G3-render.md`；HiOre `26.45.52+26.2` 落地 `OreModelPreview` + `setChromeVisible(false)`；Sodium 0.9.2 + Iris 1.11.4、mXparser 动画与 48 格 LOD 实机通过 |
| G4 | 服务端权威物理 + 燃料/耐久 + 四角 HUD + SavedData 持久化/自愈 | done | `docs/evidence/G4-G5-phase4.md`；20 Hz 输入、燃料滑行、HUD 四角像素/OCR 量化、`vehicles.dat` 重启自愈与 `VehicleStoreTest`/`CraftSlotPersistenceTest` 通过 |
| G5-PoC | 配置读取/schema 迁移 + 浏览器式 GUI 主链路 + 模型字节下发原型 | done | `docs/evidence/G4-G5-phase4.md`；v1→v2 迁移测试、浏览器三页 GUI 实机截图、真实按钮激活、研发/提交/制造/维修/召唤全链路与 `ModelDataPayload` 落盘原型通过 |

### 3.2 转向平台化前必须补完的剩余技术验证（T1–T5）

> 目标：只验证**决定平台架构是否成立**的关键技术细节；业务打磨项（销毁 10s token、完整 OP 管理命令/限频、多包筛选 UI 等）不在原型上返工，留待 Phase 2–4 按平台架构一次性实现。

| ID | 剩余技术验证项 | 状态 | 为什么必须先验 / 通过标准 |
| :--- | :--- | :--- | :--- |
| **T1** | 单代理类型多模型动态渲染绑定 | pending | 当前 `FlyMeToTheMcooClient` 按 `HAPPY_GHAST`/`MINECART` 硬绑两个模型；须验证服务端同步 `entityId ↔ definitionId` 后，同一 `HappyGhast` 代理在世界中能同时渲染多种不同载具模型（如同时显示 `bamboo_hopper` 与 `biplane`），且客户端零硬编码 |
| **T2** | 1 包 1 载具 `.zip` 磁盘资产（含外置 `.png` 纹理）真差量分发 + 单包隔离热加载 + D13 清理 | pending | 当前模型字节仍从 jar `/assets/` 读取且每次开 GUI 全量发包；须验证从 `config/flymetothemcoo/packs/*.zip` 磁盘解析 `.bbmodel`+外置纹理、客户端 hash 协商仅下发缺失/变更资产、单包损坏隔离并保留旧快照、删除包 `reload` 后立即清理代理实体/实例/制造槽 |
| **T3** | IA 核心移植验证（统一代理实体碰撞箱 + 自定义第一/第三人称相机 + 物理变量动画） | pending | 须在平台化前实测验证两项高风险点：（1）载具包碰撞箱（`BoundingBoxDescriptor`）直接映射到原版代理实体（Mixin 覆写尺寸 + 验证原版客户端侧碰撞/方块放置一致性，确认不出现原版视角不一致导致卡方块掉血）；（2）IA 26.2 `MouseFlight`/`VehicleCameraTransform`/`CameraMixin` 与自定义第一人称驾驶位/第三人称距离在代理实体上可正常工作且不破坏原版视角 |
| **T4（G6）** | 双端打包、HiOre 服务端隔离与 GPL/LGPL 合规 | pending | 当前 `fabric.mod.json` 通用依赖 `hiore` 且 `build.gradle` 内嵌 HiOre，与 `NOTICE`“独立分发”声明及 client-only 边界冲突；须定案双端打包策略并实测**纯专用服务器**与**客户端**均可无错加载、原版客户端可进服、许可证与 `NOTICE` 严格一致 |
| **T5** | 服务端 tick 与资产同步带宽基线实测 | pending | 当前性能与带宽数据仍为估算；须对 100 实例实测服务端 tick 耗时，以及首次/差量模型与纹理同步字节数，记录到 `docs/evidence/` 作为平台化性能基线 |

### 3.3 退出 Stage 0（进入平台化）的条件

1. T1–T5 全部通过并在 `docs/evidence/` 留存可复核日志/截图/数据；
2. 无阻碍载具包平台的未知 MC 26.2 / Fabric / HiOre / IA 移植技术盲区；
3. 随后冻结当前原型实现，启动 **Phase 1（编写并冻结 `VEHICLE_PACK_SPEC.md`）**。

---

## 4. 关键里程碑记录

| 日期 | 里程碑 |
| :--- | :--- |
| 2026-11-30 | 完成 IA / HiOre / MC 26.2 / Fabric API 调研与 D1–D14 冻结；纠错发现 IA 官方 26.2 分支已适配 `SubmitNodeCollector`，改为复用而非重写 |
| 2026-11-30 | 通过 G1（原版 26.2 客户端进服零 registry 污染）与 G2（幼年快乐恶魂/矿车代理、发光、owner-only） |
| 2026-11-30 | 完成 HiOre 跨仓 3D 预览扩展（`26.44.52` → `26.45.52` 含 `setChromeVisible`），通过 G3（`.bbmodel` 世界/PIP 渲染、Sodium/Iris、动画与 LOD） |
| 2026-11-30 | 修订 D7（取消 CD/队列/离线等待，所见即所得即时完成），确定浏览器式三页 GUI 与 schema v2 |
| 2026-12-01 | 完成 G4（物理/燃料/HUD 四角/SavedData 持久化自愈）、G5 原型（配置迁移/模型分发缓存）与 Phase 4 原型 GUI 全链路实机验证（版本 `26.10.5+26.2`） |
| 2026-12-01 | 作废 D12（改为单一生存服，取消跨服与 G7）；明确转型为“通用载具平台（1 包 1 载具 `.zip`、能搬尽搬 IA）”，接入 `docsCheck` 门禁 |
| 2026-12-02 | 文档精简与规划收口：归档 `FEASIBILITY.md` 与 `HIORE_3D_PREVIEW_REQUIREMENTS.md` 至 `docs/archive/`；补齐 D15–D17（IA 复用、1 包 1 载具治理、统一碰撞箱/绝对 Y/相机）；确立“Stage 0 补完 T1–T5 → Phase 1–6 平台化开发”双段路线图并接入 Alioth |
