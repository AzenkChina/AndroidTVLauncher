package com.jacky.launcher.util;

import android.os.Build;

/**
 * 农历日期格式化。
 *
 * <p>直接用系统自带的 ICU 中文历（API 24+）换算，既不引第三方库，也不用维护万年历数据表。
 * Android 7.0 以下没有该 API，{@link #format(long)} 返回 null，界面只显示公历。</p>
 */
public final class LunarCalendar {

    /** 正月～腊月。 */
    private static final String[] MONTH_NAMES = {
            "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"};

    private static final String[] DIGITS = {
            "一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};

    private LunarCalendar() {
    }

    /**
     * @return 形如「农历十月十六」的文本；系统版本不支持时返回 null。
     */
    public static String format(long timeMillis) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return null;
        }
        return IcuLunar.format(timeMillis);
    }

    /**
     * 单独放一个类：低版本设备上 {@code android.icu} 不存在，
     * 只有真正调用到这里时才会加载，避免类加载期就解析失败。
     */
    private static final class IcuLunar {

        private IcuLunar() {
        }

        static String format(long timeMillis) {
            android.icu.util.ChineseCalendar calendar = new android.icu.util.ChineseCalendar();
            calendar.setTimeInMillis(timeMillis);

            int month = calendar.get(android.icu.util.ChineseCalendar.MONTH);       // 0 基，0 = 正月
            int day = calendar.get(android.icu.util.ChineseCalendar.DAY_OF_MONTH);  // 1~30
            boolean leap = calendar.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) == 1;

            if (month < 0 || month >= MONTH_NAMES.length || day < 1 || day > 30) {
                return null;
            }

            StringBuilder builder = new StringBuilder("农历");
            if (leap) {
                builder.append('闰');
            }
            builder.append(MONTH_NAMES[month]).append('月').append(dayName(day));
            return builder.toString();
        }
    }

    /** 初一…初十、十一…十九、二十、廿一…廿九、三十。 */
    private static String dayName(int day) {
        if (day <= 10) {
            return "初" + DIGITS[day - 1];
        }
        if (day < 20) {
            return "十" + DIGITS[day - 11];
        }
        if (day == 20) {
            return "二十";
        }
        if (day < 30) {
            return "廿" + DIGITS[day - 21];
        }
        return "三十";
    }
}
