# AndroidTVLauncher

[English](README-EN.md) | **简体中文**

[![CI](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml)
[![Release](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml)

一个刻意做小的 Android TV 桌面：把自己注册成 `HOME` 应用，把可启动的应用铺成 Leanback 卡片网格，
遥控器选中即启动。没有媒体库、没有播放器、没有网页内容。

派生自 [JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher)（GPL-3.0），
去掉媒体/视频模块后只剩 5 个类、约 900 行 Java。

## 功能

### 桌面

- **替换系统桌面** —— 同时声明 `HOME` 和 `LAUNCHER`，可被选为默认桌面；`singleTask`、横屏、
  `excludeFromRecents`，不会在最近任务里留下副本。
- **Leanback 界面** —— `BrowseFragment`（关闭左侧导航栏）+ `ImageCardView` 卡片，方向键/确认键操作。
- **自适应网格** —— 按真实屏幕宽度计算 3~5 列（1080p 一般 4~5 列），卡片固定 16:9；
  720p / 1080p / 4K 以及 density 上报不规范的盒子都能铺满一行。

### 应用列表

- **只显示用户应用** —— 所有 `FLAG_SYSTEM` 应用默认隐藏；需要保留的系统应用（例如预装 Play 商店）
  加进 `VISIBLE_SYSTEM_APPS`。
- **系统设置固定最后** —— 自动在桌面 launcher 里识别设置类系统应用并固定到列表末尾；识别不准时用
  `SETTINGS_PACKAGE` 强制指定。
- **按名称排序** —— 使用 `Collator`，中文应用名按拼音排序；系统设置永远垫底。
- **去重** —— 同一个包声明多个 launcher 入口时只显示一张卡片。
- **实时刷新** —— 监听 `PACKAGE_ADDED / REMOVED / REPLACED / CHANGED`，安装、卸载、更新后自动重建
  列表，不需要重启设备。

### 常用

- 长按卡片或按遥控器菜单键，选「置顶」加入「常用」；最近置顶的排最前。
- 「常用」为空时整组隐藏，最多两行（`列数 × 2`）；满了静默忽略。
- 「常用」里长按是「剔除 / 卸载」，「应用」里是「置顶 / 卸载」。
- 用 `SharedPreferences` 持久化，卸载应用后自动清理。

### 渲染与启动

- **图标不阻塞主线程** —— 2 个后台线程解码，`LruCache` 缓存 64 个，加载期间显示占位图；卡片复用时会
  校验包名，避免贴错图。
- **启动兜底** —— 用显式 `ComponentName` 加
  `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_RESET_TASK_IF_NEEDED` 启动；应用刚被卸载时弹提示并立即刷新。
- **空态提示** —— 没有可启动应用时显示「没有可启动的应用」（英文为 “No launchable apps found”）。

## 界面

```
┌──────────────────────────────────────────────────┐
│ 常用                                             │  ← 为空时整组不显示
│ ┌────────┐ ┌────────┐ ┌────────┐                 │
│ │  图标  │ │  图标  │ │  图标  │                 │
│ └────────┘ └────────┘ └────────┘                 │
│ 应用                                             │
│ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐      │
│ │  图标  │ │  图标  │ │  图标  │ │  图标  │      │
│ └────────┘ └────────┘ └────────┘ └────────┘      │
│ ┌────────┐                              ┌────────┐ │
│ │  图标  │                              │系统设置│ │
│ └────────┘                              └────────┘ │
└──────────────────────────────────────────────────┘
```

每行卡片数由屏幕宽度决定；分组标题只画在每组第一行；「常用」最多两行；系统设置是「应用」组最后一张。

## 代码结构

| 文件 | 职责 |
| --- | --- |
| [MainActivity.java](app/src/main/java/com/jacky/launcher/main/MainActivity.java) | 桌面入口：初始化网格、拼「常用 / 应用」行、焦点与长按/菜单键、启动应用、监听包变化 |
| [AppDataManage.java](app/src/main/java/com/jacky/launcher/app/AppDataManage.java) | 一次 `queryIntentActivities`：去重、过滤系统应用、识别并固定系统设置、排序；维护隐藏/放行/设置三份配置 |
| [AppModel.java](app/src/main/java/com/jacky/launcher/app/AppModel.java) | 卡片数据：包名、launcher Activity、显示名、是否常用、是否固定最后 |
| [FavoritesStore.java](app/src/main/java/com/jacky/launcher/app/FavoritesStore.java) | 「常用」持久化：`SharedPreferences` 里按换行保存包名，最近置顶在前 |
| [AppCardPresenter.java](app/src/main/java/com/jacky/launcher/app/AppCardPresenter.java) | 卡片渲染、异步图标加载与 LRU 缓存、长按回调 |

布局与资源：`res/layout/activity_main.xml`（`BrowseFragment` + 空态文字）、`res/values/dimens.xml`
（卡片宽/间距）、`res/values/strings.xml` 与 `res/values-zh-rCN/strings.xml`（分组名、菜单、提示）。

## 构建

环境要求：**JDK 8**（AGP 3.3.0 / Gradle 4.10.1 不支持更高版本 JDK）、Android SDK Platform 27、
Build-Tools 28.0.3，并在 `local.properties` 里配置 `sdk.dir=...`。

```bash
./gradlew assembleDebug     # debug 包
./gradlew assembleRelease   # 签名 release 包（见下节）
```

关键配置：

| 项 | 值 |
| --- | --- |
| `minSdkVersion` / `targetSdkVersion` | 17 / 27 |
| `compileSdkVersion` / `buildToolsVersion` | 27 / 28.0.3 |
| 依赖 | `com.android.support:support-v4`、`leanback-v17` 27.0.1 |
| release 构建 | `minifyEnabled true` + `shrinkResources true` |
| 源码编码 | UTF-8（`JavaCompile.options.encoding`） |

`proguard-rules.pro` 里有一条 `-keep`：布局 XML 用类名引用了 `BrowseFragment`，开启混淆后必须保名，
否则反射 inflate 会失败。

## 签名

release 包用仓库里的 `AndroidTVLauncherKey.jks` 签名。这个文件是**故意提交进仓库的**：项目自用，
密钥临时生成，没有保密需求，因此 CI 不需要任何 secrets。

默认值写在 `app/build.gradle`（仓库根目录的 keystore，alias `launcher`），配置来源优先级是
`-P` 参数 > `local.properties` > 环境变量：

```properties
RELEASE_STORE_FILE=path/to/another.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

keystore 不存在时，构建会打印警告并产出**未签名**的 release 包。

## CI/CD

| 工作流 | 触发条件 | 结果 |
| --- | --- | --- |
| [`ci.yml`](.github/workflows/ci.yml) | push 到 `master`/`main`、任意 PR、手动触发（忽略纯 Markdown 改动） | 构建 debug APK，作为 `app-debug-<sha>` 产物上传，保留 14 天 |
| [`release.yml`](.github/workflows/release.yml) | 推送 `v*` 标签 | 构建**已签名** release APK、用 `apksigner` 校验签名，并发布 GitHub Release（标签带 `-` 时标记为预发布） |

两个工作流都跑在固定的 `eclipse-temurin:8-jdk` 容器里，用 2020 年的命令行工具（`6609375`）安装
SDK，避免 runner 镜像升级导致构建漂移。依赖只走 `google()` 和 `mavenCentral()`；AGP 3.3 的某个传递
依赖解析失败时，可临时在 `build.gradle` 的仓库列表里加上 `jcenter()`。

### 发版

```bash
git tag -a v2.6.0 -m "2.6.0"
git push origin v2.6.0
```

标签必须形如 `v1`、`v1.2`、`v1.2.3`，并据此推导版本号：

- `v2.6.0` → `versionName 2.6.0`、`versionCode 20600`（`major × 10000 + minor × 100 + patch`）。
- 不带标签的本地构建使用 `app/build.gradle` 里的兜底版本；CI 构建会注入标签对应的版本号。

## 自定义

- **隐藏应用** —— `AppDataManage.HIDDEN_PACKAGES`；桌面自己永远不会出现在列表里。
- **放行系统应用** —— `AppDataManage.VISIBLE_SYSTEM_APPS`，例如预装 Play 商店。
- **指定系统设置** —— `AppDataManage.SETTINGS_PACKAGE`。默认会从桌面 launcher 里自动挑设置类系统应用；
  如果盒子上有多套设置、自动识别挑错，把它写成想固定的包名（该包必须有 launcher 入口）。
- **卡片尺寸 / 列数** —— `res/values/dimens.xml` 的 `card_width`、`card_gap`、`grid_side_inset`；
  列数由可用宽度推算，限制在 3~5。
- **图标留白** —— `AppCardPresenter` 的 `iconPadding` 系数（默认 `0.18`，调大图标更小）。
- **文案** —— `res/values/strings.xml` 和 `res/values-zh-rCN/strings.xml`（分组名、空态、菜单、toast）。
- **配色** —— `res/values/colors.xml`（`detail_background` 是卡片选中色）。

## 已知限制与排障

- 仍使用旧的 `com.android.support`（leanback 27.0.1），没有迁移到 AndroidX。
- `targetSdkVersion` 是 27。提到 30 以上必须补
  `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES"/>` 或 `<queries>`，
  否则应用列表会变空。
- release 构建开了 `minifyEnabled` + `shrinkResources`；刷机后启动即崩时，先把这两项改回 `false`
  以排除混淆因素。
- 设置卡片没出现时，先在盒子上确认包名：

  ```bash
  adb shell cmd package resolve-activity --brief -a android.settings.SETTINGS
  adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
  ```

  然后用 `SETTINGS_PACKAGE` 固定带 launcher 入口的那个设置包。
- 没有单元测试。最初是针对 H96MAX RK3566 电视盒子（Android 11）适配的。

## 许可证

GNU General Public License v3.0，详见 [LICENSE](LICENSE)。
上游项目：[JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher)。
