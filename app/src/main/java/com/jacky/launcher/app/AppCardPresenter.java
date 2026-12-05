package com.jacky.launcher.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.support.v17.leanback.widget.ImageCardView;
import android.support.v17.leanback.widget.Presenter;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import com.jacky.launcher.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 应用卡片 Presenter。
 *
 * <p>图标在后台线程解码并做 LRU 缓存：主线程只负责把结果贴到卡片上，
 * 不再在 {@code onCreate} 里同步加载全部应用的图标。</p>
 *
 * <p>长按卡片会回调 {@link OnAppLongClickListener}，由 Activity 决定弹什么菜单。</p>
 */
public class AppCardPresenter extends Presenter {

    /** 长按卡片时回调给 Activity。 */
    public interface OnAppLongClickListener {
        void onAppLongClick(AppModel app);
    }

    /** 缓存多少个图标；超出后按最近最少使用淘汰。 */
    private static final int ICON_CACHE_COUNT = 64;

    /** 所有 Presenter 共用一组后台线程，避免反复创建线程池。 */
    private static final ExecutorService ICON_LOADER = Executors.newFixedThreadPool(2);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private final int mCardWidth;
    private final int mCardHeight;
    private final OnAppLongClickListener mLongClickListener;
    private final LruCache<String, Drawable> mIconCache =
            new LruCache<String, Drawable>(ICON_CACHE_COUNT) {
                @Override
                protected int sizeOf(String key, Drawable value) {
                    // 按条目数计数，避免依赖 Drawable 的具体类型
                    return 1;
                }
            };

    private Context mContext;
    private Drawable mPlaceholder;

    public AppCardPresenter(int cardWidth, int cardHeight,
                            OnAppLongClickListener longClickListener) {
        mCardWidth = cardWidth;
        mCardHeight = cardHeight;
        mLongClickListener = longClickListener;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        mContext = parent.getContext();
        if (mPlaceholder == null) {
            mPlaceholder = mContext.getResources().getDrawable(R.drawable.pic_default);
        }

        ImageCardView cardView = new ImageCardView(mContext) {
            private View mInfoField;
            private int mSelectedBackground;
            private int mDefaultBackground;

            @Override
            public void setSelected(boolean selected) {
                // 只解析一次，避免每次焦点移动都 findViewById + getColor
                if (mInfoField == null) {
                    mInfoField = findViewById(R.id.info_field);
                    mSelectedBackground = getResources().getColor(R.color.detail_background);
                    mDefaultBackground = getResources().getColor(R.color.default_background);
                }
                if (mInfoField != null) {
                    mInfoField.setBackgroundColor(selected ? mSelectedBackground : mDefaultBackground);
                }
                super.setSelected(selected);
            }
        };
        cardView.setFocusable(true);
        cardView.setFocusableInTouchMode(true);
        cardView.setMainImageDimensions(mCardWidth, mCardHeight);
        cardView.setMainImageScaleType(ImageView.ScaleType.CENTER_INSIDE);

        // 方形应用图标会被 CENTER_INSIDE 拉到和图片区一样高，看起来像“图标撑满卡片”。
        // 给图片区留一圈内边距，让图标只占约 2/3 高度，卡片周围也有呼吸感。
        int iconPadding = Math.round(Math.min(mCardWidth, mCardHeight) * 0.18f);
        ImageView mainImage = cardView.getMainImageView();
        if (mainImage != null) {
            mainImage.setPadding(iconPadding, iconPadding, iconPadding, iconPadding);
        }

        final CardViewHolder holder = new CardViewHolder(cardView);
        cardView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                if (holder.boundApp == null || mLongClickListener == null) {
                    return false;
                }
                mLongClickListener.onAppLongClick(holder.boundApp);
                return true;   // 吞掉松手后的点击，避免长按又启动一次
            }
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(ViewHolder viewHolder, Object item) {
        CardViewHolder holder = (CardViewHolder) viewHolder;
        AppModel app = (AppModel) item;

        holder.boundApp = app;
        holder.boundPackage = app.getPackageName();
        holder.cardView.setTitleText(app.getName());

        Drawable cached = mIconCache.get(app.getPackageName());
        if (cached != null) {
            holder.cardView.setMainImage(cached);
            return;
        }
        holder.cardView.setMainImage(mPlaceholder);
        loadIconAsync(holder, app);
    }

    @Override
    public void onUnbindViewHolder(ViewHolder viewHolder) {
        CardViewHolder holder = (CardViewHolder) viewHolder;
        holder.boundApp = null;
        holder.boundPackage = null;
        holder.cardView.setBadgeImage(null);
        holder.cardView.setMainImage(null);
    }

    private void loadIconAsync(final CardViewHolder holder, final AppModel app) {
        final String packageName = app.getPackageName();
        ICON_LOADER.execute(new Runnable() {
            @Override
            public void run() {
                final Drawable icon = loadIcon(packageName, app.getLauncherName());
                if (icon == null) {
                    // 应用可能刚被卸载，保留占位图即可
                    return;
                }
                mIconCache.put(packageName, icon);
                MAIN_HANDLER.post(new Runnable() {
                    @Override
                    public void run() {
                        // 卡片可能已被复用给别的应用，确认包名后再贴图
                        if (packageName.equals(holder.boundPackage)) {
                            holder.cardView.setMainImage(icon);
                        }
                    }
                });
            }
        });
    }

    private Drawable loadIcon(String packageName, String launcherName) {
        PackageManager pm = mContext.getPackageManager();
        if (launcherName != null) {
            try {
                return pm.getActivityIcon(new ComponentName(packageName, launcherName));
            } catch (PackageManager.NameNotFoundException ignored) {
                // 继续尝试应用级图标
            }
        }
        try {
            return pm.getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }

    /** 图标缓存占用的内存，卸载/低内存时可以直接丢掉。 */
    public void clearIconCache() {
        mIconCache.evictAll();
    }

    static class CardViewHolder extends ViewHolder {
        final ImageCardView cardView;
        /** 当前卡片绑定的包名，用于丢弃过期的异步回调。 */
        String boundPackage;
        /** 当前卡片绑定的数据，长按时用。 */
        AppModel boundApp;

        CardViewHolder(ImageCardView view) {
            super(view);
            cardView = view;
        }
    }
}
