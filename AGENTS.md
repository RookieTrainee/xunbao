# AGENTS.md — 开发上下文

> 给接手这个项目的人或 AI 看的。开始改代码之前先把这份读完，能省掉大量重新摸索的时间。
>
> 最后更新：2026-11-27 · 对应版本 v1.1

---

## 1. 这是什么

「寻宝」是一个 Android 本地物品管理 App。核心价值一句话：

> **搜物品名，能反查出装着它的容器。**

比如充电宝放在床头柜抽屉里，直接搜"充电宝"就能找到"床头柜抽屉"这张卡片。

不是待办清单、不是库存管理，就是"东西塞哪儿了"这个场景。**做功能时守住这个定位**，别扩成记账/清单工具。

## 2. 开工前的三件事

```bash
cd FindItApp
./gradlew testDebugUnitTest          # 先确认基线是绿的（20 个）
./gradlew connectedDebugAndroidTest  # 需要模拟器/真机（43 个）
```

跑之前确认设备在线：

```bash
adb devices        # 应该看到 emulator-5554
```

> 如果 `adb` 不在 PATH，见第 7 节的环境说明。

## 3. 代码地图

```
app/src/main/java/com/zengzhihui/findit/
├── MainActivity.kt              唯一 Activity，只负责 setContent
├── data/
│   ├── Item.kt                  数据模型：Item（含 innerNames）、InnerItem
│   ├── ItemDb.kt                建表 / 升级 / 外键开关，DB_VERSION 在这里
│   ├── ItemDao.kt               两张表的全部 SQL 读写，同步方法
│   ├── ItemRepository.kt        业务编排：图片落盘、拼音计算、事务边界
│   └── ImageStore.kt            图片压缩存盘（长边 1280 / JPEG 88）
├── search/
│   ├── Pinyin.kt                汉字 → 拼音首字母（Collator 区间法）
│   └── SearchEngine.kt          打分排序，纯函数
└── ui/
    ├── Theme.kt                 ⭐ 所有颜色常量，换肤只改这里
    ├── FindItApp.kt             主屏：标题/搜索框/四列网格/字母索引条
    ├── FindItViewModel.kt       UiState、ItemDraft、保存删除
    ├── ItemEditorSheet.kt       底部弹层：图片/名称/类型/容器内部/时间
    └── Format.kt                时间与体积格式化
```

## 4. 数据模型

### items 表

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | INTEGER PK | 自增 |
| `name` | TEXT NOT NULL | 物品/容器名 |
| `image_path` | TEXT | **只有文件名**，实际文件在 `filesDir/images/` |
| `created_at` | INTEGER | 毫秒时间戳，可编辑 |
| `pinyin` | TEXT | 名称首字母串，入库时算好（`cdb`） |
| `is_container` | INTEGER | 0/1 |

### inner_items 表（容器内部）

| 列 | 说明 |
|---|---|
| `id` | 自增 |
| `container_id` | 外键 → items.id，`ON DELETE CASCADE` |
| `name` | 内部物品名，**没有图片和时间** |
| `pinyin` | 同样预存，支持拼音搜容器 |

**为什么单独一张表**：内部物品不是独立物品，混进 items 会污染所有查询（列表、统计、字母分组），也会让用户误以为它们能单独点开。

### 关键行为

- `all()` 一次查出 items + inner_items，在内存里 groupBy 组装成 `Item.innerNames`
- 删除容器时靠外键级联删内部记录，DAO 里还有一次显式删除兜底
- 更新容器时 inner 整体覆盖（先 delete 再 insert），不做 diff

## 5. 搜索打分

`SearchEngine.hit()` 的分数表，**调整顺序会直接影响用户感受**：

| 匹配 | 分数 | 说明 |
|---|---|---|
| 名称精确 | 100 | |
| 首字母精确 | 96 | `cdb` → 充电宝 |
| 首字母前缀 | 84 | `cd` → 充电宝 |
| 名称前缀 | 82 | |
| 名称包含 | 64 | |
| 首字母包含 | 56 | |
| **容器内含**（精确/前缀/包含） | 54 / 52 / 50 | `MatchKind.INNER` |
| **容器内含拼音** | 49 / 48 | |

**内含分数必须低于所有名称类匹配**。这是产品的核心语义：直接叫这个名字的东西，永远排在"装着它的抽屉"前面。改动分数前先想清楚这一点。

命中内含时，`SearchHit.innerMatch` 带出具体是哪个内部物品，卡片第三行显示 `内含 指甲刀`。

## 6. 已经踩过的坑（别重复踩）

### Android / Compose

1. **`inJustDecodeBounds` 下 `decodeStream` 必然返回 null**
   ```kotlin
   // ❌ 这行会让所有图片导入静默失败
   openInputStream(uri)?.use { decodeStream(it, null, bounds) } ?: return null
   // ✅ 只能判断流本身是否为 null
   val stream = openInputStream(uri) ?: return null
   stream.use { decodeStream(it, null, bounds) }
   ```
   这个 bug 曾经让相册选图完全不可用，而且不报错。

2. **弹层内容变长会把底部按钮挤出屏幕**
   保存按钮必须在 `verticalScroll` 外面，用
   `Column { Column(weight(1f, fill = false)) { 表单 }; Row { 按钮 } }`。

3. **Compose 测试里 `performClick()` 对屏幕外节点是静默失败**，不抛异常、不报错，表现为"点了没反应"。排查这类问题时，先断言节点可见（`assertIsDisplayed`）或直接用数据库断言。

4. **Card 会合并子节点语义**，`hasAnyDescendant(hasText(x))` 找不到东西。要用
   `hasTestTag("item_card") and hasText(x, substring = true)`。

5. **`connectedDebugAndroidTest` 跑完自动卸载 App**，数据全丢，需要重新 `adb install`。

6. **`am instrument` 前必须 `am force-stop`**，否则报 `failed to attach`。

7. **字母索引条用 `Arrangement.SpaceEvenly` 会溢出**（27 个字母放不下），每个字母必须 `Modifier.weight(1f)` 强制均分。

8. **方形图标被 launcher 圆形遮罩切边**，要用 adaptive icon，图形收进中心 56dp 内。

### 网页版（findit.html）

9. **Chrome 在 `file://` 下静默禁用 IndexedDB** —— `indexedDB.open` 既不回 success 也不回 error，promise 永远挂着，页面白屏。必须判断 `location.protocol` 或用超时兜底。

### Windows 环境

10. **Git Bash 会把 `/sdcard/xxx` 转成 Windows 路径**，导致 `adb pull` 找不到文件。命令前加 `export MSYS_NO_PATHCONV=1`。

## 7. 本机环境（当前开发机）

| 项 | 值 |
|---|---|
| JDK | 21（Microsoft OpenJDK） |
| Android SDK | `C:/Users/31779/AppData/Local/Android/Sdk`（platform 34 / build-tools 34.0.0） |
| Gradle | 项目自带 wrapper；独立安装版在 `C:/Users/31779/.gradle-dl/gradle-8.11.1/bin/gradle` |
| 模拟器 | 雷电 LDPlayer14，Android 14 / API 34 / x86_64，2160×3840，density 960 |
| adb | `C:/Users/31779/AppData/Local/Android/Sdk/platform-tools/adb.exe`（雷电目录下也有一份，共用 5037 端口） |

换机器时只需要改 `FindItApp/local.properties` 里的 `sdk.dir`（该文件不入库）。

重置演示数据：

```bash
adb shell am force-stop com.zengzhihui.findit
adb shell am instrument -w -e class com.zengzhihui.findit.SeedDemoTest \
  com.zengzhihui.findit.test/androidx.test.runner.AndroidJUnitRunner
```

## 8. 改代码时的约定

- **加功能必须补测试**。现在的比例是 63 个测试对 ~2500 行代码，别掉下来。
- **颜色不许写死在 UI 文件里**，一律加到 `Theme.kt` 再用。曾经有 30 多处散落，换一次配色要翻整个项目。
- **搜索逻辑改动先跑 JVM 单元测试**，快；数据库和 UI 改动跑仪器测试。
- **UI 测试用唯一名称**（`unique("前缀")`），因为同一测试类内数据库是累积的，`@BeforeClass` 只清一次。
- **改数据库结构记得写迁移**，`ItemDb.onUpgrade` 里按版本号分支，参考 `MigrationTest.kt` 的写法。
- 提交信息用中文，`feat:` / `fix:` / `refactor:` 前缀。

## 9. 待办（按价值排）

1. **导出/导入备份** —— 现在卸载就全丢，这是最大的风险。一个 zip（db + 图片目录）就够。
2. **云端同步** —— 多设备。要引入账号体系，工作量大，先做备份更划算。
3. **容器嵌套** —— 柜子里有抽屉，抽屉里有盒子。现在只能平铺成文字。
4. **命中内部物品后定位** —— 点进容器时自动滚到并高亮那条记录。
5. **拍照录入** —— 目前只能从相册选图（`PickVisualMedia`）。
6. **深色模式** —— 现在强制浅色（Claude 象牙白），系统切深色也不变。
7. **Release 签名** —— 当前是 debug 签名，正式分发需要 keystore（**不要提交到仓库**）。

## 10. 版本历史

| 版本 | 内容 |
|---|---|
| v1.0 | 物品录入 / 编辑 / 删除，三种搜索，A-Z 索引，四列网格 |
| v1.1 | 容器功能：内部物品批量录入、搜内物反查容器；数据库升 v2 |
