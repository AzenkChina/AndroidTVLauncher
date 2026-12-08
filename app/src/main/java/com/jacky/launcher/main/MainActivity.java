package com.jacky.launcher.main;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;
import android.support.v17.leanback.app.BrowseFragment;
import android.support.v17.leanback.widget.ArrayObjectAdapter;
import android.support.v17.leanback.widget.HeaderItem;
import android.support.v17.leanback.widget.ListRow;
import android.support.v17.leanback.widget.ListRowPresenter;
import android.support.v17.leanback.widget.OnItemViewClickedListener;
import android.support.v17.leanback.widget.OnItemViewSelectedListener;
import android.support.v17.leanback.widget.Presenter;
import android.support.v17.leanback.widget.Row;
import android.support.v17.leanback.widget.RowPresenter;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.jacky.launcher.R;
import com.jacky.launcher.app.AppCardPresenter;
import com.jacky.launcher.app.AppDataManage;
import com.jacky.launcher.app.AppModel;
import com.jacky.launcher.app.FavoritesStore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 极简 TV 桌面。
 *
 * <p>分组：先是"常用"（为空时整组不显示），然后是"应用"（全部应用，系统设置固定在最后）。</p>
 */
public class MainActivity extends Activity implements AppCardPresenter.OnAppLongClickListener {

    /** "常用"最多显示几行。 */
    private static final int FAVORITE_ROWS = 2;

    /** 每行卡片数的上下限：一般 4~5 张，窄屏降到 3 张。 */
    private static final int MIN_COLUMNS = 3;
    private static final int MAX_COLUMNS = 5;

    private BrowseFragment mBrowseFragment;
    private ListRowPresenter mRowPresenter;
    private AppCardPresenter mCardPresenter;
    private AppDataManage mAppDataManage;
    private FavoritesStore mFavorites;
    private TextView mEmptyView;
    /** 每行卡片数，按屏幕宽度动态计算。 */
    private int mColumns = MAX_COLUMNS;

    /** 当前焦点所在的卡片，供遥控器菜单键使用。 */
    private AppModel mSelectedApp;

    /** 应用列表需要重建（有应用被安装/卸载/更新）。 */
    private boolean mDirty;
    private boolean mResumed;
    private boolean mReceiverRegistered;
    
    /** 桌面背景候选图，每次启动随机挑一张。 */
    private static final int[] BACKGROUNDS = {R.drawable.bg001, R.drawable.bg002};

    private final BroadcastReceiver mPackageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            mDirty = true;
            if (mResumed) {
                rebuildRows();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mBrowseFragment = (BrowseFragment) getFragmentManager().findFragmentById(R.id.browse_fragment);
        mEmptyView = (TextView) findViewById(R.id.empty_view);
        mAppDataManage = new AppDataManage(this);
        mFavorites = new FavoritesStore(this);

        initCardMetrics();

        mBrowseFragment.setHeadersState(BrowseFragment.HEADERS_DISABLED);

        mBrowseFragment.setOnItemViewClickedListener(new OnItemViewClickedListener() {
            @Override
            public void onItemClicked(Presenter.ViewHolder itemViewHolder, Object item,
                                      RowPresenter.ViewHolder rowViewHolder, Row row) {
                if (item instanceof AppModel) {
                    launchApp((AppModel) item);
                }
            }
        });
        mBrowseFragment.setOnItemViewSelectedListener(new OnItemViewSelectedListener() {
            @Override
            public void onItemSelected(Presenter.ViewHolder itemViewHolder, Object item,
                                       RowPresenter.ViewHolder rowViewHolder, Row row) {
                mSelectedApp = item instanceof AppModel ? (AppModel) item : null;
            }
        });

        registerPackageReceiver();
        rebuildRows();
        applyRandomBackground();
    }

    /**
     * 每次启动随机挑一张背景图。
     *
     * <p>刻意不持久化：需求是"每次启动随机"，把索引存进 SharedPreferences 会让第二次启动之后
     * 永远复用同一张。进程被回收后重建、或者桌面被重新拉起，都会走到这里换一张。</p>
     */
    private void applyRandomBackground() {
        ImageView background = (ImageView) findViewById(R.id.background_view);
        if (background == null) {
            return;
        }
        int index = new Random().nextInt(BACKGROUNDS.length);
        background.setImageResource(BACKGROUNDS[index]);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mResumed = true;
        if (mDirty) {
            rebuildRows();
        }
    }

    @Override
    protected void onPause() {
        mResumed = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (mReceiverRegistered) {
            unregisterReceiver(mPackageReceiver);
            mReceiverRegistered = false;
        }
        super.onDestroy();
    }

    /**
     * 遥控器上的"菜单/右键"键：对当前选中的卡片弹出和长按一样的菜单。
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_MENU && mSelectedApp != null) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                showAppMenu(mSelectedApp);
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onAppLongClick(AppModel app) {
        showAppMenu(app);
    }

    /**
     * 按屏幕宽度估算一行放几张卡片，再把可用宽度均分给每张卡片。
     *
     * <p>不直接写死像素：盒子的 density 上报差异很大（1080p 可能报 320dpi 也可能报 160dpi），
     * 所以先按理想宽度估列数并限制在 3~5 列，再反算卡片宽度。</p>
     *
     * <p>卡片宽度按“屏幕宽度减去左右内边距”来算：Leanback 的每一行本身有
     * browsePaddingStart/End（56dp）的内边距，如果按整屏宽度算，卡片会顶满两侧甚至超出一截，
     * 所以这里按可用宽度反算。</p>
     */
    private void initCardMetrics() {
        int desiredWidth = getResources().getDimensionPixelSize(R.dimen.card_width);
        int gap = getResources().getDimensionPixelSize(R.dimen.card_gap);
        int sideInset = getResources().getDimensionPixelSize(R.dimen.grid_side_inset);

        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(metrics);

        int usableWidth = Math.max(1, metrics.widthPixels - sideInset * 2);
        mColumns = Math.max(MIN_COLUMNS, Math.min(MAX_COLUMNS,
                usableWidth / (desiredWidth + gap)));

        int cardWidth = Math.max(1, (usableWidth - gap * (mColumns - 1)) / mColumns);
        int cardHeight = cardWidth * 9 / 16;

        mCardPresenter = new AppCardPresenter(cardWidth, cardHeight, this);
        mRowPresenter = new ListRowPresenter();
    }

    /**
     * 扫一次应用列表，拼出"常用 + 应用"两组后整体重建。
     */
    private void rebuildRows() {
        mDirty = false;

        List<AppModel> apps = mAppDataManage.getAllApps();

        Map<String, AppModel> byPackage = new HashMap<>();
        for (AppModel app : apps) {
            byPackage.put(app.getPackageName(), app);
        }
        // 卸载掉的应用从"常用"里清掉
        mFavorites.retainAll(new ArrayList<>(byPackage.keySet()));

        // 分辨率变化导致列数变少时上限跟着变小，从末尾丢掉多出来的
        List<String> storedFavorites = mFavorites.getFavorites();
        int limit = mColumns * FAVORITE_ROWS;
        if (storedFavorites.size() > limit) {
            storedFavorites = new ArrayList<>(storedFavorites.subList(0, limit));
            mFavorites.save(storedFavorites);
        }

        List<AppModel> favorites = new ArrayList<>();
        for (String packageName : storedFavorites) {
            AppModel app = byPackage.get(packageName);
            if (app != null) {
                favorites.add(app.copyAsFavorite());
            }
        }

        ArrayObjectAdapter rows = new ArrayObjectAdapter(mRowPresenter);
        if (!favorites.isEmpty()) {
            addRows(rows, favorites, getString(R.string.section_favorites));
        }
        addRows(rows, apps, getString(R.string.section_apps));
        mBrowseFragment.setAdapter(rows);

        boolean empty = apps.isEmpty();
        mEmptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void addRows(ArrayObjectAdapter rows, List<AppModel> data, String sectionName) {
        for (int start = 0, row = 0; start < data.size(); start += mColumns, row++) {
            ArrayObjectAdapter rowAdapter = new ArrayObjectAdapter(mCardPresenter);
            int end = Math.min(start + mColumns, data.size());
            for (int i = start; i < end; i++) {
                rowAdapter.add(data.get(i));
            }
            // 只在每组第一行放标题，避免每行都重复一次
            ListRow listRow = row == 0
                    ? new ListRow(new HeaderItem(sectionName), rowAdapter)
                    : new ListRow(rowAdapter);
            rows.add(listRow);
        }
    }

    private void launchApp(AppModel app) {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        // 用组件精确启动，避免同包多入口时打开到另一个 Activity
        intent.setComponent(new ComponentName(app.getPackageName(), app.getLauncherName()));
        // 从桌面启动必须新建任务，否则目标应用会叠在桌面自己的任务栈里
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            onLaunchFailed(app);
        } catch (SecurityException e) {
            onLaunchFailed(app);
        }
    }

    /**
     * 启动失败通常意味着应用刚被卸载：提示一下并刷新列表。
     */
    private void onLaunchFailed(AppModel app) {
        Toast.makeText(this, getString(R.string.toast_launch_failed, app.getName()),
                Toast.LENGTH_SHORT).show();
        mDirty = true;
        rebuildRows();
    }

    /**
     * 长按菜单：应用分组里是"置顶 / 卸载"，常用分组里是"剔除 / 卸载"。
     */
    private void showAppMenu(final AppModel app) {
        final boolean inFavorites = app.isFavorite();
        String first = getString(inFavorites ? R.string.menu_unpin : R.string.menu_pin);
        String second = getString(R.string.menu_uninstall);

        new AlertDialog.Builder(this)
                .setTitle(app.getName())
                .setItems(new String[]{first, second}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            if (inFavorites) {
                                removeFromFavorites(app);
                            } else {
                                pinToFavorites(app);
                            }
                        } else {
                            uninstall(app);
                        }
                    }
                })
                .show();
    }

    /**
     * 置顶：加入"常用"。最多两行，满了就静默忽略（不提示、不做任何操作）。
     */
    private void pinToFavorites(AppModel app) {
        String packageName = app.getPackageName();
        List<String> favorites = mFavorites.getFavorites();
        int limit = mColumns * FAVORITE_ROWS;
        if (!favorites.contains(packageName) && favorites.size() >= limit) {
            return;
        }
        mFavorites.addToFront(packageName);
        rebuildRows();
    }

    private void removeFromFavorites(AppModel app) {
        mFavorites.remove(app.getPackageName());
        rebuildRows();
    }

    private void uninstall(AppModel app) {
        Intent intent = new Intent(Intent.ACTION_DELETE);
        intent.setData(Uri.parse("package:" + app.getPackageName()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, getString(R.string.toast_uninstall_failed, app.getName()),
                    Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * 常驻桌面进程一般不会被销毁，注册在 onCreate 里可以覆盖
     * 「用户在别的应用里装/卸应用」的场景；广播里只置脏，避免连续安装时反复重建。
     */
    private void registerPackageReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(mPackageReceiver, filter);
        mReceiverRegistered = true;
    }
}
