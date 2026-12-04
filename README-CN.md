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
- **按名称排序** —— 使用 `Collator`，中文应用名按拼音排序。
- **游戏分组** —— 声明了 `android:isGame="true"` 的应用单独成组。
- **自适应网格** —— 按真实屏幕宽度计算 3~8 列、16:9 卡片，720p / 1080p / 4K 都适用，
  也能兼容 density 上报不规范的盒子。
- **列表实时刷新** —— 应用被安装、卸载或更新后自动重建列表，不需要重启设备。
- **图标不阻塞界面** —— 由 2 个后台线程解码，`LruCache` 缓存 64 个，加载期间显示占位图。
- **启动有兜底** —— 用 `ComponentName` 精确启动并带 `FLAG_ACTIVITY_NEW_TASK`；
  应用已被卸载时弹提示并立即刷新。
- **预装应用过滤** —— 默认隐藏一批 Rockchip/Amlogic 的系统组件。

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

签名信息不再写死在构建脚本里，而是从 `local.properties`（已在 .gitignore 中）读取：

```properties
RELEASE_STORE_FILE=AndroidTVLauncherKey.jks   # 相对仓库根目录解析
RELEASE_STORE_PASSWORD=******
RELEASE_KEY_ALIAS=launcher
RELEASE_KEY_PASSWORD=******
```

没有配置 `RELEASE_STORE_FILE` 时，构建会打印一条警告并产出**未签名**的 release 包。

> 曾经提交进仓库的 keystore 必须视为已泄露，对外发布前请重新生成一个。

## CI/CD

仓库内置两个 GitHub Actions 工作流：

| 工作流 | 触发条件 | 结果 |
| --- | --- | --- |
| [`ci.yml`](.github/workflows/ci.yml) | push 到 `master`/`main`、任意 PR、手动触发 | 构建 debug APK，作为 `app-debug-<sha>` 产物上传 |
| [`release.yml`](.github/workflows/release.yml) | 推送 `v*` 标签 | 构建**已签名**的 release APK、校验签名，并发布带 APK 附件的 GitHub Release |

### 发布所需的 Secrets

在仓库 *Settings → Secrets and variables → Actions* 里配置：

| Secret | 内容 |
| --- | --- |
| `KEYSTORE_BASE64` | keystore 文件的 base64 |
| `KEYSTORE_PASSWORD` | store 密码 |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key 密码 |

```bash
# Linux / macOS
base64 -w0 AndroidTVLauncherKey.jks
```

```powershell
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("AndroidTVLauncherKey.jks"))
```

### 发一个版本

```bash
git tag -a v2.3.0 -m "2.3.0"
git push origin v2.3.0
```

标签同时决定版本号：`v2.3.0` → `versionName 2.3.0`、`versionCode 20300`
（`major * 10000 + minor * 100 + patch`）；`v1`、`v1.2` 这种标签也支持。

注意：

- CI 用 **JDK 17** 安装 SDK 组件（新版 `sdkmanager` 的要求），然后切到 **JDK 8** 跑 Gradle ——
  Gradle 4.10.1 / AGP 3.3.0 不支持更高的 JDK。
- 作为 secret 上传的 keystore 应该是**新的**：之前提交进仓库的那个已经公开，必须视为泄露。
- 依赖只走 `google()` 和 `mavenCentral()`；万一 AGP 3.3 的某个传递依赖解析失败，
  可在 `build.gradle` 里临时取消 `jcenter()` 的注释。

## 自定义

- **隐藏应用** —— `AppDataManage` 里的 `HIDDEN_PACKAGES`；桌面自身永远不会列出。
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
