package com.tapforme.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Programmatic-view helpers: this prototype deliberately has no XML layouts and no UI libraries.
 * The visual language follows design/mockups.css (v0.4): near-white page, white cards with a
 * hairline border and soft shadow, teal primary actions, warm orange accents.
 */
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
        l.setBackground(roundStroke(bg, dp(c, radiusDp), Math.max(1, dp(c, 1)), BORDER));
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

    // ---- v0.4 design helpers ----------------------------------------------------------------

    /** Full-height gradient primary button with optional white icon. */
    public static Button primary(Context c, String label, int iconRes, int heightDp, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1BB9A0, 0xFF0B8B7C});
        g.setCornerRadius(dp(c, 18));
        b.setBackground(ripple(g, 0x33FFFFFF, dp(c, 18)));
        b.setElevation(dp(c, 3));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, heightDp));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        if (iconRes != 0) setButtonIcon(b, iconRes, Color.WHITE, 20);
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    /** Full-height red stop button for the busy home state. */
    public static Button danger(Context c, String label, int iconRes, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFED5D55, 0xFFCD352F});
        g.setCornerRadius(dp(c, 20));
        b.setBackground(ripple(g, 0x33FFFFFF, dp(c, 20)));
        b.setElevation(dp(c, 3));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 64));
        if (iconRes != 0) setButtonIcon(b, iconRes, Color.WHITE, 22);
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    /** Quiet white button with hairline border (secondary actions). */
    public static Button ghost(Context c, String label, int iconRes, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(15);
        b.setTextColor(INK_2);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(roundStroke(Color.WHITE, dp(c, 15), dp(c, 1), 0xFFDCE7F0));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        if (iconRes != 0) setButtonIcon(b, iconRes, INK_2, 18);
        if (l != null) b.setOnClickListener(l);
        return b;
    }

    private static Drawable ripple(Drawable content, int rippleColor, int radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content,
                round(0xFFFFFFFF, radiusPx));
    }

    /** Small rounded square with a tinted vector icon (38dp look). */
    public static ImageView iconBox(Context c, int iconRes, int bg, int tint, int sizeDp, int radiusDp) {
        ImageView v = new ImageView(c);
        v.setImageResource(iconRes);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setBackground(round(bg, dp(c, radiusDp)));
        v.setPadding(dp(c, sizeDp * 0.25f), dp(c, sizeDp * 0.25f), dp(c, sizeDp * 0.25f), dp(c, sizeDp * 0.25f));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    /** Rounded gradient badge with a one-glyph brand label (provider badges). */
    public static TextView brandBadge(Context c, String glyph, int[] colors, int sizeDp, int radiusDp, float sp) {
        TextView t = text(c, glyph, sp, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        if (colors != null) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
            g.setCornerRadius(dp(c, radiusDp));
            t.setBackground(g);
        } else {
            t.setBackground(roundStroke(Color.WHITE, dp(c, radiusDp), dp(c, 1), 0xFFC7D5E2));
            t.setTextColor(0xFF6B7D90);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        t.setLayoutParams(p);
        return t;
    }

    /** White rounded card with hairline border, padding in dp. No elevation for the flat design. */
    public static LinearLayout panel(Context c, int radiusDp, int padH, int padV) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(roundStroke(Color.WHITE, dp(c, radiusDp), Math.max(1, dp(c, 1)), BORDER));
        l.setPadding(dp(c, padH), dp(c, padV), dp(c, padH), dp(c, padV));
        return l;
    }

    /** Screen header: circular back button + bold title. */
    public static LinearLayout topBar(Activity a, String title) {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, dp(a, 8), 0, dp(a, 12));
        Button back = new Button(a);
        back.setBackground(roundStroke(Color.WHITE, dp(a, 20), dp(a, 1), 0xFFE2EAF2));
        back.setPadding(0, 0, 0, 0);
        back.setMinWidth(0);
        back.setMinimumWidth(0);
        back.setStateListAnimator(null);
        setButtonIcon(back, R.drawable.ic_arrow_left, INK, 20);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> a.finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(a, 40), dp(a, 40)));
        TextView t = text(a, title, 19, INK, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.setMargins(dp(a, 12), 0, 0, 0);
        bar.addView(t, tp);
        return bar;
    }

    /** Vertical scroll body with 18dp side padding on the near-white page background. */
    public static LinearLayout scrollBody(Activity a, ScrollView[] out) {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setBackgroundColor(BG);
        sv.setClipToPadding(false);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(a, 18), dp(a, 6), dp(a, 18), dp(a, 32));
        sv.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        out[0] = sv;
        return body;
    }

    public static void setStatusBar(Activity a, int color) {
        Window w = a.getWindow();
        w.setStatusBarColor(color);
        w.setNavigationBarColor(BG);
        View d = w.getDecorView();
        d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    /** Section heading with a teal accent bar, e.g. “现在能做什么”. */
    public static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s, 13, 0xFF3A5065, true);
        return t;
    }

    /** Horizontal divider line. */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0xFFEEF3F8);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    /** Colored round bullet with a tiny icon, used inside about/feature rows. */
    public static ImageView bullet(Context c, int iconRes, int bg, int tint) {
        return iconBox(c, iconRes, bg, tint, 30, 15);
    }

    public static final int INK = Color.rgb(20, 33, 46);
    public static final int INK_2 = Color.rgb(61, 79, 97);
    public static final int MUTED = Color.rgb(107, 125, 144);
    public static final int GRAY = Color.rgb(100, 116, 139);
    public static final int BG = Color.rgb(244, 247, 251);
    public static final int GREEN = Color.rgb(15, 157, 138);
    public static final int GREEN_STRONG = Color.rgb(11, 127, 113);
    public static final int GREEN_BG = Color.rgb(230, 247, 243);
    public static final int AMBER_BG = Color.rgb(255, 245, 230);
    public static final int AMBER_INK = Color.rgb(183, 106, 22);
    public static final int ACCENT = Color.rgb(255, 138, 61);
    public static final int ACCENT_SOFT = Color.rgb(255, 243, 232);
    public static final int RED = Color.rgb(214, 56, 49);
    public static final int BORDER = Color.rgb(226, 232, 240);
    public static final int INDIGO = Color.rgb(91, 91, 214);
    public static final int BLUE = Color.rgb(46, 124, 214);
}
