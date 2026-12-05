# AndroidTVLauncher

**English** | [简体中文](README.md)

[![CI](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml)
[![Release](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml)

A deliberately minimal Android TV launcher: it registers itself as the `HOME` app, lays out launchable
apps as a Leanback card grid, and starts the selected app with the D-pad. No media library, no video
player, no web content.

Derived from [JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher)
(GPL-3.0). After dropping the media/video modules it is 5 classes and about 900 lines of Java.

## Features

### Home screen

- **Home replacement** — declares both `HOME` and `LAUNCHER`, so it can be chosen as the system
  launcher; `singleTask`, landscape-only and `excludeFromRecents`, so it leaves no duplicate in Recents.
- **Leanback UI** — `BrowseFragment` with navigation headers disabled plus `ImageCardView` cards,
  driven by the D-pad and OK key.
- **Adaptive grid** — 3–5 columns (four to five on 1080p) and 16:9 cards computed from the real
  screen width; works on 720p / 1080p / 4K and on boxes that report an unusual density.

### App list

- **User apps only** — every `FLAG_SYSTEM` app is hidden by default. Add exceptions (for example a
  preinstalled Play Store) to `VISIBLE_SYSTEM_APPS`.
- **Settings pinned last** — the launcher auto-detects the settings app among the launcher entries and
  pins it to the very end; set `SETTINGS_PACKAGE` to force a specific package when detection is wrong.
- **Alphabetical order** — `Collator` sorting, so Chinese app names come out in pinyin order; the
  settings card always stays at the bottom.
- **Deduplicated** — a package that declares several launcher activities is shown once.
- **Live list** — listens for `PACKAGE_ADDED / REMOVED / REPLACED / CHANGED` and rebuilds the grid
  after installs, uninstalls and updates, without a reboot.

### Favorites

- Long-press a card, or press the remote's menu key, and pick "Pin" to add it to "Favorites"; the most
  recently pinned app comes first.
- The group is hidden while empty and capped at two rows (`columns × 2`); trying to add more is
  silently ignored.
- Inside Favorites the menu offers "Remove / Uninstall"; inside Applications it offers "Pin / Uninstall".
- Persisted with `SharedPreferences` and pruned automatically when an app is uninstalled.

### Rendering and launching

- **Non-blocking icons** — decoded on a 2-thread pool, cached in an `LruCache` (64 entries), with a
  placeholder while loading; recycled cards re-check the package name so icons never land on the
  wrong card.
- **Fail-safe launching** — explicit `ComponentName` plus
  `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_RESET_TASK_IF_NEEDED`; if the app disappeared in the meantime,
  a toast is shown and the list is refreshed immediately.
- **Empty state** — shows "No launchable apps found" when there is nothing to list.

## Layout

```
┌──────────────────────────────────────────────────┐
│ Favorites                                        │  ← hidden while empty
│ ┌────────┐ ┌────────┐ ┌────────┐                 │
│ │  icon  │ │  icon  │ │  icon  │                 │
│ └────────┘ └────────┘ └────────┘                 │
│ Applications                                     │
│ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐      │
│ │  icon  │ │  icon  │ │  icon  │ │  icon  │      │
│ └────────┘ └────────┘ └────────┘ └────────┘      │
│ ┌────────┐                              ┌────────┐ │
│ │  icon  │                              │Settings│ │
│ └────────┘                              └────────┘ │
└──────────────────────────────────────────────────┘
```

The number of cards per row depends on the screen width; a section title is drawn only on its first
row; Favorites holds at most two rows; Settings is the last card of Applications.

## Code map

| File | Responsibility |
| --- | --- |
| [MainActivity.java](app/src/main/java/com/jacky/launcher/main/MainActivity.java) | Home entry point: sets up the grid, builds the Favorites/Applications rows, handles focus and long-press/menu keys, launches apps, listens for package changes |
| [AppDataManage.java](app/src/main/java/com/jacky/launcher/app/AppDataManage.java) | One `queryIntentActivities` pass: dedupe, filter system apps, detect and pin Settings, sort; owns the hide/allow/settings configuration |
| [AppModel.java](app/src/main/java/com/jacky/launcher/app/AppModel.java) | Card data: package name, launcher activity, label, favorite flag, pinned-last flag |
| [FavoritesStore.java](app/src/main/java/com/jacky/launcher/app/FavoritesStore.java) | Favorites persistence: newline-separated package names in `SharedPreferences`, newest first |
| [AppCardPresenter.java](app/src/main/java/com/jacky/launcher/app/AppCardPresenter.java) | Card rendering, asynchronous icon loading and LRU caching, long-press callback |

Layout and resources: `res/layout/activity_main.xml` (`BrowseFragment` + empty-state text),
`res/values/dimens.xml` (card width/gap), `res/values/strings.xml` and
`res/values-zh-rCN/strings.xml` (section names, menu items, toasts).

## Build

Requirements: **JDK 8** (AGP 3.3.0 / Gradle 4.10.1 do not run on newer JDKs), Android SDK Platform 27,
Build-Tools 28.0.3, and `sdk.dir=...` in `local.properties`.

```bash
./gradlew assembleDebug     # debug APK
./gradlew assembleRelease   # signed release APK (see below)
```

Key config:

| Item | Value |
| --- | --- |
| `minSdkVersion` / `targetSdkVersion` | 17 / 27 |
| `compileSdkVersion` / `buildToolsVersion` | 27 / 28.0.3 |
| Dependencies | `com.android.support:support-v4`, `leanback-v17` 27.0.1 |
| Release build | `minifyEnabled true` + `shrinkResources true` |
| Source encoding | UTF-8 (`JavaCompile.options.encoding`) |

`proguard-rules.pro` contains one `-keep` rule: the layout XML references `BrowseFragment` by class
name, so it must survive minification or inflation fails.

## Signing

Release builds are signed with `AndroidTVLauncherKey.jks`, which is **committed to this repository on
purpose**: this is a personal project, the key was generated ad hoc, and there is nothing to protect.
CI therefore needs no secrets at all.

Defaults live in `app/build.gradle` (keystore at the repo root, alias `launcher`). Configuration
precedence is `-P` properties > `local.properties` > environment variables:

```properties
RELEASE_STORE_FILE=path/to/another.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

If the keystore file is missing, the build prints a warning and produces an **unsigned** release APK.

## CI/CD

| Workflow | Trigger | Result |
| --- | --- | --- |
| [`ci.yml`](.github/workflows/ci.yml) | push to `master`/`main`, any PR, manual run (pure Markdown changes ignored) | builds a debug APK and uploads it as the `app-debug-<sha>` artifact, kept for 14 days |
| [`release.yml`](.github/workflows/release.yml) | pushing a tag matching `v*` | builds a **signed** release APK, verifies it with `apksigner`, and publishes a GitHub Release (marked as prerelease when the tag contains `-`) |

Both workflows run inside a pinned `eclipse-temurin:8-jdk` container and install the SDK with the
2020 command-line tools (`6609375`), so the build does not drift with the runner image. Dependencies
resolve from `google()` and `mavenCentral()` only; if a transitive dependency of AGP 3.3.0 fails to
resolve, temporarily add `jcenter()` to the repository list in `build.gradle`.

### Cut a release

```bash
git tag -a v2.6.0 -m "2.6.0"
git push origin v2.6.0
```

Tags must look like `v1`, `v1.2` or `v1.2.3`, and they drive the version:

- `v2.6.0` → `versionName 2.6.0`, `versionCode 20600` (`major × 10000 + minor × 100 + patch`).
- A local build without a tag uses the fallback version in `app/build.gradle`; CI injects the version
  derived from the tag.

## Customize

- **Hidden packages** — `AppDataManage.HIDDEN_PACKAGES`; the launcher never lists itself.
- **Allowed system apps** — `AppDataManage.VISIBLE_SYSTEM_APPS`, for example a preinstalled Play Store.
- **Which settings app** — `AppDataManage.SETTINGS_PACKAGE`. By default the launcher picks a
  settings-like system app from its own launcher entries; if a box has several settings apps and the
  wrong one is picked, set the package you want pinned (it must have a launcher entry).
- **Card size / columns** — `card_width`, `card_gap` and `grid_side_inset` in `res/values/dimens.xml`;
  columns are derived from the usable width and clamped to 3–5.
- **Icon inset** — the `iconPadding` factor in `AppCardPresenter` (default `0.18`; larger means a
  smaller icon).
- **Text** — `res/values/strings.xml` and `res/values-zh-rCN/strings.xml` (section names, empty state,
  menu items, toasts).
- **Colors** — `res/values/colors.xml` (`detail_background` is the focused card colour).

## Limitations and troubleshooting

- Uses the old `com.android.support` libraries (leanback 27.0.1), not AndroidX.
- `targetSdkVersion` is 27. If you raise it to 30+, you must add
  `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES"/>` or a `<queries>` block,
  otherwise the app list will come back empty.
- Release builds enable `minifyEnabled` + `shrinkResources`. If a build crashes at startup, turn both
  off in `app/build.gradle` to isolate the cause.
- If the Settings card does not appear, check the package names on the box first:

  ```bash
  adb shell cmd package resolve-activity --brief -a android.settings.SETTINGS
  adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
  ```

  Then use `SETTINGS_PACKAGE` to pin the one that has a launcher entry.
- No unit tests. Originally adapted for the H96MAX RK3566 TV box (Android 11).

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE).
Upstream project: [JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher).
