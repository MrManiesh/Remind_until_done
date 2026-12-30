package com.reminduntildone.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

public final class UiTheme {
    public static final int[] TAG_PALETTE = {
            0xFF6366F1, // Indigo
            0xFF0D9488, // Teal
            0xFFD97706, // Amber
            0xFFE11D48, // Rose
            0xFF2563EB, // Blue
            0xFF7C3AED, // Violet
            0xFF16A34A, // Green
            0xFF475569  // Slate
    };

    private UiTheme() {}

    public static boolean isDark(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int bgScreen(Context ctx) {
        return isDark(ctx) ? 0xFF0F172A : 0xFFF8FAFC;
    }

    public static int bgCard(Context ctx) {
        return isDark(ctx) ? 0xFF1E293B : 0xFFFFFFFF;
    }

    public static int bgCardAlt(Context ctx) {
        return isDark(ctx) ? 0xFF273549 : 0xFFF1F5F9;
    }

    public static int bgBar(Context ctx) {
        return isDark(ctx) ? 0xFF162032 : 0xFFFFFFFF;
    }

    public static int borderSubtle(Context ctx) {
        return isDark(ctx) ? 0xFF334155 : 0xFFE2E8F0;
    }

    public static int textPrimary(Context ctx) {
        return isDark(ctx) ? 0xFFF8FAFC : 0xFF0F172A;
    }

    public static int textSecondary(Context ctx) {
        return isDark(ctx) ? 0xFF94A3B8 : 0xFF475569;
    }

    public static int textMuted(Context ctx) {
        return isDark(ctx) ? 0xFF64748B : 0xFF94A3B8;
    }

    public static int primary(Context ctx) {
        return isDark(ctx) ? 0xFF818CF8 : 0xFF4F46E5;
    }

    public static int primarySoft(Context ctx) {
        return isDark(ctx) ? 0xFF312E81 : 0xFFE0E7FF;
    }

    public static int teal(Context ctx) {
        return isDark(ctx) ? 0xFF2DD4BF : 0xFF0D9488;
    }

    public static int tealSoft(Context ctx) {
        return isDark(ctx) ? 0xFF134E4A : 0xFFCCFBF1;
    }

    public static int warn(Context ctx) {
        return isDark(ctx) ? 0xFFFBBF24 : 0xFFD97706;
    }

    public static int warnSoft(Context ctx) {
        return isDark(ctx) ? 0xFF451A03 : 0xFFFEF3C7;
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
            d.setStroke(dp(ctx, 1), strokeColor);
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
