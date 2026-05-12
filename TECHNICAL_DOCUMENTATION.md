# ScriptedDriver 技术文档

本文档面向需要阅读、维护或扩展 **ScriptedDriver**（服务端 Mod ID：`scripteddriver`；可选客户端：`scripteddriver_client`）的开发者，按层次说明架构、数据流、指令、网络、Mixin、假玩家与可选客户端行为。

---

## 目录

1. [摘要](#1-摘要)
2. [运行环境与依赖](#2-运行环境与依赖)
3. [模组入口与包结构](#3-模组入口与包结构)
4. [架构总览](#4-架构总览)
5. [持久化数据：线路状态 RouteState](#5-持久化数据线路状态-routestate)
6. [路径平滑与采样：SmoothRoutePath](#6-路径平滑与采样-smoothroutepath)
7. [驾驶核心：DriverManager 与 ActiveDriver](#7-驾驶核心-drivermanager-与-activedriver)
8. [指令系统：ScriptedDriverCommands](#8-指令系统-scripteddrivercommands)
9. [假玩家与乘客逻辑](#9-假玩家与乘客逻辑)
10. [网络协议（S2C）](#10-网络协议s2c)
11. [Mixin 清单与语义](#11-mixin-清单与语义)
12. [客户端专用逻辑](#12-客户端专用逻辑)
13. [服务器 Tick 与执行顺序要点](#13-服务器-tick-与执行顺序要点)
14. [配置项与可调常量索引](#14-配置项与可调常量索引)
15. [已知限制与扩展建议](#15-已知限制与扩展建议)
16. [构建与本地运行](#16-构建与本地运行)

---

## 1. 摘要

**ScriptedDriver** 是一款面向 **Minecraft Java 1.20.1** 的 **Fabric** 模组，核心能力是：

- 在 **主世界（Overworld）** 持久化存储多条 **命名线路**，每条线路为三维路径点序列（`Vec3d` 列表）。
- 通过 **`/scripteddriver spawn`** 在指定线路起点生成任意注册实体类型（默认船），使其以可配置的 **方块/秒** 速度沿平滑路径行驶；实体 **无敌**，并可选用线路级 **无重力 / 循环** 等行为。
- 针对 **船** 与 **矿车**：通过 **Mixin** 与 **`DriverManager`** 与原版运动逻辑协作（脚本船跑 **完整** **`BoatEntity#updateVelocity`**，再在 **`BoatEntity.tick` 内紧跟 `updateVelocity()` 返回之后** **`applySteering`**，兼顾原版竖直物理并在位移积分前覆盖水平脚本速度；首位 **`ServerPlayer`** 驾驶位同理）。
- 可选第三参数 **`playerUUID`**：在可挂载的载具上加入 **`ScriptedDriverFakePlayer`**（继承 **`ServerPlayerEntity`** 的假玩家，皮肤走原版玩家同步，**原版客户端可见**），并通过 **`RideSkinPassengerOrdering`** 调整 **`Entity.passengerList`**，保证 **假人占首位、真人玩家占第二位**。
- **路径预览**：仅当玩家安装了可选客户端模组 **`scripteddriver_client`** 时，服务端才下发点列并在世界中绘制彩色预览；未安装则命令会提示安装说明（见 §8、`ServerPlayNetworking.canSend` 门控）。

文档后续章节对上述模块的实现细节、数据格式与扩展接口逐一说明。

---

## 2. 运行环境与依赖

| 项目 | 版本 / 说明 |
|------|-------------|
| Minecraft | `~1.20.1`（见 [`fabric.mod.json`](../src/main/resources/fabric.mod.json)） |
| Fabric Loader | `>= 0.19.2` |
| Java | `>= 17`（工程 `compileJava` 目标为 17；本地运行日志可能出现 Java 21，需与 Gradle/JDK 一致） |
| Fabric API | `fabric-api`（必需；用于命令注册、事件、客户端渲染事件、网络等） |

工程产出 **两个 JAR**：

| 模组 ID | `environment` | 产物（`./gradlew build`） |
|---------|---------------|---------------------------|
| **`scripteddriver`** | **`server`**（仅服务端/集成端服务端逻辑） | [`build/libs/scripteddriver-*.jar`](../build/libs/) |
| **`scripteddriver_client`** | **`client`**（可选） | [`client-addon/build/libs/scripteddriver-client-*.jar`](../client-addon/build/libs/) |

原版客户端只需连接安装了 **`scripteddriver`** 的服务器即可看到载具与假玩家；**`scripteddriver_client`** 仅增强预览与脚本船客户端插值。

---

## 3. 模组入口与包结构

### 3.1 入口类

| 入口类型 | 类 | 职责 |
|----------|-----|------|
| `main` | [`ScriptedDriver`](../src/main/java/com/dahuzhou/scripteddriver/ScriptedDriver.java) | 注册 `DriverManager`、`ScriptedDriverCommands`；监听实体加载以重同步脚本船标记；玩家断开时清理预览订阅 |
| `fabric-datagen` | [`ScriptedDriverDataGenerator`](../src/main/java/com/dahuzhou/scripteddriver/ScriptedDriverDataGenerator.java) | 数据生成（若存在生成逻辑则与此相关） |
| `client`（子工程） | [`ScriptedDriverClient`](../client-addon/src/main/java/com/dahuzhou/scripteddriver/client/ScriptedDriverClient.java) | 注册 S2C 接收器、`ClientTickEvents`、`RoutePreviewRenderer`；Mixin 仅作用于客户端 |

### 3.2 Java 包一览（逻辑分组）

| 包路径 | 内容 |
|--------|------|
| `command` | Brigadier 指令注册与执行 |
| `driver` | `DriverManager`、`ActiveDriver` |
| `world` | `RouteState`（PersistentState） |
| `path` | `SmoothRoutePath`（Catmull-Rom + 弧长） |
| `entity` | `RideSkinPassengerOrdering`（载具乘客顺序；名称历史遗留） |
| `fakeplayer` | `FakeClientConnection`、`ScriptedDriverFakePlayer` |
| `network` | 自定义 Fabric Play S2C 包 ID、发送工具类、`RoutePreviewWatchers`、`ScriptedDriverPlayNetworking`（`canSend` 门控） |
| `client`（`client-addon/`） | 预览渲染、船 UUID 追踪、客户端 Boat/Entity Mixin |
| `mixin`（服务端） | 对 `Entity`、`BoatEntity`、`AbstractMinecartEntity` 等的注入与 Accessor（**无 `net.minecraft.client` 引用**） |

---

## 4. 架构总览

下图概括 **从持久化线路到实体运动** 的主数据流（简化）。

```mermaid
flowchart TB
  subgraph persist [持久化]
    RS[RouteState Overworld NBT]
  end
  subgraph cmd [指令]
    SC[ScriptedDriverCommands]
  end
  subgraph drive [驾驶]
    DM[DriverManager]
    AD[ActiveDriver per entity UUID]
    SRP[SmoothRoutePath cache]
  end
  subgraph world_mc [原版世界]
    E[Entity Boat Minecart Other]
  end
  RS --> SC
  SC --> DM
  RS --> DM
  DM --> AD
  DM --> SRP
  DM --> E
  subgraph hooks [钩子]
    MX[Mixin Entity Boat Minecart]
  end
  MX --> DM
  MX --> E
```

- **线路读取**：任意维度执行命令时，通过 `RouteState.get(ServerWorld)` **统一读主世界** 中存储的线路数据（见 [§5](#5-持久化数据线路状态-routestate)）。
- **驾驶状态**：`DriverManager` 维护 `UUID -> ActiveDriver`，仅在服务端用于 steering。安装了 **`scripteddriver_client`** 的客户端通过 **S2C 包** 标记脚本船 UUID 以优化插值（见 [§10](#10-网络协议s2c)、[§12](#12-客户端专用逻辑)）；原版客户端不接收该包，仍依赖服务端写入的实体状态。

---

## 5. 持久化数据：线路状态 RouteState

**类**：[`RouteState`](../src/main/java/com/dahuzhou/scripteddriver/world/RouteState.java)  
**类型**：`PersistentState`，存储键 **`scripteddriver_routes`**。

### 5.1 存储位置策略

- **`getOverworldState(ServerWorld overworld)`**：要求传入世界必须为 **Overworld**，否则抛 `IllegalArgumentException`。
- **`get(ServerWorld anyWorld)`**：通过 `anyWorld.getServer().getWorld(World.OVERWORLD)` 取得主世界再加载状态。

因此：**所有线路名与点数据全局共享**（跨维度同服一份），与命令在执行世界的实体生成无关。

### 5.2 内存模型

| 字段 | 含义 |
|------|------|
| `Map<String, List<Vec3d>> routes` | 线路名 → 路径点列表（有序） |
| `Map<String, Boolean> routeLoops` | 是否闭环（首尾相接语义由路径模块处理） |
| `Map<String, Boolean> routeNoGravity` | 线路级无重力：影响 spawn 时 `Entity#setNoGravity` 与驾驶时速度是否含竖直分量 |
| `double defaultSpeedBlocksPerSecond` | 默认速度（方块/秒），默认 **4.0** |

### 5.3 NBT 形状（概要）

- 根：`defaultSpeed`（double）、`routes`（Compound）
- 每条线路：`points`（List of `{x,y,z}`）、`loop`、`noGravity`（boolean）

修改线路内容的方法均会 `markDirty()` 以触发保存。

### 5.4 辅助 API

- **`findNearestWaypoint`**：欧氏距离最近路径点，返回 1-based 索引（用于 `nearest` 等命令）。
- 其余：`addPoint`、`clearRoute`、`deleteRoute`、`setLoop`、`setNoGravity`、`copy`、`rename`、`reverse` 等（部分由指令封装）。

---

## 6. 路径平滑与采样：SmoothRoutePath

**类**：[`SmoothRoutePath`](../src/main/java/com/dahuzhou/scripteddriver/path/SmoothRoutePath.java)

### 6.1 作用

将 **稀疏控制点折线** 转为 **高密度采样折线**，并维护 **累计弧长数组** `cumLen`，支持：

- 根据实体位置近似投影到路径上的弧长参数 `s`
- 沿弧长前瞻采样目标点，用于朝向与速度方向

### 6.2 构造

- **`build(control, loop)`**：默认每段 **`STEPS_PER_SEGMENT = 14`** 步 Catmull-Rom 插值。
- **闭环**：段数 = `control.size()`；非闭环：段数 = `control.size() - 1`。
- 采样过稀或点数不足时返回 **empty path**（`totalLength == 0`），调用方需处理。

### 6.3 船专用前瞻：`boatLookaheadWorldPosition`

船在全服共享的平滑缓存外，再按实体当前位置在控制点上取 **前向窗口**（约 `BOAT_FORWARD_CONTROL_SEGMENTS` 段），用更高细分（`BOAT_STEPS_PER_SEGMENT`，在 `DriverManager` 中为 **52**）构建 **局部** `SmoothRoutePath`，得到更贴近弯道几何的前瞻点，减少大弯折线下单纯全局平滑带来的误差。

---

## 7. 驾驶核心：DriverManager 与 ActiveDriver

### 7.1 ActiveDriver

**类**：[`ActiveDriver`](../src/main/java/com/dahuzhou/scripteddriver/driver/ActiveDriver.java)

| 字段 | 含义 |
|------|------|
| `entityUuid` | 被驾驶的实体 |
| `routeName` | 线路名 |
| `worldKey` | 实体所在维度 |
| `speedBlocksPerSecond` | 速度（方块/秒） |
| `pathArcLength` | 当前沿平滑路径的弧长进度（用于投影与单调推进） |
| `stepHeightBeforeDrive` | 开始驾驶前记录的 `stepHeight`，结束时还原 |
| `boatSmoothedYaw` | **仅船**：服务端平滑偏航（度），初值为 **NaN** 表示未初始化 |

### 7.2 DriverManager 职责

**类**：[`DriverManager`](../src/main/java/com/dahuzhou/scripteddriver/driver/DriverManager.java)（单例 `get()`）

#### 船：脚本速度应用时机

- [`BoatEntityMixin`](../src/main/java/com/dahuzhou/scripteddriver/mixin/BoatEntityMixin.java) 在 **`BoatEntity.tick`** 中对 **`updateVelocity()`** 的 **`INVOKE … AFTER`** 调用 **`applySteering`**：先执行完整原版 **`updateVelocity`**（浮力、摩擦、乘客分支），再写入脚本速度，供本 tick 后续位移使用。**勿**再对同一船在同一 tick 注册 **`END_WORLD_TICK`** 二次 **`applySteering`**（会双倍推进 **`pathArcLength`**）。历史版本曾仅用 **`ServerTickEvents.END_WORLD_TICK`**，对驾驶位玩家/假人顺序不够稳，故改为 tick 内 **`updateVelocity` 之后**单点注入。

#### 公开方法（节选）

- **`start(ServerWorld, Entity, routeName, speed)`**：写入 `ActiveDriver`、提升 `stepHeight`（脚本过坎）、对船 **`BoatDriverSyncSender.broadcast(..., true)`**。
- **`applySteering(Entity)`**：单帧路径跟随与速度/朝向应用（船在 **`BoatEntityMixin`** 的 **`tick`** 中，于 **`updateVelocity()`** 的 **`INVOKE … AFTER`** 调用；矿车等在 **`EntityMixin` tick TAIL** 调用）。
- **`remove` / `endDriving`**：移除驱动、还原 stepHeight、广播船 scripted=false。
- **`isDriven(Entity)`**：UUID 是否在活跃表中。

#### 路径进度与终点

- 使用 **`advanceMonotonicPathS`** 等在闭环/开口路径上维护 **`pathArcLength`**，避免投影抖动导致倒退。
- **非循环**且接近总长 **`PATH_END_EPS`**：速度置零并 **`endDriving`**。
- **前瞻距离**：`PATH_LOOKAHEAD_MIN_BLOCKS + speedPerTick * 20 * PATH_LOOKAHEAD_SPEED_SCALE`（与速度相关）。

#### 无重力 vs 重力模式（`applyVelocityAndYaw`）

- **`noGravityRoute == true`**：速度方向为 **指向前瞻点的单位向量 × speedPerTick**，含竖直分量；俯仰根据运动向量计算。
- **`false`**：取水平分量指向前瞻；竖直速度保留实体当前 **`velocity.y`**（重力由原版积分），水平面内朝向目标。

#### 船朝向：`applyBoatFacing`

- 不直接一步到位设置 yaw，而是通过 **`boatSmoothedYaw`** 每 tick **限制最大转角** `boatMaxYawStepDegrees(speed)`（介于 `BOAT_YAW_MAX_STEP_MIN`～`MAX`）。
- 通过 **`BoatEntityAccessor`** 写入 **`boatYaw` / `boatPitch`**（私有字段），与实体 `yaw/pitch` 配合，使客户端插值更接近 Vanilla 船表现。

#### 其他实体

- **矿车**：[`AbstractMinecartEntityMixin`](../src/main/java/com/dahuzhou/scripteddriver/mixin/AbstractMinecartEntityMixin.java) 在 **`tick` TAIL** 调用 **`applySteering`**。
- **非船非矿车**：[`EntityMixin`](../src/main/java/com/dahuzhou/scripteddriver/mixin/EntityMixin.java) 在 **`tick` TAIL** 对 **`isDriven`** 且非船非矿车实体调用 **`applySteering`**。

### 7.3 平滑路径缓存

`DriverManager` 内 **`smoothPathCache`**：`routeName -> CachedSmoothPath`，以路径控制点指纹（`SmoothRoutePath.fingerprint`）与 loop 标志避免重复构建。

---

## 8. 指令系统：ScriptedDriverCommands

**类**：[`ScriptedDriverCommands`](../src/main/java/com/dahuzhou/scripteddriver/command/ScriptedDriverCommands.java)  
**注册**：`CommandRegistrationCallback.EVENT`，根节点 **`scripteddriver`**，权限 **`requires(source -> source.hasPermissionLevel(2))`**。

### 8.1 命令树（概要）

| 路径 | 说明 |
|------|------|
| `scripteddriver route add <name>` | 在执行位置追加一点到线路（无则创建） |
| `scripteddriver route clear <name>` | 清空点 |
| `scripteddriver route delete <name>` | 删除整条线路 |
| `scripteddriver route list` | 列出所有线路名与点数、loop/nogravity 标记 |
| `scripteddriver route loop <name> <bool>` | 设置闭环 |
| `scripteddriver route nogravity <name> <bool>` | 设置线路无重力模式 |
| `scripteddriver route view <name>` | 切换客户端预览（仅玩家执行有效；需本机安装 **`scripteddriver_client`**，否则报错提示） |
| `scripteddriver route nearest <name>` | 最近路径点信息 |
| `scripteddriver route pop <name>` | 删除末尾点 |
| `scripteddriver route delpoint <name> <index>` | 删除 1-based 索引点 |
| `scripteddriver route insert <name> <index>` | 在执行位置插入点 |
| `scripteddriver route move <name> <index>` | 将指定索引点移到执行位置 |
| `scripteddriver route copy <from> <to>` | 复制线路 |
| `scripteddriver route rename <old> <new>` | 重命名（同步预览 watcher） |
| `scripteddriver route reverse <name>` | 反转点序 |
| `scripteddriver route info <name>` | 展示线路信息（单次最多 `ROUTE_INFO_MAX_POINTS = 15` 个点） |
| `scripteddriver speed set <blocksPerSecond>` | 全局默认速度，`DoubleArgumentType.doubleArg(0.01, 128.0)` |
| `scripteddriver spawn <route>` | 默认实体 **`minecraft:boat`** |
| `scripteddriver spawn <route> <entityId>` | 指定实体类型 Identifier |
| `scripteddriver spawn <route> <entityId> <playerUUID>` | 额外加入 **假玩家**（`ServerPlayerEntity`）；第三参数 UUID **仅用于**向会话服务拉取皮肤，假人 **网络 UUID 与显示名** 由服务端单独生成（见 §9） |

### 8.2 `spawn` 行为摘要

1. 校验线路存在且非空；从注册表解析 `EntityType`。
2. 在 **第一点** `refreshPositionAndAngles`，若有第二点则用水平方向对准路径；`y + 0.01` 防止地面卡嵌。
3. **`setNoGravity`** 取自线路；**无敌**；初速度零。
4. **`world.spawnEntity`** 成功后，若带 **`skinPlayerUuid`**：用该 UUID 做 **`fillProfileProperties`** 查询，复制 **`textures`** 到 **新** `GameProfile`（**随机 UUID** + **≤16 字符**固定名，满足 `PlayerListS2CPacket` 与避免与在线玩家 **重复 UUID**），再 **`ScriptedDriverFakePlayer.joinWorldAndMount`**；失败则 **`discard`** 载具并抛出 **`NOT_RIDEABLE`**（实现见 [`ScriptedDriverCommands`](../src/main/java/com/dahuzhou/scripteddriver/command/ScriptedDriverCommands.java) 内 `buildFakePassengerProfile`）。
5. 对 **`MobEntity`**：**不清除 AI 禁用**（注释说明会影响速度）；仅 **`clearGoalsAndTasks`**、停导航、清目标。
6. **`DriverManager.start`** + 立即 **`applySteering`**（消除首帧延迟，尤其对船）。

### 8.3 与预览 Watchers 的联动

修改线路数据的命令在成功后会调用 **`RoutePreviewWatchers.onRouteDataChanged(server, routeName)`**，向正在预览该线路的玩家 **推送更新后的点列**。

---

## 9. 假玩家与乘客逻辑

### 9.1 `ScriptedDriverFakePlayer`（`ServerPlayerEntity`）

**类**：[`ScriptedDriverFakePlayer`](../src/main/java/com/dahuzhou/scripteddriver/fakeplayer/ScriptedDriverFakePlayer.java)、[`FakeClientConnection`](../src/main/java/com/dahuzhou/scripteddriver/fakeplayer/FakeClientConnection.java)

- 思路参考 Carpet 等模组：使用 **`FakeClientConnection`**（经 **`ClientConnectionChannelAccessor`** 写入 **`EmbeddedChannel`**，随 Loom 重映射，避免对 Yarn 字段名字符串反射在 intermediary 环境下 `NoSuchFieldException`）+ **`PlayerManager.onPlayerConnect`**，使实体作为 **已连接玩家** 进入世界，从而 **原版客户端** 能正确同步玩家模型与皮肤（无需自定义实体类型或自定义 profile 包）。
- **`joinWorldAndMount`**：`GameMode.CREATIVE`（**不用旁观**：假人经排序常占船 **首位乘客**，旁观会导致原版船 tick 抵消脚本速度）、`abilities.flying = false` 并 **`sendAbilitiesUpdate`**、无敌、静音、不显示名称，然后 **`startRiding(vehicle, true)`**；若失败则 **`PlayerManager.remove`** 并返回 false。
- **`tick`**：骑乘且载具处于脚本驾驶时，将 **yaw / bodyYaw / headYaw / pitch** 与 **`prev*`** 对齐载具，避免假人头部固定看向一处。
- **`GameProfile` 名长度**：协议中玩家名 **最多 16 字符**；假人必须使用短占位名（如 `Driver`），**不得**使用 `modid + "_skin"` 等超长字符串，否则编码 **`PlayerListS2CPacket`** 会失败并踢断客户端。
- **UUID**：假人实体使用 **独立随机 UUID**，与第三参数皮肤 UUID **分离**，以便第三参数与当前在线玩家相同时也能正常加入玩家列表。
- **注意**：假人会出现在 **玩家列表（TAB）** 与在线统计中，行为与常见“假人”模组一致；若需隐藏需另行 mixin（未包含在本模板中）。

### 9.2 乘客顺序：`RideSkinPassengerOrdering`

**类**：[`RideSkinPassengerOrdering`](../src/main/java/com/dahuzhou/scripteddriver/entity/RideSkinPassengerOrdering.java)（类名历史遗留）

- 触发：**服务端** + **`DriverManager.isDriven(vehicle)`** + 载具为 **`BoatEntity`** 或 **`AbstractMinecartEntity`**。
- 若车上同时存在 **`ScriptedDriverFakePlayer`** 与 **其它 `ServerPlayerEntity`（真人）**，且快照中 **假人不在 index 0**：
  - 通过 **`EntityPassengersAccessor`** 读写 **`passengerList`**
  - **复制为可变列表** → `remove(dummy)` → `add(0, dummy)` → **`ImmutableList.copyOf`** 写回  
- 异常或 `remove` 失败时 **回退** 到一次性全体下车再上车（并打日志）。

---

## 10. 网络协议（S2C）

通过 **Fabric ServerPlayNetworking** 发送。**仅当** `ServerPlayNetworking.canSend(player, channel)` 为 true 时才向该玩家发包（封装见 [`ScriptedDriverPlayNetworking`](../src/main/java/com/dahuzhou/scripteddriver/network/ScriptedDriverPlayNetworking.java)）。未安装 **`scripteddriver_client`** 的客户端不会注册对应接收端，**不会收到**这些包（亦无必要流量）。

可选客户端模组在 [`ScriptedDriverClient`](../client-addon/src/main/java/com/dahuzhou/scripteddriver/client/ScriptedDriverClient.java) 中 **`registerGlobalReceiver`**；频道 ID 与 [`ClientNetworkingIds`](../client-addon/src/main/java/com/dahuzhou/scripteddriver/client/ClientNetworkingIds.java) 必须与 **`BoatDriverPackets` / `RoutePreviewPackets`** 的命名空间与路径一致（`scripteddriver:boat_scripted`、`scripteddriver:route_preview`）。

### 10.1 `scripteddriver:boat_scripted`

**定义**：[`BoatDriverPackets`](../src/main/java/com/dahuzhou/scripteddriver/network/BoatDriverPackets.java)  
**发送**：[`BoatDriverSyncSender`](../src/main/java/com/dahuzhou/scripteddriver/network/BoatDriverSyncSender.java)

| 字段 | 类型 | 含义 |
|------|------|------|
| UUID | UUID | 船实体 UUID |
| boolean | boolean | 是否处于脚本驾驶 |

**客户端（可选）**：[`ClientBoatScriptedTracker`](../client-addon/src/main/java/com/dahuzhou/scripteddriver/client/ClientBoatScriptedTracker.java) 记录 UUID；用于 **客户端 Mixin** 判定“脚本船”、同步 **`boatYaw`** 插值初值。

### 10.2 `scripteddriver:route_preview`

**定义**：[`RoutePreviewPackets`](../src/main/java/com/dahuzhou/scripteddriver/network/RoutePreviewPackets.java)  
**发送**：[`RoutePreviewSender`](../src/main/java/com/dahuzhou/scripteddriver/network/RoutePreviewSender.java)

| 字段 | 含义 |
|------|------|
| `active` (boolean) | 是否开启预览 |
| 若 active：`loop` (boolean)、`VarInt n`、`n × (double x,y,z)` | 路径点 |

**客户端（可选）**：写入 **`RoutePreviewState`**，由 **`RoutePreviewRenderer`** 绘制。

---

## 11. Mixin 清单与语义

### 11.1 服务端（`scripteddriver`）

配置文件：[`scripteddriver.mixins.json`](../src/main/resources/scripteddriver.mixins.json)

| Mixin | 目标 | 作用 |
|-------|------|------|
| **`EntityMixin`** | `Entity` | **`tick` TAIL**：脚本船/矿车调用 **`RideSkinPassengerOrdering`**；其它脚本实体 **`applySteering`** |
| **`BoatEntityMixin`** | `BoatEntity` | **仅服务端脚本驾驶**：**tick HEAD** 清零 **`yawVelocity`**；**`updateVelocity` 前** 桨动画；**`updateVelocity()` INVOKE AFTER** **`applySteering`**；**tick TAIL** 清零 **`yawVelocity`**、**`setInputs(false,...)`** |
| **`AbstractMinecartEntityMixin`** | `AbstractMinecartEntity` | **tick TAIL**：`isDriven` 则 **`applySteering`** |
| **`BoatEntityAccessor`** | `BoatEntity` | 读写 **`boatYaw` / `boatPitch`**（供 `DriverManager` 写服务端船朝向） |
| **`EntityPassengersAccessor`** | `Entity` | 读写 **`passengerList`**（`ImmutableList<Entity>`） |

### 11.2 可选客户端（`scripteddriver_client`）

配置文件：[`scripteddriver_client.mixins.json`](../client-addon/src/main/resources/scripteddriver_client.mixins.json)

| Mixin | 目标 | 作用 |
|-------|------|------|
| **`EntityClientMixin`** | `Entity` | **`isLogicalSideForUpdatingMovement`**：若 **`ClientBoatScriptedTracker`** 标记该船 UUID，则返回 **false**（客户端插值与脚本船一致） |
| **`BoatEntityClientMixin`** | `BoatEntity` | 客户端脚本船：清零 **`yawVelocity`**、**`setInputs`** 全 false（与旧版单体 JAR 行为一致） |
| **`BoatEntityAccessor`**（client 包） | `BoatEntity` | 与 Accessor 同名接口，供客户端子工程读写 **`boatYaw` / `boatPitch`** |

---

## 12. 客户端专用逻辑（`scripteddriver_client` 子工程）

### 12.1 `ClientBoatScriptedTracker`

- 维护 **脚本船 UUID 集合**（由 S2C **`boat_scripted`** 更新）。
- **`flushPendingBoatInterpSync`**：每帧尝试把 **`boatYaw`** 与实体 yaw 对齐（生成后首包顺序问题）。

### 12.2 路径预览

- **`RoutePreviewState`**：当前是否预览、是否 loop、点列。
- **`RoutePreviewRenderer`**：注册在 **`WorldRenderEvents.BEFORE_DEBUG_RENDER`**，使用 **`RenderLayer.getLines()`** 绘制折线与节点圆（颜色：起点青、终点橙、中间红、线段绿）。
- **`SmoothRoutePath`**：客户端子工程通过 Gradle **`sourceSets.main.java.srcDir`** 复用根目录下 **同一份** [`SmoothRoutePath`](../src/main/java/com/dahuzhou/scripteddriver/path/SmoothRoutePath.java) 源码以绘制与服务器一致的平滑线（不依赖服务端 mod 类）。

---

## 13. 服务器 Tick 与执行顺序要点

理解以下顺序有助于调试“首帧错位”“船被乘客改写速度”等问题：

1. 实体 **`tick()`**（含 **`BoatEntity.tick`**）：服务端 **`updateVelocity` 前** 桨动画；**完整 `updateVelocity()`** 后 **`applySteering`**；**`tick` TAIL** 清零输入；客户端（若安装 **`scripteddriver_client`**）对标记 UUID 的船做输入/偏航角清零。
2. **`EntityMixin`** 在实体 **tick TAIL**：船/矿车只做乘客排序；非船矿 **`applySteering`**（若适用）。

**生成瞬间**：`spawn` 末尾立刻调用一次 **`applySteering`**，缩短首帧到 **`BoatEntity` 下一 tick 内 `updateVelocity()` 之后**再 **`applySteering`** 之间的空窗期。

---

## 14. 配置项与可调常量索引

模组当前 **无独立配置文件**；下列为代码内关键常量（节选，便于调参）。

| 位置 | 常量 | 含义 |
|------|------|------|
| `DriverManager` | `PATH_LOOKAHEAD_*`、`LOOP_SEAM_*` | 前瞻与闭环接缝 |
| `DriverManager` | `BOAT_*`（窗口、步数、偏航步进上下限） | 船专用平滑与转向 |
| `SmoothRoutePath` | `STEPS_PER_SEGMENT` | 全局平滑默认密度 |
| `BoatEntityMixin` | `SCRIPTED_PADDLE_MIN_VEL_SQ` | 低于则视为静止、不强制开桨 |
| `ScriptedDriverCommands` | `ROUTE_INFO_MAX_POINTS` | info 单次展示点数上限 |

---

## 15. 已知限制与扩展建议

1. **`RouteState` 仅存 Overworld**：其它维度命令仍读写同一数据集；若需分维度线路需改存储键或架构。
2. **皮肤 UUID**：`fillProfileProperties` 失败时可能仍显示默认皮肤；依赖 Mojang 会话可用性。
3. **乘客列表手写**：依赖 Yarn 字段名 **`passengerList`**；跨版本迁移需核对映射。
4. **实体类型**：`spawn` 未校验实体是否适合路径（如碰撞体积）；扩展可做类型白名单或预检。
5. **性能**：极长线与实体数量大时，`SmoothRoutePath` 构建与 `closestS` 成本上升；可按世界分区或降低采样精度优化。
6. **假人与 TAB**：`ScriptedDriverFakePlayer` 会计入在线玩家列表；需要隐藏或排除统计时需额外开发。

---

## 16. 构建与本地运行

```bash
./gradlew build          # 服务端 scripteddriver + 可选客户端 scripteddriver-client（assemble 依赖子工程 remapJar）
./gradlew runClient      # 客户端开发环境（根工程 `modLocalRuntime` 已包含 client-addon，便于预览与脚本船客户端逻辑）
./gradlew runServer      # 服务端开发环境（若已配置）
```

| 产物 | 路径 |
|------|------|
| 服务端 | **`build/libs/scripteddriver-*.jar`** |
| 可选客户端 | **`client-addon/build/libs/scripteddriver-client-*.jar`** |

模组元数据与版本来自 Gradle **`processResources`** 对各自 **`fabric.mod.json`** 的变量替换。

---

## 附录 A：关键类文件索引

| 主题 | 路径 |
|------|------|
| 主初始化（服务端） | `src/main/java/com/dahuzhou/scripteddriver/ScriptedDriver.java` |
| 客户端初始化（可选） | `client-addon/src/main/java/com/dahuzhou/scripteddriver/client/ScriptedDriverClient.java` |
| 指令 | `src/main/java/com/dahuzhou/scripteddriver/command/ScriptedDriverCommands.java` |
| 驾驶 | `src/main/java/com/dahuzhou/scripteddriver/driver/DriverManager.java` |
| 线路存储 | `src/main/java/com/dahuzhou/scripteddriver/world/RouteState.java` |
| 平滑路径 | `src/main/java/com/dahuzhou/scripteddriver/path/SmoothRoutePath.java` |
| 假人与连接 | `fakeplayer/ScriptedDriverFakePlayer.java`、`fakeplayer/FakeClientConnection.java` |
| 乘客排序 | `entity/RideSkinPassengerOrdering.java` |
| 网络 | `network/*Packets.java`、`*Sender.java`、`RoutePreviewWatchers.java`、`ScriptedDriverPlayNetworking.java` |
| Mixin（服务端） | `src/main/java/com/dahuzhou/scripteddriver/mixin/*.java` |
| Mixin（客户端） | `client-addon/src/main/java/com/dahuzhou/scripteddriver/mixin/client/*.java` |
| 资源 | `src/main/resources/fabric.mod.json`、`client-addon/src/main/resources/fabric.mod.json`、各 `*.mixins.json` |

---

*文档版本与仓库代码同步；若行为与本文不符，以当前分支源码为准。*
