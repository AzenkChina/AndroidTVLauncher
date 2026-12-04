package com.jacky.launcher.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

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
 * <p>只做一次 {@code queryIntentActivities}，然后完成去重、过滤和排序，
 * 不再对每个包单独调用 {@code getPackageInfo}（少 N 次 binder 调用）。</p>
 */
public class AppDataManage {

    /**
     * RK/Amlogic 盒子上常见、但不希望出现在桌面的系统组件。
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

    /** 按当前语言排序；中文会按拼音顺序排列。 */
    private static final Comparator<AppModel> BY_NAME = new Comparator<AppModel>() {
        private final Collator mCollator = Collator.getInstance(Locale.getDefault());

        @Override
        public int compare(AppModel lhs, AppModel rhs) {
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
     * 一次性返回桌面上所有可启动应用（含游戏），由调用方决定如何分组。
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
            if (isHiddenApp(packageName)) {
                continue;
            }

            AppModel app = new AppModel();
            app.setPackageName(packageName);
            app.setLauncherName(activityInfo.name);
            app.setName(loadName(pm, activityInfo, packageName));
            app.setGame(isGame(activityInfo.applicationInfo));
            result.add(app);
        }

        Collections.sort(result, BY_NAME);
        return result;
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

    private static boolean isGame(ApplicationInfo info) {
        return info != null && (info.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
    }

    private boolean isHiddenApp(String packageName) {
        // 自身用 getPackageName() 判断，改 applicationId 也不会把桌面自己列出来
        return packageName.equals(mSelfPackage) || HIDDEN_PACKAGES.contains(packageName);
    }
}
