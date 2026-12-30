package com.reminduntildone.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

import com.reminduntildone.R;
import com.reminduntildone.data.SettingsStore;
import com.reminduntildone.model.AppSettings;

public final class UiTheme {
    // Palette harmonized with Option 1 logo (Coral-Orange, Mint-Teal, Warm Cream & Charcoal Ink)
    public static final int[] TAG_PALETTE = {
            0xFFFF5A36, // Coral Orange
            0xFF12B896, // Mint Teal
            0xFFF59E0B, // Warm Amber
            0xFFE11D48, // Crimson Rose
            0xFF2563EB, // Cobalt Blue
            0xFF7C3AED, // Electric Violet
            0xFF16A34A, // Emerald
            0xFF27272A  // Charcoal Ink
    };

    private UiTheme() {}

    public static void applyActivityTheme(Activity activity, boolean isDialog) {
        int mode = SettingsStore.getThemeMode(activity);
        if (isDialog) {
            if (mode == AppSettings.THEME_LIGHT) {
                activity.setTheme(R.style.Theme_RemindUntilDone_Dialog_Light);
            } else if (mode == AppSettings.THEME_DARK) {
                activity.setTheme(R.style.Theme_RemindUntilDone_Dialog_Dark);
            } else {
                activity.setTheme(R.style.Theme_RemindUntilDone_Dialog);
            }
        } else {
            if (mode == AppSettings.THEME_LIGHT) {
                activity.setTheme(R.style.Theme_RemindUntilDone_Light);
            } else if (mode == AppSettings.THEME_DARK) {
                activity.setTheme(R.style.Theme_RemindUntilDone_Dark);
            } else {
                activity.setTheme(R.style.Theme_RemindUntilDone);
            }
        }
    }

    public static boolean isDark(Context ctx) {
        int pref = SettingsStore.getThemeMode(ctx);
        if (pref == AppSettings.THEME_LIGHT) return false;
        if (pref == AppSettings.THEME_DARK) return true;
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    // Warm Cream in Light mode, Deep Charcoal Ink in Dark mode
    public static int bgScreen(Context ctx) {
        return isDark(ctx) ? 0xFF141417 : 0xFFFAF6F0;
    }

    public static int bgCard(Context ctx) {
        return isDark(ctx) ? 0xFF1E1E24 : 0xFFFFFFFF;
    }

    public static int bgCardAlt(Context ctx) {
        return isDark(ctx) ? 0xFF27272F : 0xFFF3ECE1;
    }

    public static int bgBar(Context ctx) {
        return isDark(ctx) ? 0xFF18181D : 0xFFFFFDF9;
    }

    // Bold neo-brutalist charcoal ink outline in Light mode, crisp slate-charcoal border in Dark mode
    public static int borderSubtle(Context ctx) {
        return isDark(ctx) ? 0xFF34343F : 0xFF18181B;
    }

    public static int textPrimary(Context ctx) {
        return isDark(ctx) ? 0xFFFAF6F0 : 0xFF18181B;
    }

    public static int textSecondary(Context ctx) {
        return isDark(ctx) ? 0xFFA1A1AA : 0xFF52525B;
    }

    public static int textMuted(Context ctx) {
        return isDark(ctx) ? 0xFF71717A : 0xFF71717A;
    }

    // Primary: Coral-Orange from Option 1 Bell
    public static int primary(Context ctx) {
        return isDark(ctx) ? 0xFFFF6B4A : 0xFFFF5A36;
    }

    public static int primarySoft(Context ctx) {
        return isDark(ctx) ? 0xFF3D1D16 : 0xFFFFE4DC;
    }

    // Done / Success: Mint-Teal from Option 1 Checkmark Badge
    public static int teal(Context ctx) {
        return isDark(ctx) ? 0xFF2CE5BD : 0xFF12B896;
    }

    public static int tealSoft(Context ctx) {
        return isDark(ctx) ? 0xFF133A32 : 0xFFD5F9EE;
    }

    public static int warn(Context ctx) {
        return isDark(ctx) ? 0xFFFBBF24 : 0xFFD97706;
    }

    public static int warnSoft(Context ctx) {
        return isDark(ctx) ? 0xFF3F2B08 : 0xFFFEF3C7;
    }

    public static int urgent(Context ctx) {
        return isDark(ctx) ? 0xFFFB7185 : 0xFFE11D48;
    }

    public static int urgentSoft(Context ctx) {
        return isDark(ctx) ? 0xFF4C0519 : 0xFFFFE4E6;
    }

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable cardDrawable(Context ctx, int fillColor, int strokeColor, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeColor != 0) {
            d.setStroke(dp(ctx, 1.5f), strokeColor);
        }
        return d;
    }

    public static Drawable rippleCard(Context ctx, int fillColor, int strokeColor, float radiusDp) {
        GradientDrawable content = cardDrawable(ctx, fillColor, strokeColor, radiusDp);
        int rippleColor = isDark(ctx) ? 0x33FFFFFF : 0x1A000000;
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static int withAlpha(int color, int alpha255) {
        return Color.argb(alpha255, Color.red(color), Color.green(color), Color.blue(color));
    }
}
