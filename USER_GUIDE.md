# ScriptedDriver 使用文档

面向玩家与服主：从 **`/scripteddriver` 指令**出发说明用法，并补充环境、概念与常见问题。开发者架构见仓库内其他技术文档。

---

## 1. 根指令与权限

| 项目 | 说明 |
|------|------|
| 根命令 | `/scripteddriver`（游戏内可 Tab 补全子命令） |
| 权限 | 执行者需 **权限等级 2**（与原版 OP 等级一致；单机开作弊或授予对应权限） |
| 数据存储 | 线路数据保存在 **主世界（Overworld）** 的持久化存档中；任意维度执行的 `route` 子命令都读写同一份线路库，但 **取点坐标** 为执行者 **当前所在维度** 中的位置 |

---

## 2. 指令树总览

```
/scripteddriver
├── route …          （线路）
├── speed …          （速度）
├── spawn …          （生成司机实体组）
├── start <driverId>
├── stop <driverId>
├── remove <driverId>
└── nearestdriver
```

以下各节按分支列出 **完整语法** 与 **行为要点**。

---

## 3. `/scripteddriver route` — 线路

线路由 **命名** 与 **有序路径点** 组成；`add` 会在尚无该名时 **自动创建** 线路。路径点序号为 **从 1 开始** 的正整数。

| 子命令 | 语法 | 作用 |
|--------|------|------|
| **add** | `route add <name>` | 在当前站立位置向线路 `<name>` **追加** 一个路径点 |
| **clear** | `route clear <name>` | 清空该线路所有点（线路仍存在） |
| **delete** | `route delete <name>` | 删除整条线路 |
| **list** | `route list` | 列出所有线路名、点数、是否循环、是否无重力、当前有效速度及是否使用专属速度 |
| **loop** | `route loop <name> <true\|false>` | 是否首尾循环行驶 |
| **nogravity** | `route nogravity <name> <true\|false>` | **无重力模式**：`true` 时实体不受重力；`false` 时受重力、以水平转向为主，可跨上一格方块（见游戏内反馈说明） |
| **view** | `route view <name>` | **世界内预览**（仅 **玩家** 执行有效）：切换该线路的持续预览；需 **客户端安装本模组** 且能接收网络包，否则会提示无法预览 |
| **nearest** | `route nearest <name>` | 根据执行者位置，查询该线路上 **直线距离最近** 的路径点序号与坐标 |
| **pop** | `route pop <name>` | 删除 **最后一个** 路径点 |
| **delpoint** | `route delpoint <name> <index>` | 删除第 `<index>` 个点（1 起算） |
| **insert** | `route insert <name> <index>` | 在当前位置 **插入** 为第 `<index>` 个点；`<index>` 可为「现有长度 + 1」表示接在末尾 |
| **move** | `route move <name> <index>` | 将第 `<index>` 个点 **移动到** 当前站立坐标 |
| **copy** | `route copy <from> <to>` | 复制线路（点列、循环、无重力、专属速度一并复制）到 `<to>`；`<to>` 须尚不存在 |
| **rename** | `route rename <old> <new>` | 重命名；`<new>` 须不存在且不能与 `<old>` 相同 |
| **reverse** | `route reverse <name>` | 倒序路径点 |
| **info** | `route info <name>` | 显示循环、无重力、速度及 **至多前 15 个** 点的坐标 |

**预览颜色提示**（`route view` 开启时）：绿线为路径；起点偏青、终点偏橙、中间段偏红；编辑线路后预览会刷新。

---

## 4. `/scripteddriver speed` — 速度

速度单位为 **方块/秒**，有效范围 **0.01～128.0**（与命令注册一致）。

| 子命令 | 语法 | 作用 |
|--------|------|------|
| **set（全局）** | `speed set <blocksPerSecond>` | 设置 **默认速度**（无专属覆盖的线路均使用） |
| **set（线路）** | `speed set <route> <blocksPerSecond>` | 为指定线路设置 **专属速度**（线路须已存在） |
| **clear** | `speed clear <route>` | 清除该线路的专属速度，改回跟随全局默认 |

---

## 5. `/scripteddriver spawn` — 生成司机组

在 **线路第一个路径点** 附近生成 **牵引实体**（及可选 **Nifty 车厢**、**假玩家乘客**），并登记一个 **司机编号**。生成后需再执行 **`start`** 才会沿路径行驶。

**默认牵引实体**：未写实体参数时为 `minecraft:boat`。

### 5.1 语法变体

1. **仅线路 + 默认船**  
   `spawn <route>`

2. **线路 + 实体类型**  
   `spawn <route> <entity>`  
   `<entity>` 为实体 ID，例如 `minecraft:horse`、`minecraft:chest_minecart`。

3. **线路 + 实体 + 假玩家皮肤来源 UUID**  
   `spawn <route> <entity> <playerUUID>`  
   会尝试在牵引体上挂载 **假玩家**，皮肤来自该 UUID 对应玩家（需会话服务可查询；失败则命令失败并回滚生成）。

4. **带 Nifty 车厢（须安装兼容的 Nifty Carts）**  
   - 有假玩家：  
     `spawn <route> <entity> <playerUUID> <cart> [<wood>]`  
   - 无假玩家：  
     `spawn <route> <entity> <cart> [<wood>]`  
   - `<cart>`：Nifty 可牵引车厢实体 ID（如 wagon、animal_cart、supply_cart 等，以模组为准）。  
   - `<wood>`：木种单词，如 `oak`、`birch`、`dark_oak`；省略时车厢为默认木种（游戏反馈中为 oak）。  
   若未装 `niftycarts` 或实体不是可牵引车厢、挂接失败等，会抛出对应中文错误提示。

**实体 ID 示例**：车厢请使用注册表中的实体类型 ID，例如 `niftycarts:animal_cart`（不是物品 ID `niftycarts:oak_animal_cart`）。牵引体一般为 `minecraft:horse` 等。

**Nifty `pullEntities` 白名单**：若在 Nifty Carts 配置里为某类车厢设置了 **非空的** `pullEntities` 列表，则只有列表中的实体类型可以拉车（格式与注册表一致，如 `minecraft:horse`）。列表为空时沿用模组默认规则。若马无法挂接车厢，请检查该项是否包含你使用的牵引实体 ID。

**排查「假玩家接入失败」**：若聊天提示该错误，说明在假玩家加入世界时发生了异常；请打开服务端或单人存档的 `logs/latest.log`，搜索 `scripteddriver` 或同一时刻的 `ERROR` 堆栈，通常可定位到与其它模组在「玩家连接」事件中的冲突。

### 5.2 生成行为摘要

- 线路须 **已存在且至少 1 个点**。
- 牵引体生成在 **首点**，朝向大致沿 **首点 → 第二点** 的水平方向（仅一点时用执行者朝向）。
- 若线路开启 **无重力**，牵引体与车厢会 `setNoGravity(true)`；实体 **无敌**。
- 成功后会反馈 **司机编号**（见下节）及速度；Nifty 场景下会说明车厢与牵引已挂钩。

---

## 6. 司机控制：`start` / `stop` / `remove` / `nearestdriver`

| 命令 | 语法 | 作用 |
|------|------|------|
| **start** | `start <driverId>` | 开始沿登记线路行驶；`driverId` 为 **0～9999** 的整数（内部格式化为四位，如 `5` → `0005`） |
| **stop** | `stop <driverId>` | **暂停**；可再次 `start` 继续 |
| **remove** | `remove <driverId>` | 移除该司机组相关实体 |
| **nearestdriver** | `nearestdriver` | 在当前维度查找 **离你最近的、已加载** 的司机组并报告编号与线路名；若维度无登记或附近无加载实体会有相应提示 |

**维度**：`start` / `stop` / `remove` 须在 **该司机注册所在维度** 执行，否则会提示在另一维度。

**状态**：已在行驶中的司机再次 `start` 会失败；未在行驶时 `stop` 会失败。牵引实体死亡或不存在时无法 `start`。

---

## 7. 模组做什么（概念小结）

- **线路（route）**：命名的一组 3D 路径点，保存在世界中。
- **司机（driver）**：与牵引实体（及可选车厢、假人）绑定的会话，用 **四位数字编号** 管理开始、暂停、移除。
- **客户端**：同一 JAR 含服务端逻辑与客户端功能（如 **线路预览**、脚本船相关表现）；**Mod ID**：`scripteddriver`。

---

## 8. 环境与依赖

| 项目 | 要求 |
|------|------|
| Minecraft | **1.20.1** |
| 加载器 | **Fabric** |
| Fabric API | **必须** |
| Java | **17+** |
| 可选 | **Nifty Carts**（`niftycarts`）：车厢相关 `spawn` 参数需要 |

---

## 9. 安装要点

- **客户端 / 服务端**：将 `scripteddriver-版本.jar` 放入对应 `mods`，并安装 Fabric API。  
- **多人**：服务端与客户端建议使用 **相同版本** JAR；**预览** 依赖客户端模组与网络包。  
- **旧分包**：若曾单独安装 `scripteddriver_client` 等旧客户端包，请 **删除**，只保留当前统一 JAR，避免 Mixin 冲突。

---

## 10. 常见问题

1. **`route view` 无法预览**  
   本机未装 `scripteddriver`、版本不一致，或服务端未加载模组。

2. **Nifty 相关报错**  
   安装兼容 1.20.1 的 Nifty Carts；检查马是否可骑乘、驯服、`pullEntities` 等配置。

3. **`nearestdriver` 无结果**  
   当前维度无登记司机，或牵引体/车厢/假人 **未在加载区块** — 请靠近后再试。

4. **Windows 开发：`runServer` 无法删 log**  
   关闭占用 `run/logs` 的进程或编辑器，必要时 `.\gradlew.bat --stop` 后在无占用下清理 `run\.fabric` 等。

---

## 11. 构建与许可

源码构建（Windows 示例）：

```text
.\gradlew.bat build
```

产物：`build/libs/scripteddriver-版本号.jar`。许可以仓库 `LICENSE` 与 `fabric.mod.json` 为准（模板多为 **CC0-1.0**）。
