package com.jacky.launcher.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 扫描桌面上需要展示的应用。
 *
 * <p>规则：只显示用户自己安装的普通应用，系统自带应用一律屏蔽；
 * 唯一例外是系统设置，它固定排在所有应用的最后一项。</p>
 *
 * <p>只做一次 {@code queryIntentActivities}，然后完成去重、过滤和排序，
 * 不再对每个包单独调用 {@code getPackageInfo}。</p>
 */
public class AppDataManage {

    /**
     * 例外名单：即使命中"系统应用"屏蔽规则也仍然显示。
     * 例如盒子自带的 Play 商店 / 应用市场被藏掉后就没法启动了，把包名加进来即可。
     */
    private static final Set<String> VISIBLE_SYSTEM_APPS = new HashSet<>();

    /**
     * 固定在桌面最后一项显示的应用；null 表示自动解析系统设置应用。
     * 自动解析失败或想强制指定时，直接写死包名（该包必须在 launcher 列表里）。
     */
    private static final String SETTINGS_PACKAGE = null;

    /**
     * RK/Amlogic 盒子上常见、但即使将来被当成用户应用也不该出现在桌面的组件。
     * 需要调整时直接改这里即可。
     */
    private static final Set<String> HIDDEN_PACKAGES = new HashSet<>(Arrays.asList(
            "com.mbx.settingsmbox",
            "com.rockchip.wfd",
            "android.rockchip.update.service",
            "com.android.documentsui",
            "com.rockchips.dlna",
            "com.droidlogic.FileBrower",
            "com.rockchips.mediacenter"));

    /** 排序：固定最后的应用永远垫底，其余按名称。 */
    private static final Comparator<AppModel> ORDER = new Comparator<AppModel>() {
        private final Collator mCollator = Collator.getInstance(Locale.getDefault());

        @Override
        public int compare(AppModel lhs, AppModel rhs) {
            if (lhs.isPinnedLast() != rhs.isPinnedLast()) {
                return lhs.isPinnedLast() ? 1 : -1;
            }
            return mCollator.compare(lhs.getName(), rhs.getName());
        }
    };

    private final Context mContext;
    private final String mSelfPackage;

    public AppDataManage(Context context) {
        mContext = context.getApplicationContext();
        mSelfPackage = context.getPackageName();
    }

    /**
     * 一次性返回桌面上要显示的应用：用户应用 + 系统设置（最后一项）。
     */
    public List<AppModel> getAllApps() {
        PackageManager pm = mContext.getPackageManager();
        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> resolveInfos = pm.queryIntentActivities(launcherIntent, 0);
        List<AppModel> result = new ArrayList<>(resolveInfos.size());
        if (resolveInfos.isEmpty()) {
            // 老代码在这里留着 null 迭代器，结果为空时会在 hasNext() 上 NPE
            return result;
        }

        String settingsPackage = resolveSettingsPackage(pm, resolveInfos);

        Set<String> seenPackages = new HashSet<>();
        for (ResolveInfo info : resolveInfos) {
            ActivityInfo activityInfo = info.activityInfo;
            if (activityInfo == null || activityInfo.name == null) {
                continue;
            }
            String packageName = activityInfo.packageName;
            if (packageName == null) {
                continue;
            }
            // 同一个包声明多个 launcher 入口时只保留第一个，避免出现重复卡片
            if (!seenPackages.add(packageName)) {
                continue;
            }

            // 系统设置是唯一保留的系统应用，并且固定排在最后
            boolean isSettings = packageName.equals(settingsPackage);
            if (!isSettings) {
                if (isHidden(packageName)) {
                    continue;
                }
                if (isSystemApp(activityInfo.applicationInfo)
                        && !VISIBLE_SYSTEM_APPS.contains(packageName)) {
                    continue;
                }
            }

            AppModel app = new AppModel();
            app.setPackageName(packageName);
            app.setLauncherName(activityInfo.name);
            app.setName(loadName(pm, activityInfo, packageName));
            app.setPinnedLast(isSettings);
            result.add(app);
        }

        Collections.sort(result, ORDER);
        return result;
    }

    /**
     * 找出桌面最后那张"设置"卡片对应的包名。
     *
     * <p>不能只看 {@code ACTION_SETTINGS} 的解析结果：RK3566 这类盒子上通常有两套设置，
     * AOSP 的 {@code com.android.settings}（有 launcher 入口、就是桌面上的卡片）和厂商的
     * {@code com.mbx.settingsmbox}（可能没有 launcher 入口，却是 {@code ACTION_SETTINGS}
     * 的处理器）。只按 action 认包，会把真正有卡片的那个当成普通系统应用屏蔽掉，
     * 设置入口就消失了。</p>
     *
     * <p>所以只从真正出现在 launcher 列表里的包里挑，优先级：
     * 手动指定的 {@link #SETTINGS_PACKAGE} → launcher 里未被隐藏的设置类系统应用
     * → 能被 {@code ACTION_SETTINGS} 打开的应用 → 被隐藏的设置类应用（兜底）。</p>
     */
    private static String resolveSettingsPackage(PackageManager pm, List<ResolveInfo> launcherInfos) {
        if (SETTINGS_PACKAGE != null) {
            return SETTINGS_PACKAGE;
        }

        Set<String> launchable = new HashSet<>();
        List<String> settingsLike = new ArrayList<>();
        List<String> hiddenSettingsLike = new ArrayList<>();
        for (ResolveInfo info : launcherInfos) {
            ActivityInfo activityInfo = info.activityInfo;
            if (activityInfo == null || activityInfo.packageName == null) {
                continue;
            }
            String packageName = activityInfo.packageName;
            launchable.add(packageName);
            if (isSystemApp(activityInfo.applicationInfo)
                    && looksLikeSettings(packageName, activityInfo.name)) {
                if (HIDDEN_PACKAGES.contains(packageName)) {
                    hiddenSettingsLike.add(packageName);
                } else {
                    settingsLike.add(packageName);
                }
            }
        }

        // 优先恢复旧版本里本来就显示的那张设置卡片
        if (!settingsLike.isEmpty()) {
            return settingsLike.get(0);
        }

        // 包名被 OEM 改过时，退回到能响应 ACTION_SETTINGS 的那个
        try {
            List<ResolveInfo> handlers =
                    pm.queryIntentActivities(new Intent(Settings.ACTION_SETTINGS), 0);
            for (ResolveInfo handler : handlers) {
                ActivityInfo info = handler.activityInfo;
                if (info != null && info.packageName != null
                        && launchable.contains(info.packageName)) {
                    return info.packageName;
                }
            }
        } catch (RuntimeException ignored) {
            // 个别 ROM 不支持这个 action
        }

        // 最后才动用 HIDDEN_PACKAGES 里的设置类应用，保证至少留一个入口
        if (!hiddenSettingsLike.isEmpty()) {
            return hiddenSettingsLike.get(0);
        }
        return null;
    }

    /** 包名或 launcher Activity 名里带 setting 就认为是设置类应用。 */
    private static boolean looksLikeSettings(String packageName, String activityName) {
        if (packageName.toLowerCase(Locale.US).contains("setting")) {
            return true;
        }
        return activityName != null
                && activityName.toLowerCase(Locale.US).contains("setting");
    }

    private static String loadName(PackageManager pm, ActivityInfo activityInfo, String fallback) {
        try {
            CharSequence label = activityInfo.loadLabel(pm);
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (RuntimeException ignored) {
            // 个别应用标签异常时退回包名
        }
        return fallback;
    }

    private static boolean isSystemApp(ApplicationInfo info) {
        return info != null && (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
    }

    private boolean isHidden(String packageName) {
        // 自身用 getPackageName() 判断，改 applicationId 也不会把桌面自己列出来
        return packageName.equals(mSelfPackage) || HIDDEN_PACKAGES.contains(packageName);
    }
}
