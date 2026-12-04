# AndroidTVLauncher

[![CI](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml)
[![Release](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml)

一个刻意做小的 Android TV 桌面。它把自己注册成 `HOME` 应用，把系统里所有可启动的应用铺成
Leanback 卡片网格，用遥控器选中即启动——除此之外没有任何功能：没有媒体库、没有播放器、没有网页内容。

本项目派生自 [JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher)
（GPL-3.0），去掉了其中的媒体/视频模块，只保留约 550 行 Java。

## 功能

- **替换系统桌面** —— 声明 `android.intent.category.HOME`（同时保留 `LAUNCHER`），可被选为默认桌面。
- **Leanback 界面** —— `BrowseFragment`（关闭左侧导航栏）+ `ImageCardView` 卡片。
- **顶部时钟** —— 右上角显示时间（HH:mm:ss）、带星期的公历日期和农历日期。农历依赖
  Android 7.0（API 24）以上的系统中文历，更老的设备只显示日期和时间。
- **按名称排序** —— 使用 `Collator`，中文应用名按拼音排序。
- **游戏分组** —— 声明了 `android:isGame="true"` 的应用单独成组。
- **自适应网格** —— 按真实屏幕宽度计算 3~8 列、16:9 卡片，720p / 1080p / 4K 都适用，
  也能兼容 density 上报不规范的盒子。
- **列表实时刷新** —— 应用被安装、卸载或更新后自动重建列表，不需要重启设备。
- **图标不阻塞界面** —— 由 2 个后台线程解码，`LruCache` 缓存 64 个，加载期间显示占位图。
- **启动有兜底** —— 用 `ComponentName` 精确启动并带 `FLAG_ACTIVITY_NEW_TASK`；
  应用已被卸载时弹提示并立即刷新。
- **只显示自己装的应用** —— 系统自带应用（`FLAG_SYSTEM`）全部屏蔽，网格里只留你自己装的应用；
  系统「设置」固定作为最后一张卡片，保证还能进设置。

## 布局

```
┌──────────────────────────────────────────────┐
│ 应用                                         │
│ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐  │
│ │  图标  │ │  图标  │ │  图标  │ │  图标  │  │
│ └────────┘ └────────┘ └────────┘ └────────┘  │
│ ┌────────┐ ┌────────┐ ...                    │
│ │  图标  │ │  图标  │                        │
│ └────────┘ └────────┘                        │
│ 游戏                                         │
│ ┌────────┐ ...                               │
└──────────────────────────────────────────────┘
```

每行能放几张卡片由屏幕宽度决定；分组标题只画在该组的第一行。

## 代码结构

| 文件 | 职责 |
| --- | --- |
| `app/src/main/java/com/jacky/launcher/main/MainActivity.java` | 桌面入口：扫描应用、拼行、处理点击、监听应用变更 |
| `app/src/main/java/com/jacky/launcher/app/AppDataManage.java` | 一次 `queryIntentActivities` → 去重、过滤、排序 |
| `app/src/main/java/com/jacky/launcher/app/AppModel.java` | 卡片数据（`packageName` / `launcherName` / `name` / `game`） |
| `app/src/main/java/com/jacky/launcher/app/AppCardPresenter.java` | 卡片渲染 + 图标异步加载与缓存 |

## 构建

环境要求：**JDK 8**（AGP 3.3.0 / Gradle 4.10.1 不支持更高版本的 JDK）、Android SDK Platform 27，
并在 `local.properties` 里配置 `sdk.dir=...`。

```bash
./gradlew assembleDebug     # debug 包
./gradlew assembleRelease   # 签名 release 包（见下节）
```

关键配置：`minSdkVersion 17`、`compileSdkVersion 27`、`targetSdkVersion 27`、版本号 `2.2 (22)`。

## 签名

release 包用仓库里的 `AndroidTVLauncherKey.jks` 签名，这个文件是**故意提交进仓库的**：
本项目是自用工程，密钥是临时生成的，没有保密需求，因此 CI 不需要任何 secrets。

默认值写在 `app/build.gradle` 里（仓库根目录的 `AndroidTVLauncherKey.jks`，alias 为 `launcher`），
仍可用 `-P` 参数、`local.properties` 或环境变量覆盖：

```properties
RELEASE_STORE_FILE=path/to/another.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

keystore 文件不存在时，构建会打印一条警告并产出**未签名**的 release 包。

## CI/CD

仓库内置两个 GitHub Actions 工作流：

| 工作流 | 触发条件 | 结果 |
| --- | --- | --- |
| [`ci.yml`](.github/workflows/ci.yml) | push 到 `master`/`main`、任意 PR、手动触发 | 构建 debug APK，作为 `app-debug-<sha>` 产物上传 |
| [`release.yml`](.github/workflows/release.yml) | 推送 `v*` 标签 | 构建**已签名**的 release APK、校验签名，并发布带 APK 附件的 GitHub Release |

不需要配置任何 Secrets：keystore 随仓库提交，签名默认值写在构建脚本里。

### 发一个版本

```bash
git tag -a v2.3.0 -m "2.3.0"
git push origin v2.3.0
```

标签同时决定版本号：`v2.3.0` → `versionName 2.3.0`、`versionCode 20300`
（`major * 10000 + minor * 100 + patch`）；`v1`、`v1.2` 这种标签也支持。

注意：

- CI 跑在固定镜像 `eclipse-temurin:8-jdk` 里，构建环境不随 runner 镜像变化。新版 `sdkmanager`
  需要 JDK 17，所以 SDK 用 2020 年的命令行工具（`6609375`）引导安装 —— 那一版仍支持 Java 8。
- 依赖只走 `google()` 和 `mavenCentral()`；万一 AGP 3.3 的某个传递依赖解析失败，
  可在 `build.gradle` 里临时取消 `jcenter()` 的注释。

## 自定义

- **隐藏应用** —— `AppDataManage` 里的 `HIDDEN_PACKAGES`；桌面自身永远不会列出。
- **系统应用** —— 所有 `FLAG_SYSTEM` 应用都会被隐藏。需要放行个别系统应用（比如盒子自带的
  Play 商店）就加进 `VISIBLE_SYSTEM_APPS`；如果自动识别的设置应用不是你想要的，
  把 `SETTINGS_PACKAGE` 写成那个包名即可。
- **卡片尺寸 / 列数** —— `res/values/dimens.xml` 的 `card_width`、`card_gap`
  （列数由屏幕宽度推算，限制在 3~8 列）。
- **分组名、空态文案、启动失败提示** —— `res/values/strings.xml` 与 `res/values-zh-rCN/strings.xml`。
- **配色** —— `res/values/colors.xml`（`detail_background` 是卡片选中色）。

## 说明与限制

- 仍然使用旧的 `com.android.support`（leanback 27.0.1），没有迁移到 AndroidX。
- `targetSdkVersion` 是 27。如果要提到 30 以上，必须补
  `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES"/>` 或 `<queries>`，
  否则应用列表会变空。
- 游戏分组依赖 `android:isGame="true"`；绝大多数第三方游戏并不声明它，所以这个分组经常不存在。
- release 构建开启了 `minifyEnabled` + `shrinkResources`；如果刷机后启动即崩，先把这两项关掉以排除混淆因素。
- 没有单元测试。最初是针对 H96MAX RK3566 电视盒子（Android 11）适配的。

## 许可证

GNU General Public License v3.0，详见 [LICENSE](LICENSE)。
上游项目：[JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher)。
