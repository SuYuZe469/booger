# Booger 使用教程

## 1. 安装

1. 装好 Fabric Loader（Minecraft 1.21.11，Loader 0.18.4 或更高）
2. 把 `Booger-<版本>.jar` 放进版本文件夹的 `mods\`
3. 把 [Fabric API](https://modrinth.com/mod/fabric-api) 也放进 `mods\`
4. 启动游戏，进世界后按出客户端界面即可

版本文件夹指的是启动器里这个 Minecraft 版本对应的目录，通常是 `.minecraft`，整合包里一般是 `版本名\.minecraft`。

## 2. 配置（config）

配置文件就是 `.json`，放在：

```
<版本文件夹>\booger\configs\
```

进游戏后在聊天栏输入：

```
.config load xin67
```

`load` 后面的参数就是文件名去掉 `.json` 的部分 —— `configs\xin67.json` 对应 `.config load xin67`。

配置文件会整体套用一遍模块开关、数值、绑定和 HUD 位置，所以切配置等于换一套玩法。

### 常用子命令

| 命令 | 作用 |
|---|---|
| `.config load <名字>` | 加载指定配置 |
| `.config save <名字>` | 把当前状态存成 `<名字>.json` |
| `.config list` | 列出 `configs` 下所有配置 |
| `.config del <名字>` | 删除指定配置 |
| `.config folder` | 直接打开 `booger` 文件夹 |
| `.config clear` | 清空当前状态（模块全关、参数回默认，不动已保存的文件） |

`config` 也可以简写成 `cfg`。

## 3. Kit（补给预设）

Kit 文件是 `.kit`，放在：

```
<版本文件夹>\booger\kits\
```

放进去之后**不会自动生效**，要到补给模块里指过去：

1. 打开模块列表，找到 **AutoRegear**（自动补给）
2. 把 **KitName** 这一项改成你的 kit 名字 —— 放了 `totem3.kit` 就填 `totem3`
3. 确认 **Take** 是开的（开的时候启用模块会去读 kit）

名字填错或者文件不存在时，开启模块会直接提示 `[AutoRegear] Failed to load kit: xxx.kit` 并自动关闭，不会带着空配置乱跑。

### 自己录一个 kit

```
.kit create <名字>
```

会把当前背包和盔甲按槽位写成 `<名字>.kit`。其余子命令：

| 命令 | 作用 |
|---|---|
| `.kit list` | 列出所有 kit |
| `.kit create <名字>` / `.kit add <名字>` | 用当前背包创建（同名覆盖） |
| `.kit delete <名字>` / `.kit del <名字>` / `.kit remove <名字>` | 删除 |

### 文件格式

纯文本，一行一个槽位：

```
0:minecraft:netherite_pickaxe
2:minecraft:totem_of_undying
```

格式是 `槽位:命名空间:物品ID`，槽位 0–8 是快捷栏，9–35 是背包，36–39 是盔甲。空槽位写 `air` 或者干脆不写这一行，读取时会跳过。

## 4. 附带的默认文件

仓库里的 `defaults\booger\` 目录和版本文件夹里的 `booger\` 结构一致，直接整个拷进去就行：

```
defaults\booger\configs\xin67.json     →  <版本文件夹>\booger\configs\
defaults\booger\kits\totem3.kit        →  <版本文件夹>\booger\kits\
```

拷完之后：`.config load xin67` 套配置，再把 AutoRegear 的 KitName 改成 `totem3`。

## 5. 常见问题

**`.config load` 提示 Config not found**
文件名对不上。`configs` 里必须是 `.json` 结尾，加载时只写名字不写后缀；名字里不要带空格。

**kit 放好了但补给不动**
没在 AutoRegear 里改 KitName，或者 KitName 拼错。默认值是 `default`，不改成自己的 kit 名就找不到文件。

**改了配置没反应**
先 `.config load` 再开模块。已经开着的模块在被配置覆盖后按新参数走，个别模块需要关掉再开一次生效。

**想回到初始状态**
`.config clear`，模块全部关闭并回默认值，`configs` 里已保存的文件不受影响。
