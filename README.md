# AndroidTVLauncher

[![CI](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/ci.yml)
[![Release](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml/badge.svg)](https://github.com/AzenkChina/AndroidTVLauncher/actions/workflows/release.yml)

A deliberately minimal Android TV launcher. It registers itself as the `HOME` app, renders every
launchable app as a Leanback card grid, and starts the selected app with the D-pad — nothing else.
No media library, no video player, no web content.

Derived from [JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher)
(GPL-3.0); the media/video modules were stripped, leaving ≈550 lines of Java.

## Features

- **Home replacement** — declares `android.intent.category.HOME` (plus `LAUNCHER`), so it can be
  chosen as the system launcher.
- **Leanback UI** — `BrowseFragment` with navigation headers disabled and `ImageCardView` cards.
- **Clock header** — top-right corner shows the time (HH:mm:ss), the Gregorian date with weekday,
  and the Chinese lunar date. The lunar part needs Android 7.0 (API 24) or newer; older devices just
  show date and time.
- **Alphabetical order** — `Collator` sorting, so Chinese app names come out in pinyin order.
- **Separate games section** — apps declaring `android:isGame="true"` get their own section.
- **Adaptive grid** — 3–8 columns and 16:9 cards computed from the real screen width; works on
  720p / 1080p / 4K and on boxes that report an unusual density.
- **Live list** — the grid is rebuilt when apps are installed, removed or updated, without a reboot.
- **Non-blocking icons** — decoded on a 2-thread pool, cached in an `LruCache` (64 entries), with a
  placeholder while loading.
- **Fail-safe launching** — explicit `ComponentName`, `FLAG_ACTIVITY_NEW_TASK`, and a toast plus
  list refresh if the app disappeared in the meantime.
- **Only your own apps** — every `FLAG_SYSTEM` app is hidden, so the grid only lists what you
  installed; the system Settings app is pinned as the very last card so it stays reachable.

## Layout

```
┌──────────────────────────────────────────────┐
│ Applications                                 │
│ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐  │
│ │  icon  │ │  icon  │ │  icon  │ │  icon  │  │
│ └────────┘ └────────┘ └────────┘ └────────┘  │
│ ┌────────┐ ┌────────┐ ...                    │
│ │  icon  │ │  icon  │                        │
│ └────────┘ └────────┘                        │
│ Games                                        │
│ ┌────────┐ ...                               │
└──────────────────────────────────────────────┘
```

Every row holds as many cards as fit the screen; the section title is drawn on the first row of
each section only.

## Code map

| File | Responsibility |
| --- | --- |
| `app/src/main/java/com/jacky/launcher/main/MainActivity.java` | Home entry point: scans apps, builds rows, handles clicks, refreshes on package changes |
| `app/src/main/java/com/jacky/launcher/app/AppDataManage.java` | One `queryIntentActivities` pass → dedupe, filter, sort |
| `app/src/main/java/com/jacky/launcher/app/AppModel.java` | Card data (`packageName`, `launcherName`, `name`, `game`) |
| `app/src/main/java/com/jacky/launcher/app/AppCardPresenter.java` | Card rendering + asynchronous icon loading/caching |

## Build

Requirements: **JDK 8** (AGP 3.3.0 / Gradle 4.10.1 do not run on newer JDKs) and Android SDK
Platform 27. The SDK path goes into `local.properties` (`sdk.dir=...`).

```bash
./gradlew assembleDebug     # debug APK
./gradlew assembleRelease   # signed release APK (see below)
```

Key config: `minSdkVersion 17`, `compileSdkVersion 27`, `targetSdkVersion 27`, version `2.2 (22)`.

## Signing

The release build is signed with `AndroidTVLauncherKey.jks`, which is **committed to this repository
on purpose**: this is a personal project, the key was generated ad hoc, and there is nothing to
protect. CI therefore needs no secrets at all.

Defaults live in `app/build.gradle` — keystore `AndroidTVLauncherKey.jks` at the repo root, alias
`launcher`. They can still be overridden by `-P` properties, `local.properties`, or environment
variables:

```properties
RELEASE_STORE_FILE=path/to/another.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
```

If the keystore file is missing, the build prints a warning and produces an **unsigned** release APK.

## CI/CD

Two GitHub Actions workflows are included:

| Workflow | Trigger | Result |
| --- | --- | --- |
| [`ci.yml`](.github/workflows/ci.yml) | push to `master`/`main`, any PR, manual run | builds a debug APK and uploads it as the `app-debug-<sha>` artifact |
| [`release.yml`](.github/workflows/release.yml) | pushing a tag matching `v*` | builds a **signed** release APK, verifies the signature, and publishes a GitHub Release with the APK attached |

No repository secrets are required: the keystore is committed and the signing defaults are part of
the build script.

### Cut a release

```bash
git tag -a v2.3.0 -m "2.3.0"
git push origin v2.3.0
```

The tag drives the version: `v2.3.0` → `versionName 2.3.0`, `versionCode 20300`
(`major * 10000 + minor * 100 + patch`). `v1` and `v1.2` tags are accepted too.

Notes:

- CI runs inside a pinned `eclipse-temurin:8-jdk` container, so the build environment does not
  drift with the runner image. The current `sdkmanager` requires JDK 17, so the SDK is bootstrapped
  with the 2020 command-line tools (`6609375`), which still run on Java 8.
- Dependencies resolve from `google()` and `mavenCentral()` only. If a transitive dependency of
  AGP 3.3.0 fails to resolve, uncomment `jcenter()` in `build.gradle` temporarily.

## Customize

- **Hidden packages** — `HIDDEN_PACKAGES` in `AppDataManage`; the launcher never lists itself.
- **System apps** — every `FLAG_SYSTEM` app is hidden. Add exceptions to `VISIBLE_SYSTEM_APPS`
  (for example a preinstalled Play Store), and set `SETTINGS_PACKAGE` if auto-detection picks a
  different settings app than the one you want pinned at the end.
- **Card size / columns** — `card_width` and `card_gap` in `res/values/dimens.xml`
  (columns are derived from screen width, clamped to 3–8).
- **Section titles, empty state, toast** — `res/values/strings.xml` and `res/values-zh-rCN/strings.xml`.
- **Theme/colors** — `res/values/colors.xml` (`detail_background` is the focused card colour).

## Notes and limitations

- Uses the old `com.android.support` libraries (leanback 27.0.1), not AndroidX.
- `targetSdkVersion` is 27. If you raise it to 30+, you must add
  `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES"/>` or a `<queries>` block,
  otherwise the app list will come back empty.
- The games section relies on `android:isGame="true"`; most third-party games don't declare it, so
  the section is often absent.
- Release builds enable `minifyEnabled` + `shrinkResources`. If a build crashes at startup, turn both
  off in `app/build.gradle` to isolate the cause.
- No unit tests. Originally adapted for the H96MAX RK3566 TV box (Android 11).

## License

GNU General Public License v3.0 — see [LICENSE](LICENSE).
Upstream project: [JackyAndroid/AndroidTVLauncher](https://github.com/JackyAndroid/AndroidTVLauncher).
