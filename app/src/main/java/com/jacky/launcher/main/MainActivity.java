package com.jacky.launcher.main;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.support.v17.leanback.app.BrowseFragment;
import android.support.v17.leanback.widget.ArrayObjectAdapter;
import android.support.v17.leanback.widget.HeaderItem;
import android.support.v17.leanback.widget.ListRow;
import android.support.v17.leanback.widget.ListRowPresenter;
import android.support.v17.leanback.widget.OnItemViewClickedListener;
import android.support.v17.leanback.widget.Presenter;
import android.support.v17.leanback.widget.Row;
import android.support.v17.leanback.widget.RowPresenter;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.jacky.launcher.R;
import com.jacky.launcher.app.AppCardPresenter;
import com.jacky.launcher.app.AppDataManage;
import com.jacky.launcher.app.AppModel;

import java.util.ArrayList;
import java.util.List;

/**
 * 极简 TV 桌面：把可启动应用按屏幕宽度铺成若干行，点击即启动。
 */
public class MainActivity extends Activity {

    private BrowseFragment mBrowseFragment;
    private ListRowPresenter mRowPresenter;
    private AppCardPresenter mCardPresenter;
    private AppDataManage mAppDataManage;
    private TextView mEmptyView;
    /** 每行卡片数，按屏幕宽度动态计算。 */
    private int mColumns = 5;

    /** 应用列表需要重建（有应用被安装/卸载/更新）。 */
    private boolean mDirty;
    private boolean mResumed;
    private boolean mReceiverRegistered;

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

        registerPackageReceiver();
        rebuildRows();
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
     * 按屏幕宽度估算一行放几张卡片，再把行宽均分给每张卡片。
     *
     * <p>不直接写死像素：盒子的 density 上报差异很大（1080p 可能报 320dpi 也可能报 160dpi），
     * 先按理想宽度估列数并限制在 3~8 列，再反算卡片宽度，保证任何分辨率都能铺满一行。</p>
     */
    private void initCardMetrics() {
        int desiredWidth = getResources().getDimensionPixelSize(R.dimen.card_width);
        int gap = getResources().getDimensionPixelSize(R.dimen.card_gap);

        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(metrics);

        mColumns = Math.max(3, Math.min(8, metrics.widthPixels / (desiredWidth + gap)));
        int cardWidth = metrics.widthPixels / mColumns - gap;
        int cardHeight = cardWidth * 9 / 16;

        mCardPresenter = new AppCardPresenter(cardWidth, cardHeight);
        mRowPresenter = new ListRowPresenter();
    }

    /**
     * 扫一次应用列表，分成「应用 / 游戏」两组后整体重建。
     *
     * <p>每次都换一个新的 adapter 再 setAdapter，而不是 clear() 后逐行 add：
     * 后者会让 Leanback 的行选择在数据清空的一瞬间失效，装完应用回到桌面时可能出现「没有焦点」。</p>
     */
    private void rebuildRows() {
        mDirty = false;

        List<AppModel> apps = new ArrayList<>();
        List<AppModel> games = new ArrayList<>();
        for (AppModel app : mAppDataManage.getAllApps()) {
            if (app.isGame()) {
                games.add(app);
            } else {
                apps.add(app);
            }
        }

        ArrayObjectAdapter rows = new ArrayObjectAdapter(mRowPresenter);
        addRows(rows, apps, getString(R.string.section_apps));
        addRows(rows, games, getString(R.string.section_games));
        mBrowseFragment.setAdapter(rows);

        boolean empty = apps.isEmpty() && games.isEmpty();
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
     * 启动失败通常意味着应用刚被卸载：提示一下并立即刷新列表。
     */
    private void onLaunchFailed(AppModel app) {
        Toast.makeText(this, getString(R.string.toast_launch_failed, app.getName()),
                Toast.LENGTH_SHORT).show();
        mDirty = true;
        rebuildRows();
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
