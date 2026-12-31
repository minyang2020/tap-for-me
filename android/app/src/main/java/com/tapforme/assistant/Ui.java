package com.tapforme.assistant;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Programmatic-view helpers: this prototype deliberately has no XML layouts and no UI libraries. */
public final class Ui {
    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundStroke(int color, float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = round(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    /** Soft brand gradients used by the floating action tiles and icon badges. */
    public static GradientDrawable gradient(GradientDrawable.Orientation orientation, int[] colors,
                                            float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = new GradientDrawable(orientation, colors);
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) g.setStroke(strokePx, strokeColor);
        return g;
    }

    public static GradientDrawable ovalGradient(int[] colors) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        g.setShape(GradientDrawable.OVAL);
        return g;
    }

    /** Deterministic cool/warm avatar gradient for a contact name. */
    public static int[] avatarGradient(String seed) {
        int[][] pairs = {
                {0xFF60A5FA, 0xFF2563EB}, {0xFF34D399, 0xFF059669}, {0xFFFDBA74, 0xFFEA580C},
                {0xFFC084FC, 0xFF9333EA}, {0xFF5EEAD4, 0xFF0D9488}, {0xFFF9A8D4, 0xFFDB2777},
                {0xFF818CF8, 0xFF4F46E5}, {0xFFA8A29E, 0xFF57534E}
        };
        int h = seed == null ? 0 : seed.hashCode();
        return pairs[Math.floorMod(h, pairs.length)];
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(c, 2), 1f);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        else t.setTypeface(Typeface.DEFAULT);
        return t;
    }

    public static Button button(Context c, String s, int bg, int fg) {
        Button b = new Button(c);
        b.setText(s);
        b.setTextSize(16);
        b.setTextColor(fg);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(round(bg, dp(c, 14)));
        b.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        b.setMinHeight(dp(c, 50));
        b.setElevation(dp(c, 1));
        b.setStateListAnimator(null);
        return b;
    }

    /** Text button with a small leading vector icon, tinted to match the label. */
    public static Button button(Context c, String s, int bg, int fg, int iconRes) {
        Button b = button(c, s, bg, fg);
        b.setTextSize(15);
        setButtonIcon(b, iconRes, fg, 18);
        return b;
    }

    /** Give a button a crisp vector icon on the left. The explicit bounds keep buttons compact. */
    public static void setButtonIcon(Button b, int iconRes, int tint, int iconDp) {
        if (iconRes == 0) return;
        Context c = b.getContext();
        Drawable d = c.getResources().getDrawable(iconRes, c.getTheme()).mutate();
        d.setTint(tint);
        int size = dp(c, iconDp);
        d.setBounds(0, 0, size, size);
        b.setCompoundDrawablesRelative(d, null, null, null);
        b.setCompoundDrawablePadding(dp(c, 6));
        b.setGravity(Gravity.CENTER);
    }

    public static LinearLayout.LayoutParams lp(Context c, int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout card(Context c, int bg, int radiusDp, int paddingDp) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(roundStroke(bg, dp(c, radiusDp), Math.max(1, dp(c, 1)), 0xFFE2E8F0));
        l.setElevation(dp(c, 2));
        l.setPadding(dp(c, paddingDp), dp(c, paddingDp), dp(c, paddingDp), dp(c, paddingDp));
        return l;
    }

    public static void addSpace(LinearLayout parent, Context c, int dp) {
        View v = new View(c);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(c, dp)));
    }

    public static TextView center(TextView t) {
        t.setGravity(Gravity.CENTER);
        return t;
    }

    public static LinearLayout.LayoutParams margins(Context c, LinearLayout.LayoutParams p, int l, int t, int r, int b) {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static final int INK = Color.rgb(17, 24, 39);
    public static final int GRAY = Color.rgb(100, 116, 139);
    public static final int BG = Color.rgb(243, 246, 251);
    public static final int GREEN = Color.rgb(15, 157, 138);
    public static final int GREEN_BG = Color.rgb(230, 247, 243);
    public static final int AMBER_BG = Color.rgb(255, 243, 224);
    public static final int RED = Color.rgb(220, 38, 38);
}
