package com.tapforme.assistant;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * The always-present little white dot. It owns all floating UI (dot, choice panel, contact list,
 * confirm card), speaking prompts and dragging/snapping to the screen edge.
 */
public class FloatingDotService extends Service {
    private static final String TAG = "TapForMe";
    private static final String CHANNEL_ID = "mom_helper_fg";
    private static final int NOTIF_ID = 1001;
    private static volatile FloatingDotService INSTANCE;

    private WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private View dotView;
    private WindowManager.LayoutParams dotLp;
    private View panelView;
    private View contactsView;
    private View confirmView;
    private boolean hiddenForCapture = false;
    private ValueAnimator snapAnim;
    private int dotSize, screenW, screenH;
    private boolean dead = false;
    private volatile boolean failedState = false;

    public static boolean isRunning() {
        return INSTANCE != null;
    }

    public static void hideForCapture() {
        FloatingDotService s = INSTANCE;
        if (s != null) s.doHideForCapture();
    }

    public static void restoreAfterCapture() {
        FloatingDotService s = INSTANCE;
        if (s != null) s.doRestoreAfterCapture();
    }

    /** Ask the dot to redraw (e.g. it turned into the red "停" button because a task started). */
    public static void refreshDot() {
        FloatingDotService s = INSTANCE;
        if (s == null) return;
        s.handler.post(() -> { if (s.dotView != null) s.dotView.invalidate(); });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        TtsSpeaker.get(this);
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "FloatingDotService started without overlay permission; stopping");
            stopSelf();
            return;
        }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        dotSize = Ui.dp(this, 92);
        try {
            createChannel();
            startForeground(NOTIF_ID, buildNotification());
            addDot();
            Log.i(TAG, "FloatingDotService started screen=" + screenW + "x" + screenH + " dotSize=" + dotSize);
        } catch (Exception e) {
            Log.e(TAG, "FloatingDotService onCreate failed: " + e);
            stopSelf();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        dead = true;
        AgentEngine.cancel("小白点服务被关闭");
        if (snapAnim != null) snapAnim.cancel();
        removeViewQuietly(panelView);
        removeViewQuietly(contactsView);
        removeViewQuietly(confirmView);
        removeViewQuietly(dotView);
        if (INSTANCE == this) INSTANCE = null;
        stopForeground(true);
        Log.i(TAG, "FloatingDotService destroyed");
        super.onDestroy();
    }

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "帮我点手机常驻",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("让小白点一直可用");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID);
        b.setSmallIcon(R.drawable.ic_notification);
        b.setContentTitle("帮我点手机");
        b.setContentText("小白点在你身边，点一下就能用");
        b.setOngoing(true);
        b.setCategory(Notification.CATEGORY_SERVICE);
        Intent i = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.setContentIntent(pi);
        return b.build();
    }

    private int clampX(int x) { return Math.max(0, Math.min(x, Math.max(0, screenW - dotSize))); }
    private int clampY(int y) { return Math.max(0, Math.min(y, Math.max(0, screenH - dotSize))); }

    // ---------------------------------------------------------------- dot

    private void addDot() {
        int savedX = Prefs.getDotX(this);
        int savedY = Prefs.getDotY(this);
        dotLp = new WindowManager.LayoutParams(dotSize, dotSize,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        dotLp.gravity = Gravity.TOP | Gravity.START;
        dotLp.x = savedX < 0 ? screenW - dotSize : clampX(savedX);
        dotLp.y = savedY < 0 ? Math.round(screenH * 0.62f) : clampY(savedY);
        dotView = new DotView(this);
        dotView.setOnTouchListener(new DotTouch());
        wm.addView(dotView, dotLp);
    }

    private class DotView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint eye = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconText = new Paint(Paint.ANTI_ALIAS_FLAG);

        DotView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            bg.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Ui.dp(c, 1.2f));
            ring.setColor(0x33000000);
            eye.setStyle(Paint.Style.FILL);
            eye.setColor(0xFF263238);
            shine.setStyle(Paint.Style.FILL);
            shine.setColor(0xCCFFFFFF);
            iconText.setColor(Color.WHITE);
            iconText.setTypeface(Typeface.DEFAULT_BOLD);
            iconText.setTextAlign(Paint.Align.CENTER);
            setContentDescription("帮我点手机");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Ui.dp(getContext(), 30);
            boolean running = AgentEngine.isRunning();
            boolean failed = !running && failedState;
            if (running || failed) {
                bg.setColor(running ? (isPressed() ? 0xFFFF8A80 : 0xFFE53935)
                        : (isPressed() ? 0xFFFF8A80 : 0xFFD32F2F));
                bg.setShadowLayer(Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 2), 0x66000000);
                canvas.drawCircle(cx, cy, r, bg);
                iconText.setTextSize(Ui.dp(getContext(), running ? 26 : 30));
                String mark = running ? "停" : "!";
                Paint.FontMetrics fm = iconText.getFontMetrics();
                float baseline = cy - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(mark, cx, baseline, iconText);
                return;
            }
            bg.setColor(isPressed() ? 0xFFE3F2FD : 0xF5FFFFFF);
            bg.setShadowLayer(Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 2), 0x66000000);
            canvas.drawCircle(cx, cy, r, bg);
            canvas.drawCircle(cx, cy, r, ring);
            float ex = Ui.dp(getContext(), 9), ey = Ui.dp(getContext(), 2.5f), er = Ui.dp(getContext(), 3.6f);
            canvas.drawCircle(cx - ex, cy - ey, er, eye);
            canvas.drawCircle(cx + ex, cy - ey, er, eye);
            canvas.drawCircle(cx - ex - er * 0.32f, cy - ey - er * 0.32f, er * 0.32f, shine);
            canvas.drawCircle(cx + ex - er * 0.32f, cy - ey - er * 0.32f, er * 0.32f, shine);
            Paint mouth = new Paint(Paint.ANTI_ALIAS_FLAG);
            mouth.setStyle(Paint.Style.STROKE);
            mouth.setStrokeCap(Paint.Cap.ROUND);
            mouth.setStrokeWidth(Ui.dp(getContext(), 2.2f));
            mouth.setColor(0xFF263238);
            RectF rf = new RectF(cx - Ui.dp(getContext(), 7), cy + Ui.dp(getContext(), 4),
                    cx + Ui.dp(getContext(), 7), cy + Ui.dp(getContext(), 14));
            canvas.drawArc(rf, 25, 130, false, mouth);
        }
    }

    private class DotTouch implements View.OnTouchListener {
        float downRawX, downRawY;
        int startX, startY;
        boolean moved;
        final int slop = ViewConfiguration.get(FloatingDotService.this).getScaledTouchSlop() * 2;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = dotLp.x;
                    startY = dotLp.y;
                    moved = false;
                    v.setPressed(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!moved && Math.hypot(dx, dy) > slop) moved = true;
                    if (moved) {
                        dotLp.x = clampX(Math.round(startX + dx));
                        dotLp.y = clampY(Math.round(startY + dy));
                        safeUpdate(dotView, dotLp);
                        v.setPressed(false);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    if (moved) snapToEdge();
                    else if (AgentEngine.isRunning()) {
                        AgentEngine.cancel("用户点了小白点上的停");
                        TtsSpeaker.get(FloatingDotService.this).speak("好的，马上停。");
                        Toast.makeText(FloatingDotService.this, "正在停下…", Toast.LENGTH_SHORT).show();
                    } else {
                        togglePanel();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (moved) snapToEdge();
                    return true;
            }
            return false;
        }
    }

    private void snapToEdge() {
        final int targetX = (dotLp.x + dotSize / 2f < screenW / 2f) ? 0 : Math.max(0, screenW - dotSize);
        if (snapAnim != null) snapAnim.cancel();
        snapAnim = ValueAnimator.ofInt(dotLp.x, targetX);
        snapAnim.setDuration(160);
        snapAnim.addUpdateListener(a -> {
            if (dead || dotView == null) return;
            dotLp.x = (Integer) a.getAnimatedValue();
            safeUpdate(dotView, dotLp);
        });
        snapAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (dead) return;
                dotLp.x = targetX;
                Prefs.setDotPos(FloatingDotService.this, dotLp.x, dotLp.y);
                Log.i(TAG, "Dot snapped x=" + dotLp.x + " y=" + dotLp.y);
            }
        });
        snapAnim.start();
    }

    private void safeUpdate(View v, WindowManager.LayoutParams lp) {
        if (v == null || wm == null) return;
        try { wm.updateViewLayout(v, lp); } catch (Exception ignored) {}
    }

    // ---------------------------------------------------------------- panels

    private void togglePanel() {
        if (AgentEngine.isRunning()) {
            AgentEngine.cancel("用户点了小白点上的停");
            return;
        }
        if (panelView != null || contactsView != null || confirmView != null) {
            closePanels();
        } else {
            showPanel();
        }
    }

    private void closePanels() {
        removeViewQuietly(panelView);
        removeViewQuietly(contactsView);
        removeViewQuietly(confirmView);
        panelView = null;
        contactsView = null;
        confirmView = null;
        TtsSpeaker.get(this).stop();
    }

    private void removeViewQuietly(View v) {
        if (v == null || wm == null) return;
        try { wm.removeView(v); } catch (Exception ignored) {}
    }

    private WindowManager.LayoutParams cardLp(int w, int h, int y) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Math.max(0, (screenW - w) / 2);
        lp.y = Math.max(0, Math.min(y, Math.max(0, screenH - h)));
        return lp;
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = Ui.gradient(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFFFFF, 0xFFF7FAFD}, Ui.dp(this, 32), Ui.dp(this, 1), 0xFFE6EDF5);
        card.setBackground(bg);
        card.setElevation(Ui.dp(this, 16));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 18));
        return card;
    }

    private void showPanel() {
        closePanels();
        int cardW = Ui.dp(this, 320);
        LinearLayout card = makeCard();
        TextView title = Ui.center(Ui.text(this, "今天想做什么？", 23, Ui.INK, true));
        card.addView(title, Ui.matchWrap());
        TextView sub = Ui.center(Ui.text(this, "点一下大图标，我来帮你", 14, Ui.GRAY, false));
        card.addView(sub, Ui.margins(this, Ui.matchWrap(), 0, 3, 0, 12));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.addView(optionView(R.drawable.ic_action_taxi, "打车",
                0xFFFFFBF4, 0xFFFFECD6, 0xFFFFDDBA, 0xFFFFC266, 0xFFFF8A3D, this::handleTaxi), optionParams(5, 5));
        row.addView(optionView(R.drawable.ic_action_video, "视频",
                0xFFF3FDF9, 0xFFDDF6EC, 0xFFBFEADB, 0xFF3DD9B0, 0xFF0D9488, this::handleVideo), optionParams(5, 5));
        card.addView(row, Ui.matchWrap());

        WindowManager.LayoutParams lp = cardLp(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(screenH * 0.28f));
        try {
            wm.addView(card, lp);
            panelView = card;
        } catch (Exception e) {
            Log.e(TAG, "showPanel failed: " + e);
            return;
        }
        TtsSpeaker.get(this).speak("今天想做什么？点一下打车，或者视频。");
    }

    private LinearLayout.LayoutParams optionParams(int left, int right) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 150), 1f);
        p.setMargins(Ui.dp(this, left), 0, Ui.dp(this, right), 0);
        return p;
    }

    private View optionView(int iconRes, String label, int bgStart, int bgEnd, int border,
                            int badgeStart, int badgeEnd, Runnable action) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(this, 4), Ui.dp(this, 11), Ui.dp(this, 4), Ui.dp(this, 8));
        box.setBackground(Ui.gradient(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{bgStart, bgEnd}, Ui.dp(this, 24), Ui.dp(this, 1), border));
        box.setElevation(Ui.dp(this, 2));
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(label);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.ovalGradient(new int[]{badgeStart, badgeEnd}));
        badge.setElevation(Ui.dp(this, 5));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46), Gravity.CENTER));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(Ui.dp(this, 80), Ui.dp(this, 80));
        badgeLp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(badge, badgeLp);

        TextView name = Ui.center(Ui.text(this, label, 23, Ui.INK, true));
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameLp.gravity = Gravity.CENTER_HORIZONTAL;
        nameLp.topMargin = Ui.dp(this, 7);
        box.addView(name, nameLp);
        box.setOnClickListener(v -> action.run());
        return box;
    }

    private void handleTaxi() {
        closePanels();
        Log.i(TAG, "Taxi option tapped (prototype: skill not wired yet)");
        Toast.makeText(this, "打车功能正在准备中，这次没有叫车", Toast.LENGTH_LONG).show();
        TtsSpeaker.get(this).speak("打车功能还在准备中，这次没有叫车。");
    }

    private void handleVideo() {
        closePanels();
        showContactsPanel();
    }

    private void showContactsPanel() {
        closePanels();
        List<Contact> contacts = Prefs.getContacts(this);
        int cardW = Ui.dp(this, 326);
        LinearLayout card = makeCard();
        TextView title = Ui.center(Ui.text(this, "打给谁？", 23, Ui.INK, true));
        card.addView(title, Ui.matchWrap());
        if (contacts.isEmpty()) {
            TextView msg = Ui.center(Ui.text(this, "还没有常用联系人。\n请让家人在“帮我点手机”里添加。",
                    17, Ui.GRAY, false));
            msg.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 16));
            card.addView(msg, Ui.matchWrap());
            Button ok = bigButton("知道了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_check);
            ok.setOnClickListener(v -> closePanels());
            card.addView(ok, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));
            showCard(card, contactsView, cardW, Math.round(screenH * 0.34f));
            contactsView = card;
            TtsSpeaker.get(this).speak("还没有常用联系人，先让家人帮你添加一下。");
            return;
        }
        int shown = Math.min(contacts.size(), 8);
        for (int i = 0; i < shown; i++) {
            final Contact c = contacts.get(i);
            View row = contactRow(c);
            row.setOnClickListener(v -> showConfirm(c));
            card.addView(row, Ui.margins(this, Ui.matchWrap(), 0, i == 0 ? 12 : 6, 0, 0));
        }
        if (contacts.size() > shown) {
            TextView more = Ui.center(Ui.text(this, "只显示前 8 位，其他的请让家人调整顺序", 13, Ui.GRAY, false));
            card.addView(more, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        }
        Button cancel = bigButton("算了，不打了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        cancel.setOnClickListener(v -> closePanels());
        card.addView(cancel, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));
        showCard(card, contactsView, cardW, Math.round(screenH * 0.20f));
        contactsView = card;
        TtsSpeaker.get(this).speak("打给谁？点一下要打的人。");
    }

    private void showCard(LinearLayout card, View unused, int w, int y) {
        WindowManager.LayoutParams lp = cardLp(w, ViewGroup.LayoutParams.WRAP_CONTENT, y);
        try {
            wm.addView(card, lp);
        } catch (Exception e) {
            Log.e(TAG, "showCard failed: " + e);
        }
    }

    private View contactRow(Contact c) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.gradient(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFCFDFF, 0xFFF2F6FA}, Ui.dp(this, 20), Ui.dp(this, 1), 0xFFE4EBF3));
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        row.setMinimumHeight(Ui.dp(this, 70));
        row.setClickable(true);
        row.setContentDescription(displayName(c));

        TextView avatar = Ui.center(Ui.text(this, avatarChar(c.nickname), 24, Color.WHITE, true));
        avatar.setBackground(Ui.ovalGradient(Ui.avatarGradient(c.id + c.nickname)));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        row.addView(avatar, ap);

        TextView name = Ui.text(this, c.nickname == null || c.nickname.isEmpty() ? c.wechatName : c.nickname,
                22, Ui.INK, true);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        np.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
        row.addView(name, np);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(0xFF94A3B8);
        arrow.setContentDescription("打开");
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
        row.addView(arrow, arrowLp);
        return row;
    }

    private String avatarChar(String s) {
        if (s == null || s.trim().isEmpty()) return "?";
        return new String(Character.toChars(s.trim().codePointAt(0)));
    }

    private void showConfirm(Contact c) {
        closePanels();
        int cardW = Ui.dp(this, 326);
        LinearLayout card = makeCard();

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.ovalGradient(new int[]{0xFF3DD9B0, 0xFF0D9488}));
        badge.setElevation(Ui.dp(this, 5));
        ImageView badgeIcon = new ImageView(this);
        badgeIcon.setImageResource(R.drawable.ic_action_video);
        badgeIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(badgeIcon, new FrameLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36), Gravity.CENTER));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        badgeLp.gravity = Gravity.CENTER_HORIZONTAL;
        badgeLp.bottomMargin = Ui.dp(this, 8);
        card.addView(badge, badgeLp);

        TextView title = Ui.center(Ui.text(this, "给" + c.nickname + "打微信视频，\n对吗？", 24, Ui.INK, true));
        title.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        card.addView(title, Ui.matchWrap());

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button yes = bigButton("打视频", 0xFF0F9D8A, Color.WHITE, R.drawable.ic_action_video);
        Button no = bigButton("算了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        yp.setMargins(0, Ui.dp(this, 16), Ui.dp(this, 6), 0);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        np.setMargins(Ui.dp(this, 6), Ui.dp(this, 16), 0, 0);
        row.addView(no, np);
        row.addView(yes, yp);
        card.addView(row, Ui.matchWrap());
        // Bigger 24sp labels on the two key buttons.
        yes.setTextSize(24);
        no.setTextSize(24);

        yes.setOnClickListener(v -> {
            closePanels();
            startVideoRequest(c);
        });
        no.setOnClickListener(v -> {
            closePanels();
            TtsSpeaker.get(this).speak("好的，不打了。");
        });
        WindowManager.LayoutParams lp = cardLp(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(screenH * 0.29f));
        try {
            wm.addView(card, lp);
            confirmView = card;
        } catch (Exception e) {
            Log.e(TAG, "showConfirm failed: " + e);
            return;
        }
        TtsSpeaker.get(this).speak("给" + c.nickname + "打微信视频，对吗？对的话，点绿色的打视频。");
    }

    private Button bigButton(String label, int bg, int fg, int iconRes) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(21);
        b.setTextColor(fg);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.round(bg, Ui.dp(this, 20)));
        b.setMinHeight(Ui.dp(this, 74));
        b.setMinimumHeight(Ui.dp(this, 74));
        b.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        b.setStateListAnimator(null);
        Ui.setButtonIcon(b, iconRes, fg, 22);
        return b;
    }

    /**
     * The user confirmed a contact. Run the guarded WeChat skill in the background. The final tap
     * on "视频通话" only happens when the on-device dial gate is open (off by default in this
     * prototype), otherwise the run stops at that button as a dry run and says so.
     */
    private void startVideoRequest(Contact c) {
        if (AgentEngine.isRunning()) {
            Toast.makeText(this, "正在办另一件事，请稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        final boolean allowDial = Prefs.isDialGateOpen(this);
        Log.i(TAG, "Video request confirmed for contact id=" + c.id + " allowDial=" + allowDial);
        failedState = false;
        Toast.makeText(this, "正在找「" + displayName(c) + "」…", Toast.LENGTH_SHORT).show();
        TtsSpeaker.get(this).speak("好的，正在给" + displayName(c) + "打视频，请稍等。");
        final Contact target = c;
        new Thread(() -> {
            AgentEngine.Result r = AgentEngine.execute(getApplicationContext(), target, allowDial,
                    result -> handler.post(() -> onAgentFinished(result)));
        }, "agent-run").start();
    }

    private String displayName(Contact c) {
        return c.nickname == null || c.nickname.trim().isEmpty() ? c.wechatName : c.nickname;
    }

    private void onAgentFinished(AgentEngine.Result r) {
        if (dead) return;
        Log.i(TAG, "Video run finished status=" + r.status + " message=" + r.message
                + " error=" + r.error + " actions=" + r.actions);
        boolean failed = AgentEngine.STATUS_FAILED.equals(r.status) || AgentEngine.STATUS_ABORTED.equals(r.status);
        failedState = failed;
        if (dotView != null) dotView.invalidate();
        if (failedState) {
            handler.postDelayed(() -> {
                if (dead) return;
                failedState = false;
                if (dotView != null) dotView.invalidate();
            }, 8000);
        }
        String msg = r.message == null || r.message.isEmpty() ? "没办成，请找家人帮帮忙。" : r.message;
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        TtsSpeaker.get(this).speak(msg);
    }

    // ---------------------------------------------------------------- capture hide/restore

    private void doHideForCapture() {
        if (hiddenForCapture) return;
        hiddenForCapture = true;
        setVis(dotView, View.GONE);
        setVis(panelView, View.GONE);
        setVis(contactsView, View.GONE);
        setVis(confirmView, View.GONE);
    }

    private void doRestoreAfterCapture() {
        if (!hiddenForCapture) return;
        hiddenForCapture = false;
        setVis(dotView, View.VISIBLE);
        setVis(panelView, View.VISIBLE);
        setVis(contactsView, View.VISIBLE);
        setVis(confirmView, View.VISIBLE);
    }

    private void setVis(View v, int vis) {
        if (v == null) return;
        try {
            v.setVisibility(vis);
            if (v.getParent() != null) v.requestLayout();
        } catch (Exception ignored) {}
    }
}
