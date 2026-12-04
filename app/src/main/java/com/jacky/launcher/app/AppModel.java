package com.jacky.launcher.app;

/**
 * 桌面卡片对应的数据模型。
 *
 * <p>只保留真正会被用到的字段；图标不再由数据层提前加载，
 * 而是由 {@link AppCardPresenter} 在后台线程按需加载并缓存。</p>
 */
public class AppModel {

    private String packageName;
    private String launcherName;
    private String name;
    private boolean game;
    /** 是否固定排在列表最后（系统设置）。 */
    private boolean pinnedLast;

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public String getLauncherName() {
        return launcherName;
    }

    public void setLauncherName(String launcherName) {
        this.launcherName = launcherName;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isGame() {
        return game;
    }

    public void setGame(boolean game) {
        this.game = game;
    }

    public boolean isPinnedLast() {
        return pinnedLast;
    }

    public void setPinnedLast(boolean pinnedLast) {
        this.pinnedLast = pinnedLast;
    }

    @Override
    public String toString() {
        return "AppModel{packageName='" + packageName + "', name='" + name + "', game=" + game
                + ", pinnedLast=" + pinnedLast + '}';
    }
}
