package com.jacky.launcher.app;

/**
 * 桌面卡片对应的数据模型。
 *
 * <p>同一个应用会出现在"常用"和"应用"两个分组里，所以两边各用一个实例：
 * {@link #isFavorite()} 只用来决定长按菜单显示哪两项。</p>
 */
public class AppModel {

    private String packageName;
    private String launcherName;
    private String name;
    /** 这张卡片是否来自"常用"分组。 */
    private boolean favorite;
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

    public boolean isFavorite() {
        return favorite;
    }

    public void setFavorite(boolean favorite) {
        this.favorite = favorite;
    }

    public boolean isPinnedLast() {
        return pinnedLast;
    }

    public void setPinnedLast(boolean pinnedLast) {
        this.pinnedLast = pinnedLast;
    }

    /**
     * 复制一份并标记为"常用"卡片。
     */
    public AppModel copyAsFavorite() {
        AppModel copy = new AppModel();
        copy.packageName = packageName;
        copy.launcherName = launcherName;
        copy.name = name;
        copy.favorite = true;
        return copy;
    }

    @Override
    public String toString() {
        return "AppModel{packageName='" + packageName + "', name='" + name + "', favorite=" + favorite
                + ", pinnedLast=" + pinnedLast + '}';
    }
}
