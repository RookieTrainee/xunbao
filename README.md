# 寻宝

**找东西用的本地小工具。** 东西放哪儿忘了的时候，搜一下就行。

<p align="center">
  <img src="docs/screenshots/01-list.png" width="31%" alt="物品列表" />
  <img src="docs/screenshots/02-search-inner.png" width="31%" alt="搜索容器内部的物品" />
  <img src="docs/screenshots/03-container-editor.png" width="31%" alt="录入容器" />
</p>

---

## 它解决什么问题

家里东西多，总有"明明买了但不知道塞哪儿了"的时候。

普通备忘录的做法是记一条"充电宝放在床头柜"，但你需要先想起来"床头柜"才能搜到。这个工具反过来：

> **搜"充电宝"，直接告诉你它在床头柜抽屉里。**

靠的是「容器」这个概念——抽屉、柜子、箱子可以作为容器录入，里面装了什么都记进去（只填名字，不用一个个拍照）。搜索时两条路都能走通：

- 搜容器名 → 找到容器
- 搜里面任何一件东西的名字 → 也能找到这个容器

## 功能

### 三种搜法

| 你输入 | 匹配方式 | 例子 |
|---|---|---|
| `充电宝` | 名称精确 / 前缀 / 包含 | 直接叫这名字的排最前 |
| `宝` | 名称模糊 | 记不清全名时用 |
| `cdb` | 拼音首字母 | 最快，适合常用物品 |

结果按匹配强度排序，卡片左上角会标出命中的方式（`精确` / `前缀` / `模糊` / `首字母` / `内含`）。

### 容器

- 录入时选「容器」，可以在「容器内部」批量填写里面装的东西
- **支持顿号、逗号、空格分隔，一次输入多条**：`充电宝、数据线、耳机` → 三条记录
- 容器卡片右上角有件数角标
- 搜索命中内部物品时，卡片下方显示 `内含 xxx`，一眼知道为什么搜到了它

### 其它

- 图片可选（不拍照也能用，靠名称和拼音搜）
- 导入的图片自动压到长边 1280 / JPEG 88，500 张约 70MB
- 按拼音首字母 A-Z 分组，右侧字母条点按或滑动跳转
- 四列网格，一屏能看到更多东西
- 删除需二次确认

## 安装

到 [Releases](../../releases) 下载最新的 `寻宝-x.x.apk`，传到手机上安装。

- 需要 Android 7.0（API 24）以上
- 首次安装会提示"未知来源应用"，允许一次即可
- 数据存在手机本地，**卸载会清空**，重装前记得先想清楚

## 从源码构建

环境要求：JDK 17+、Android SDK（API 34）、Gradle 由 wrapper 自动管理。

```bash
cd FindItApp

# 构建 debug 包
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 装到已连接的设备
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

首次构建前需要在 `FindItApp/local.properties` 里指定 SDK 路径（该文件不入库）：

```properties
sdk.dir=/path/to/Android/Sdk
```

## 技术栈

| 层 | 选型 | 说明 |
|---|---|---|
| 语言 / UI | Kotlin + Jetpack Compose | 单 Activity，Material 3 |
| 存储 | 手写 SQLite（`SQLiteOpenHelper`） | 没用 Room，见 [AGENTS.md](AGENTS.md) 里的取舍理由 |
| 图片加载 | Coil | 本地文件，压缩后长边 1280 |
| 拼音 | 系统 ICU 排序规则反推 | 零依赖，不塞字典 |
| 最低版本 | minSdk 24 / target 34 | |

## 项目结构

```
.
├── FindItApp/                     Android 应用
│   ├── app/src/main/java/com/zengzhihui/findit/
│   │   ├── data/                  数据层：Item / Dao / Db / Repository / ImageStore
│   │   ├── search/                搜索打分 + 拼音首字母
│   │   └── ui/                    界面：主屏、编辑弹层、主题
│   ├── app/src/test/              JVM 单元测试
│   └── app/src/androidTest/       仪器测试（跑在模拟器/真机上）
├── findit.html                    网页演示版，双击即可运行
├── docs/screenshots/              README 截图
├── AGENTS.md                      ⭐ 开发上下文（架构决策、踩坑、命令）
└── LICENSE
```

## 测试

```bash
cd FindItApp

# JVM 单元测试：搜索打分、拼音、排序
./gradlew testDebugUnitTest

# 仪器测试：数据库、迁移、500 条容量、UI 全流程
./gradlew connectedDebugAndroidTest
```

当前状态：**63 个测试全部通过**（JVM 20 + 仪器 43）。

> ⚠️ `connectedDebugAndroidTest` 跑完会自动卸载 App，需要重新安装。

## 已知限制

- 数据只存在本机，**没有云端同步**，换手机搬不过去
- 不支持导出/导入备份
- 容器不能嵌套（柜子里的抽屉再装东西，只能记成两层文字）
- 搜索命中容器内部物品后，点进去要自己往下翻，不会自动定位到那一条

这些都记在 [AGENTS.md](AGENTS.md) 的待办里。

## 用 AI 继续开发

这个项目的架构决策、踩过的坑、常用命令，都整理在 [AGENTS.md](AGENTS.md)。

新开一个会话让 AI 干活时，**先让它读那个文件**，能省掉大量重新摸索的时间。

## License

[MIT](LICENSE) © 2026 RookieTrainee
