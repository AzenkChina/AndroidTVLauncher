package com.jacky.launcher.widget;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.jacky.launcher.R;
import com.jacky.launcher.util.LunarCalendar;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 桌面右上角的日期 / 农历 / 时间。
 *
 * <p>每秒刷新一次并对齐到整秒；视图从窗口摘下时停止计时，不会在后台空转。</p>
 */
public class DateTimeHeader extends LinearLayout {

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Date mNow = new Date();
    private final SimpleDateFormat mTimeFormat = new SimpleDateFormat("HH:mm:ss", Locale.CHINA);
    private final SimpleDateFormat mDateFormat = new SimpleDateFormat("yyyy年M月d日 EEEE", Locale.CHINA);

    private final Runnable mTicker = new Runnable() {
        @Override
        public void run() {
            update();
            // 对齐到下一整秒，避免每分钟漂移
            mHandler.postDelayed(this, 1000 - System.currentTimeMillis() % 1000);
        }
    };

    private TextView mTimeView;
    private TextView mDateView;
    private TextView mLunarView;

    public DateTimeHeader(Context context) {
        this(context, null);
    }

    public DateTimeHeader(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public DateTimeHeader(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        LayoutInflater.from(context).inflate(R.layout.view_datetime_header, this, true);
        mTimeView = findViewById(R.id.clock_time);
        mDateView = findViewById(R.id.clock_date);
        mLunarView = findViewById(R.id.clock_lunar);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mHandler.removeCallbacks(mTicker);
        mHandler.post(mTicker);
    }

    @Override
    protected void onDetachedFromWindow() {
        mHandler.removeCallbacks(mTicker);
        super.onDetachedFromWindow();
    }

    private void update() {
        long now = System.currentTimeMillis();
        mNow.setTime(now);

        mTimeView.setText(mTimeFormat.format(mNow));
        mDateView.setText(mDateFormat.format(mNow));

        String lunar = LunarCalendar.format(now);
        if (lunar == null) {
            // Android 7.0 以下没有系统中文历，只显示公历
            mLunarView.setVisibility(View.GONE);
        } else {
            mLunarView.setVisibility(View.VISIBLE);
            mLunarView.setText(lunar);
        }
    }
}
