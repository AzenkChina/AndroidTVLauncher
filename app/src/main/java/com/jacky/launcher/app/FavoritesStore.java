package com.jacky.launcher.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * "常用"分组的持久化：按置顶顺序保存包名，最近置顶的排在最前面。
 *
 * <p>用换行分隔存成一个字符串——包名里不会出现换行，比引入 JSON 依赖更简单。</p>
 */
public class FavoritesStore {

    private static final String PREFS_NAME = "launcher";
    private static final String KEY_FAVORITES = "favorites";
    private static final String SEPARATOR = "\n";

    private final SharedPreferences mPrefs;

    public FavoritesStore(Context context) {
        mPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * @return 常用应用的包名，最近置顶的在前。
     */
    public List<String> getFavorites() {
        String raw = mPrefs.getString(KEY_FAVORITES, "");
        List<String> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        for (String packageName : raw.split(SEPARATOR)) {
            if (!packageName.isEmpty()) {
                result.add(packageName);
            }
        }
        return result;
    }

    public boolean contains(String packageName) {
        return getFavorites().contains(packageName);
    }

    /**
     * 置顶：已存在则先摘掉再插到最前面，所以重复置顶会把应用提到最前。
     */
    public void addToFront(String packageName) {
        List<String> favorites = getFavorites();
        favorites.remove(packageName);
        favorites.add(0, packageName);
        save(favorites);
    }

    public void remove(String packageName) {
        List<String> favorites = getFavorites();
        if (favorites.remove(packageName)) {
            save(favorites);
        }
    }

    /** 卸载后清理：只保留仍然安装着的应用。 */
    public void retainAll(List<String> installedPackages) {
        List<String> favorites = getFavorites();
        if (favorites.retainAll(installedPackages)) {
            save(favorites);
        }
    }

    public void save(List<String> favorites) {
        StringBuilder builder = new StringBuilder();
        for (String packageName : favorites) {
            if (builder.length() > 0) {
                builder.append(SEPARATOR);
            }
            builder.append(packageName);
        }
        mPrefs.edit().putString(KEY_FAVORITES, builder.toString()).apply();
    }
}
