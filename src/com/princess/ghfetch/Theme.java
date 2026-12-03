package com.princess.ghfetch;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/** 主题色 + 全面屏（隐藏状态栏与导航栏，内容顶到最上）。 */
public class Theme {
    public final boolean night;

    public final int bg;          // 页面底色
    public final int text;        // 主文字
    public final int textDim;     // 次要文字
    public final int accent;      // 主色（按钮、选中）
    public final int cardBg;      // 卡片半透明底
    public final int cardStroke;  // 卡片描边
    public final int divider;
    public final int chipBg;
    public final int chipOn;
    public final int chipOnText;

    public Theme(Context c, Prefs p) {
        int mode = p.themeMode();
        boolean sysNight = (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (mode == Prefs.THEME_NIGHT) night = true;
        else if (mode == Prefs.THEME_DAY) night = false;
        else night = sysNight;

        if (night) {
            bg = 0xFF0B1220;
            text = 0xFFE6EDF3;
            textDim = 0xFF8B949E;
            accent = 0xFF79C0FF;
            cardBg = 0x1AFFFFFF;
            cardStroke = 0x33FFFFFF;
            divider = 0x1FFFFFFF;
            chipBg = 0x14FFFFFF;
            chipOn = 0xFF3FB950;
            chipOnText = 0xFF05261A;
        } else {
            bg = 0xFFF2F5FA;
            text = 0xFF16202C;
            textDim = 0xFF3E4A57;
            accent = 0xFF1F6FEB;
            cardBg = 0xB3FFFFFF;
            cardStroke = 0x33000000;
            divider = 0x14000000;
            chipBg = 0xF2FFFFFF;
            chipOn = 0xFF1F6FEB;
            chipOnText = 0xFFFFFFFF;
        }
    }

    /** 全面屏：状态栏也隐藏，内容顶到屏幕最上沿，不给电池那行留位置。 */
    public static void fullscreen(Activity a) {
        Window w = a.getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);

        if (Build.VERSION.SDK_INT >= 30) {
            // 内容延伸到系统栏区域，再用控制器把栏本身藏起来
            w.setDecorFitsSystemWindows(false);
            hideBars(w);
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            // 允许内容画到挖孔/刘海区域里面，不因摄像头挖孔整块往下推
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            w.setAttributes(lp);
        }
    }

    /**
     * onCreate 阶段 PhoneWindow 的 DecorView 还没生成，任何 getInsetsController()
     * 都会 NPE，所以统一先走旧版 API，再把隐藏交给 post 到挂载后执行。
     */
    private static void hideBars(final Window w) {
        final View decor = w.getDecorView();
        // 旧版 flags 在 API 30+ 仍然生效，且不会碰 DecorView 的内部状态
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        decor.post(() -> applyHideSafe(w));
    }

    /** 取控制器并隐藏，任何时机不对都静默跳过，绝不抛异常。 */
    private static void applyHideSafe(Window w) {
        try {
            WindowInsetsController ctl = w.getDecorView().getWindowInsetsController();
            if (ctl != null) applyHide(ctl);
        } catch (Throwable ignored) {
        }
    }

    private static void applyHide(WindowInsetsController ctl) {
        ctl.hide(WindowInsets.Type.statusBars());
        ctl.hide(WindowInsets.Type.navigationBars());
        ctl.setSystemBarsBehavior(
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    /** 系统栏被临时拉出后自动重新隐藏，避免顶部让出一条。 */
    public static void keepImmersive(final Window w) {
        if (Build.VERSION.SDK_INT < 30) return;
        w.getDecorView().setOnApplyWindowInsetsListener((v, insets) -> {
            applyHideSafe(w);
            return insets;
        });
        w.getDecorView().post(() -> applyHideSafe(w));
    }
}
