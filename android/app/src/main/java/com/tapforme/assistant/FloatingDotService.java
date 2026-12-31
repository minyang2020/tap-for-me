package com.tapforme.assistant;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The always-present little floating dot. It owns all floating UI (dot, choice panel, contact list,
 * confirm card, voice listening / "didn't catch that" cards), speaking prompts, dragging/snapping
 * to the screen edge and the optional voice input (system SpeechRecognizer -> LLM correction).
 */
public class FloatingDotService extends Service {
    private static final String TAG = "TapForMe";
    private static final String CHANNEL_ID = "mom_helper_fg";
    private static final int NOTIF_ID = 1001;
    private static volatile FloatingDotService INSTANCE;

    private static final int VOICE_IDLE = 0;
    private static final int VOICE_LISTENING = 1;
    private static final int VOICE_PARSING = 2;
    private static final int VOICE_RECOGNIZING = 3;

    /** Longest single hold-to-talk utterance; the mic stops itself after this. */
    private static final long VOICE_HOLD_LIMIT_MS = 60000L;
    /** How long we wait for the recognizer's final text after the finger is lifted. */
    private static final long VOICE_RESULT_TIMEOUT_MS = 9000L;
    /** Releases shorter than this (and with no heard text) count as an accidental tap. */
    private static final long VOICE_MIN_HOLD_MS = 400L;

    private WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private View dotView;
    private WindowManager.LayoutParams dotLp;
    private View panelView;
    private View contactsView;
    private View confirmView;
    private View voiceView;
    /** Non-null while a goal-driven agent's one-shot confirmation card is waiting for an answer. */
    private Runnable pendingConfirmDismiss;
    private boolean hiddenForCapture = false;
    private ValueAnimator snapAnim;
    private int dotSize, screenW, screenH;
    private boolean dead = false;
    private volatile boolean failedState = false;
    private Bitmap dotLogo;
    private Bitmap dotCustomCircle;

    private int voiceState = VOICE_IDLE;
    private SpeechRecognizer recognizer;
    private boolean voiceHeardSomething = false;
    private boolean voiceResultDelivered = false;
    /** Non-null when the engine finished by itself while the finger was still down. */
    private String pendingTranscript = null;
    /** Best live transcript (partial results) or the final text shown while parsing. */
    private String voicePartial = "";
    private long voiceHoldStart = 0L;
    // Views inside the main panel that show the push-to-talk state; null when the panel is closed.
    private TextView voiceStatusView;
    private TextView voicePartialView;
    private Button voiceHoldBtn;

    /** Fires after a very long hold: stop the mic and treat it as if the finger was lifted. */
    private final Runnable voiceHoldLimit = new Runnable() {
        @Override public void run() {
            if (dead || voiceState != VOICE_LISTENING) return;
            Log.i(TAG, "voice: hold limit reached, finishing utterance");
            endVoiceHold(true);
        }
    };

    /** After the finger is lifted, the engine must deliver a final result within this window. */
    private final Runnable voiceResultTimeout = new Runnable() {
        @Override public void run() {
            if (dead || voiceState != VOICE_RECOGNIZING) return;
            Log.i(TAG, "voice: no final result after release, giving up");
            onVoiceFailed("没听清，您再说一次好吗？");
        }
    };

    /** Refreshes the "正在听… 00:03" timer about ten times a second while the finger is down. */
    private final Runnable voiceTick = new Runnable() {
        @Override public void run() {
            if (dead || voiceState != VOICE_LISTENING) return;
            updateVoiceUi();
            handler.postDelayed(this, 100);
        }
    };

    public static boolean isRunning() {
        return INSTANCE != null;
    }

    /** True while the dot is red: an agent task, speech listening or parsing is in progress. */
    public static boolean isBusy() {
        FloatingDotService s = INSTANCE;
        return AgentEngine.isRunning() || PhoneAgentEngine.isRunning()
                || (s != null && s.voiceState != VOICE_IDLE);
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

    /** Called after the dot appearance or size changed: reload the picture, resize and redraw. */
    public static void reloadIcon(Context c) {
        FloatingDotService s = INSTANCE;
        if (s == null) return;
        Context app = c.getApplicationContext();
        s.handler.post(() -> {
            if (s.dead) return;
            s.loadDotBitmaps(app);
            s.applyDotSize(app);
            if (s.dotView != null) s.dotView.invalidate();
        });
    }

    /** Start the dot service and open the big choice panel (used by the home "帮我做" button). */
    public static void showPanelFromHome(Context ctx) {
        Intent i = new Intent(ctx, FloatingDotService.class);
        i.putExtra("show_panel", true);
        try {
            ctx.startForegroundService(i);
        } catch (Exception e) {
            Log.w(TAG, "showPanelFromHome failed: " + e.getClass().getSimpleName());
        }
    }

    /**
     * Open the choice panel, where the big "按住 说话" button lives. Voice is now push-to-talk,
     * so it always starts with a real finger-down on that button (never from a background call).
     */
    public static void listenFromHome(Context ctx) {
        showPanelFromHome(ctx);
    }

    /** Cancel whatever is in progress (agent task or voice input). */
    public static void cancelBusy(Context ctx) {
        FloatingDotService s = INSTANCE;
        if (s != null) {
            s.handler.post(s::cancelEverything);
            return;
        }
        AgentEngine.cancel("用户点了首页的停下");
        PhoneAgentEngine.cancel();
    }

    private void cancelEverything() {
        if (voiceState != VOICE_IDLE) {
            cancelVoice();
            TtsSpeaker.get(this).speak("好的，不听了。");
            return;
        }
        if (AgentEngine.isRunning()) {
            AgentEngine.cancel("用户点了停");
            TtsSpeaker.get(this).speak("好的，马上停。");
            return;
        }
        if (PhoneAgentEngine.isRunning()) {
            PhoneAgentEngine.cancel();
            TtsSpeaker.get(this).speak("好的，马上停。");
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        RunStorage.prune(this);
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
        dotSize = Ui.dp(this, Prefs.getDotSize(this));
        try {
            createChannel();
            startForeground(NOTIF_ID, buildNotification());
            loadDotBitmaps(this);
            addDot();
            Log.i(TAG, "FloatingDotService started screen=" + screenW + "x" + screenH + " dotSize=" + dotSize);
        } catch (Exception e) {
            Log.e(TAG, "FloatingDotService onCreate failed: " + e);
            stopSelf();
        }
    }

    private void loadDotBitmaps(Context c) {
        // Both the brand logo and the family's own picture are clean round discs with no white rim.
        dotLogo = DotIcon.logoCircle(c, 320);
        Bitmap custom = DotIcon.loadCustom(c);
        dotCustomCircle = custom == null ? null : DotIcon.circle(custom, 320);
    }

    /** Re-read the preferred dot size (44–88dp) and resize the floating view in place. */
    private void applyDotSize(Context c) {
        int newSize = Ui.dp(c, Prefs.getDotSize(c));
        if (newSize == dotSize && dotLp != null && dotLp.width == newSize) return;
        boolean wasRight = dotLp == null || (dotLp.x + dotSize / 2f) >= screenW / 2f;
        dotSize = newSize;
        if (dotLp == null || dotView == null) return;
        dotLp.width = dotSize;
        dotLp.height = dotSize;
        dotLp.x = wasRight ? Math.max(0, screenW - dotSize) : 0;
        dotLp.y = clampY(dotLp.y);
        safeUpdate(dotView, dotLp);
        Prefs.setDotPos(this, dotLp.x, dotLp.y);
        Log.i(TAG, "Dot resized to " + dotSize + "px");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            if (intent.getBooleanExtra("show_panel", false)) {
                handler.post(() -> {
                    if (dead) return;
                    if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning() || voiceState != VOICE_IDLE) return;
                    if (dotView == null) return; // permission missing / failed start
                    showPanel();
                });
            } else if (intent.getBooleanExtra("start_voice", false)) {
                handler.post(() -> {
                    if (dead || dotView == null) return;
                    if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning() || voiceState != VOICE_IDLE) return;
                    showPanel();
                });
            }
        }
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
        PhoneAgentEngine.cancel();
        stopRecognizer();
        handler.removeCallbacksAndMessages(null);
        if (snapAnim != null) snapAnim.cancel();
        removeViewQuietly(panelView);
        removeViewQuietly(contactsView);
        removeViewQuietly(confirmView);
        removeViewQuietly(voiceView);
        removeViewQuietly(dotView);
        voiceState = VOICE_IDLE;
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

    /**
     * The dot itself: the round TapForMe logo (or the family's own circular picture) normally; a
     * red disc with "X" while an agent task or voice input is running (tap to stop); a red "!" for
     * 8s after a failure. Long-press hides the dot completely.
     */
    private class DotView extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint iconText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);

        DotView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            bg.setStyle(Paint.Style.FILL);
            iconText.setColor(Color.WHITE);
            iconText.setTypeface(Typeface.DEFAULT_BOLD);
            iconText.setTextAlign(Paint.Align.CENTER);
            shadow.setColor(0x55000000);
            setContentDescription("帮我点手机");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            boolean running = AgentEngine.isRunning() || PhoneAgentEngine.isRunning() || voiceState != VOICE_IDLE;
            boolean failed = !running && failedState;
            if (running || failed) {
                float r = Math.max(Ui.dp(getContext(), 16), getWidth() / 2f - Ui.dp(getContext(), 1));
                bg.setColor(running ? (isPressed() ? 0xFFFF8A80 : 0xFFE53935)
                        : (isPressed() ? 0xFFFF8A80 : 0xFFD32F2F));
                bg.setShadowLayer(Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 2), 0x66000000);
                canvas.drawCircle(cx, cy, r, bg);
                iconText.setTextSize(getWidth() * (running ? 0.44f : 0.5f));
                String mark = running ? "X" : "!";
                Paint.FontMetrics fm = iconText.getFontMetrics();
                float baseline = cy - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(mark, cx, baseline, iconText);
                return;
            }
            if (dotCustomCircle != null) {
                float s = getWidth() * (isPressed() ? 0.92f : 0.98f);
                float l = cx - s / 2f, t = cy - s / 2f;
                shadow.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy + Ui.dp(getContext(), 1), s / 2f, shadow);
                canvas.drawBitmap(dotCustomCircle, null, new android.graphics.RectF(l, t, l + s, t + s), bmp);
            } else if (dotLogo != null) {
                float s = getWidth() * 0.98f * (isPressed() ? 0.94f : 1f);
                float l = cx - s / 2f, t = cy - s / 2f;
                shadow.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy + Ui.dp(getContext(), 1), s / 2f, shadow);
                canvas.drawBitmap(dotLogo, null, new android.graphics.RectF(l, t, l + s, t + s), bmp);
            }
        }
    }

    private class DotTouch implements View.OnTouchListener {
        final long LONG_PRESS_MS = 550;
        float downRawX, downRawY;
        int startX, startY;
        boolean moved;
        boolean longPressed;
        final int slop = ViewConfiguration.get(FloatingDotService.this).getScaledTouchSlop() * 2;
        final Runnable longPress = new Runnable() {
            @Override public void run() {
                if (moved || longPressed || dead) return;
                if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning() || voiceState != VOICE_IDLE) return; // busy: a tap stops, don't close
                longPressed = true;
                if (dotView != null) {
                    dotView.setPressed(false);
                    dotView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                }
                closeDot();
            }
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = dotLp.x;
                    startY = dotLp.y;
                    moved = false;
                    longPressed = false;
                    v.setPressed(true);
                    handler.postDelayed(longPress, LONG_PRESS_MS);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!moved && Math.hypot(dx, dy) > slop) {
                        moved = true;
                        handler.removeCallbacks(longPress);
                    }
                    if (moved) {
                        dotLp.x = clampX(Math.round(startX + dx));
                        dotLp.y = clampY(Math.round(startY + dy));
                        safeUpdate(dotView, dotLp);
                        v.setPressed(false);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    handler.removeCallbacks(longPress);
                    v.setPressed(false);
                    if (longPressed) return true;
                    if (moved) snapToEdge();
                    else if (PhoneAgentEngine.isRunning()) {
                        PhoneAgentEngine.cancel();
                        TtsSpeaker.get(FloatingDotService.this).speak("好的，马上停。");
                        Toast.makeText(FloatingDotService.this, "正在停下…", Toast.LENGTH_SHORT).show();
                    } else if (AgentEngine.isRunning()) {
                        AgentEngine.cancel("用户点了小白点上的停");
                        TtsSpeaker.get(FloatingDotService.this).speak("好的，马上停。");
                        Toast.makeText(FloatingDotService.this, "正在停下…", Toast.LENGTH_SHORT).show();
                    } else if (voiceState != VOICE_IDLE) {
                        cancelVoice();
                        TtsSpeaker.get(FloatingDotService.this).speak("好的，不听了。");
                    } else {
                        togglePanel();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(longPress);
                    v.setPressed(false);
                    if (moved) snapToEdge();
                    return true;
            }
            return false;
        }
    }

    /** Long-press on the dot: say goodbye and take the floating dot off the screen. */
    private void closeDot() {
        Log.i(TAG, "Dot long-pressed: closing floating dot");
        Toast.makeText(getApplicationContext(), "小白点已关闭，想再用时打开「帮我点手机」", Toast.LENGTH_LONG).show();
        TtsSpeaker.get(this).speak("好的，小白点收起来了。");
        handler.postDelayed(() -> {
            try { stopSelf(); } catch (Exception ignored) {}
        }, 450);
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
        if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning() || voiceState != VOICE_IDLE) {
            cancelEverything();
            return;
        }
        if (panelView != null || contactsView != null || confirmView != null || voiceView != null) {
            closePanels();
        } else {
            showPanel();
        }
    }

    private void closePanels() {
        Runnable dismiss = pendingConfirmDismiss;
        pendingConfirmDismiss = null;
        if (dismiss != null) {
            try { dismiss.run(); } catch (Exception ignored) {}
        }
        removeViewQuietly(panelView);
        removeViewQuietly(contactsView);
        removeViewQuietly(confirmView);
        removeViewQuietly(voiceView);
        panelView = null;
        contactsView = null;
        confirmView = null;
        voiceView = null;
        voiceStatusView = null;
        voicePartialView = null;
        voiceHoldBtn = null;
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
        int cardW = Ui.dp(this, 330);
        LinearLayout card = makeCard();
        card.addView(panelHeader(this::closePanels), Ui.matchWrap());
        TextView title = Ui.text(this, "今天想做什么？", 23, Ui.INK, true);
        card.addView(title, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        TextView sub = Ui.text(this, "点大按钮选一个，或者按住下面说话", 13.5f, Ui.MUTED, false);
        card.addView(sub, Ui.margins(this, Ui.matchWrap(), 0, 3, 0, 12));

        card.addView(actionTile(R.drawable.ic_action_video, "打视频", "看看家人，说说话",
                new int[]{0xFFF1FDF9, 0xFFDDF7EE}, 0xFFBDEBDC, new int[]{0xFF3DD9B0, 0xFF0D9488},
                0xFF4E8C80, this::handleVideo), Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 8));
        card.addView(actionTile(R.drawable.ic_action_voice, "打语音", "像打电话一样聊聊",
                new int[]{0xFFF2F6FF, 0xFFE4EDFF}, 0xFFC9DBFF, new int[]{0xFF7C9CFF, 0xFF3F6BE0},
                0xFF4B6BA8, this::handleVoice), Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 8));
        card.addView(actionTile(R.drawable.ic_action_taxi, "打车", "还在准备中，先不叫车",
                new int[]{0xFFFFFBF4, 0xFFFFEFD9}, 0xFFFFE0BC, new int[]{0xFFFFC266, 0xFFFF8A3D},
                0xFFB0763A, this::handleTaxi), Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));

        voiceStatusView = Ui.center(Ui.text(this, "按住不放，说完再松开", 12.5f, Ui.MUTED, false));
        card.addView(voiceStatusView, Ui.margins(this, Ui.matchWrap(), 0, 14, 0, 6));
        voicePartialView = Ui.center(Ui.text(this, "", 16f, Ui.INK, true));
        voicePartialView.setVisibility(View.GONE);
        card.addView(voicePartialView, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 6));

        Button voice = voiceButton("按住 说话");
        voiceHoldBtn = voice;
        // WeChat-style push-to-talk: press and hold to talk, lift the finger to finish.
        voice.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    beginVoiceHold();
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    endVoiceHold(false);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (voiceState == VOICE_LISTENING || voiceState == VOICE_RECOGNIZING) {
                        cancelVoice();
                        TtsSpeaker.get(this).speak("好的，不听了。");
                    }
                    return true;
            }
            return false;
        });
        card.addView(voice, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));
        card.addView(trustFoot("只做你确认的事，不会乱点东西"), Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));

        WindowManager.LayoutParams lp = cardLp(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(screenH * 0.18f));
        try {
            wm.addView(card, lp);
            panelView = card;
        } catch (Exception e) {
            Log.e(TAG, "showPanel failed: " + e);
            return;
        }
        TtsSpeaker.get(this).speak("今天想做什么？可以打视频、打语音，或者按住下面的话筒说话，说完再松开。");
    }

    // ---- v0.4 floating panel design helpers ------------------------------------------------

    /** Small brand row with the round logo on the left and a soft round close button on the right. */
    private LinearLayout panelHeader(Runnable onClose) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(this);
        if (dotLogo != null) mark.setImageBitmap(dotLogo);
        else mark.setImageResource(R.drawable.ic_notification);
        row.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
        TextView brand = Ui.text(this, "帮我点手机", 13, 0xFF7B8D9F, true);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(Ui.dp(this, 7), 0, 0, 0);
        row.addView(brand, bp);
        View spacer = new View(this);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        FrameLayout close = new FrameLayout(this);
        close.setBackground(Ui.ovalGradient(new int[]{0xFFF1F5F9, 0xFFE8EEF5}));
        close.setClickable(true);
        close.setFocusable(true);
        close.setContentDescription("关闭");
        ImageView x = new ImageView(this);
        x.setImageResource(R.drawable.ic_close);
        x.setColorFilter(0xFF64748B);
        x.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        close.addView(x, new FrameLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15), Gravity.CENTER));
        close.setOnClickListener(v -> onClose.run());
        row.addView(close, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        return row;
    }

    /** One big horizontal choice tile: round icon badge + label + one-line hint + chevron. */
    private View actionTile(int iconRes, String label, String hint, int[] bg, int border, int[] badgeColors,
                            int hintColor, Runnable action) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        box.setBackground(Ui.gradient(GradientDrawable.Orientation.TL_BR, bg, Ui.dp(this, 22), Ui.dp(this, 1), border));
        box.setElevation(Ui.dp(this, 1));
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(label);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.ovalGradient(badgeColors));
        badge.setElevation(Ui.dp(this, 3));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30), Gravity.CENTER));
        box.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, label, 21, Ui.INK, true));
        texts.addView(Ui.text(this, hint, 12.5f, hintColor, false),
                Ui.margins(this, Ui.matchWrap(), 0, 1, 0, 0));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        box.addView(texts, tp);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setColorFilter(hintColor);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        box.setOnClickListener(v -> action.run());
        return box;
    }

    /** Teal gradient push-to-talk button used on the main panel (touch is handled by showPanel). */
    private Button voiceButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(19);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1BB9A0, 0xFF0B8B7C});
        g.setCornerRadius(Ui.dp(this, 20));
        b.setBackground(g);
        b.setElevation(Ui.dp(this, 3));
        b.setStateListAnimator(null);
        b.setMinHeight(Ui.dp(this, 58));
        b.setMinimumHeight(Ui.dp(this, 58));
        Ui.setButtonIcon(b, R.drawable.ic_mic, Color.WHITE, 21);
        b.setContentDescription("按住说话");
        return b;
    }

    /** Tiny centered reassurance line at the bottom of the panel. */
    private LinearLayout trustFoot(String s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        ImageView sh = new ImageView(this);
        sh.setImageResource(R.drawable.ic_shield);
        sh.setColorFilter(0xFF7B8D9F);
        sh.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(sh, new LinearLayout.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 14)));
        TextView t = Ui.text(this, s, 11.5f, 0xFF8A9BAD, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(this, 5), 0, 0, 0);
        row.addView(t, lp);
        return row;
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
        RunLog.info(this, "点了「打车」：打车还没接入，这次没有叫车");
        Toast.makeText(this, "打车功能正在准备中，这次没有叫车", Toast.LENGTH_LONG).show();
        TtsSpeaker.get(this).speak("打车功能还在准备中，这次没有叫车。");
    }

    private void handleVideo() {
        closePanels();
        showContactsPanel(PolicyEngine.MODE_VIDEO);
    }

    private void handleVoice() {
        closePanels();
        showContactsPanel(PolicyEngine.MODE_VOICE);
    }

    private void showContactsPanel(String mode) {
        closePanels();
        final boolean voice = PolicyEngine.MODE_VOICE.equals(mode);
        List<Contact> contacts = Prefs.getContacts(this);
        int cardW = Ui.dp(this, 330);
        LinearLayout card = makeCard();
        card.addView(panelHeader(this::closePanels), Ui.matchWrap());
        TextView title = Ui.text(this, voice ? "打语音给谁？" : "打视频给谁？", 23, Ui.INK, true);
        card.addView(title, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        TextView sub = Ui.text(this, "点一下名字，就能打给 TA", 13.5f, Ui.MUTED, false);
        card.addView(sub, Ui.margins(this, Ui.matchWrap(), 0, 3, 0, 10));
        if (contacts.isEmpty()) {
            TextView msg = Ui.center(Ui.text(this, "还没有常用联系人。\n请让家人在“帮我点手机”里添加。",
                    17, Ui.GRAY, false));
            msg.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 16));
            card.addView(msg, Ui.matchWrap());
            Button ok = bigButton("知道了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_check);
            ok.setOnClickListener(v -> closePanels());
            ok.setTextSize(19);
            card.addView(ok, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));
            showCard(card, cardW, Math.round(screenH * 0.28f));
            contactsView = card;
            TtsSpeaker.get(this).speak("还没有常用联系人，先让家人帮你添加一下。");
            return;
        }
        int shown = Math.min(contacts.size(), 8);
        for (int i = 0; i < shown; i++) {
            final Contact c = contacts.get(i);
            View row = contactRow(c);
            row.setOnClickListener(v -> showConfirm(c, mode));
            card.addView(row, Ui.margins(this, Ui.matchWrap(), 0, i == 0 ? 0 : 7, 0, 0));
        }
        if (contacts.size() > shown) {
            TextView more = Ui.center(Ui.text(this, "只显示前 8 位，其他的请让家人调整顺序", 13, Ui.GRAY, false));
            card.addView(more, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        }
        Button cancel = bigButton("算了，不打了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        cancel.setTextSize(19);
        cancel.setOnClickListener(v -> closePanels());
        card.addView(cancel, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));
        showCard(card, cardW, Math.round(screenH * 0.14f));
        contactsView = card;
        TtsSpeaker.get(this).speak(voice ? "想给谁打语音？点一下名字。" : "想给谁打视频？点一下名字。");
    }

    private void showCard(LinearLayout card, int w, int y) {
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

        TextView name = Ui.text(this, displayName(c), 22, Ui.INK, true);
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

    private void showConfirm(Contact c, String mode) {
        closePanels();
        final boolean voice = PolicyEngine.MODE_VOICE.equals(mode);
        int cardW = Ui.dp(this, 330);
        LinearLayout card = makeCard();

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.ovalGradient(voice ? new int[]{0xFF7C9CFF, 0xFF3F6BE0}
                : new int[]{0xFF3DD9B0, 0xFF0D9488}));
        badge.setElevation(Ui.dp(this, 5));
        ImageView badgeIcon = new ImageView(this);
        badgeIcon.setImageResource(voice ? R.drawable.ic_action_voice : R.drawable.ic_action_video);
        badgeIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(badgeIcon, new FrameLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36), Gravity.CENTER));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        badgeLp.gravity = Gravity.CENTER_HORIZONTAL;
        badgeLp.bottomMargin = Ui.dp(this, 8);
        card.addView(badge, badgeLp);

        TextView kicker = Ui.center(Ui.text(this, voice ? "语音通话" : "视频通话", 12.5f, Ui.MUTED, true));
        card.addView(kicker, Ui.matchWrap());

        TextView title = Ui.center(Ui.text(this, "给" + displayName(c) + (voice ? "打微信语音，" : "打微信视频，")
                + "\n对吗？", 24, Ui.INK, true));
        title.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        card.addView(title, Ui.margins(this, Ui.matchWrap(), 0, 2, 0, 0));
        TextView note = Ui.center(Ui.text(this, voice ? "会用微信打语音电话给 TA" : "会用微信打视频电话给 TA",
                13, Ui.MUTED, false));
        card.addView(note, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 0));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button yes = callButton(voice ? "打语音" : "打视频",
                voice ? new int[]{0xFF6E90FF, 0xFF3F6BE0} : new int[]{0xFF1BB9A0, 0xFF0B8B7C},
                voice ? R.drawable.ic_action_voice : R.drawable.ic_action_video);
        Button no = bigButton("算了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        yp.setMargins(0, Ui.dp(this, 18), Ui.dp(this, 6), 0);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        np.setMargins(Ui.dp(this, 6), Ui.dp(this, 18), 0, 0);
        row.addView(no, np);
        row.addView(yes, yp);
        card.addView(row, Ui.matchWrap());
        // Bigger 24sp labels on the two key buttons.
        yes.setTextSize(24);
        no.setTextSize(24);

        yes.setOnClickListener(v -> {
            closePanels();
            startCallRequest(c, mode);
        });
        no.setOnClickListener(v -> {
            closePanels();
            TtsSpeaker.get(this).speak("好的，不打了。");
        });
        WindowManager.LayoutParams lp = cardLp(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(screenH * 0.24f));
        try {
            wm.addView(card, lp);
            confirmView = card;
        } catch (Exception e) {
            Log.e(TAG, "showConfirm failed: " + e);
            return;
        }
        TtsSpeaker.get(this).speak("给" + displayName(c) + (voice
                ? "打微信语音，对吗？对的话，点蓝色的打语音。" : "打微信视频，对吗？对的话，点绿色的打视频。"));
    }

    /**
     * Blocking one-shot confirmation for the goal-driven agent's tap_confirmed tool.
     * Must be called from a background thread. Returns 1 = user confirmed, 0 = declined or
     * dismissed, -1 = floating UI unavailable, -2 = timed out.
     */
    public static int askAgentConfirmation(String summary, String actionLabel, long timeoutMs) {
        final FloatingDotService s = INSTANCE;
        if (s == null || s.dead) return -1;
        final CountDownLatch latch = new CountDownLatch(1);
        final int[] answer = {0};
        s.handler.post(() -> {
            if (s.dead) { latch.countDown(); return; }
            try {
                s.showAgentConfirm(summary, actionLabel, yes -> {
                    answer[0] = yes ? 1 : 2;
                    latch.countDown();
                });
            } catch (Exception e) {
                Log.e(TAG, "showAgentConfirm failed: " + e);
                latch.countDown();
            }
        });
        try {
            if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                s.handler.post(s::closePanels);
                return -2;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -2;
        }
        return answer[0] == 1 ? 1 : 0;
    }

    /** Close a waiting agent confirmation card (used when the user presses stop). */
    public static void dismissPendingConfirmation() {
        final FloatingDotService s = INSTANCE;
        if (s != null) s.handler.post(() -> {
            if (s.pendingConfirmDismiss != null) s.closePanels();
        });
    }

    /**
     * The agent's generic confirmation card. It is intentionally different from the old call card:
     * the title is the model's plain-language summary of this exact irreversible tap and is shown
     * together with the button label. Any other way of closing the overlays counts as "no".
     */
    private void showAgentConfirm(String summary, String actionLabel, java.util.function.Consumer<Boolean> done) {
        closePanels();
        final int cardW = Ui.dp(this, 330);
        final LinearLayout card = makeCard();
        final boolean[] answered = {false};

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.ovalGradient(new int[]{0xFFFFB067, 0xFFFF7A2E}));
        badge.setElevation(Ui.dp(this, 5));
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.ic_shield);
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(ic, new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34), Gravity.CENTER));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        badgeLp.gravity = Gravity.CENTER_HORIZONTAL;
        badgeLp.bottomMargin = Ui.dp(this, 8);
        card.addView(badge, badgeLp);

        card.addView(Ui.center(Ui.text(this, "需要你确认", 12.5f, Ui.MUTED, true)), Ui.matchWrap());
        TextView title = Ui.center(Ui.text(this, summary == null ? "" : summary.trim(), 21, Ui.INK, true));
        title.setLineSpacing(Ui.dp(this, 3), 1f);
        title.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 2));
        card.addView(title, Ui.matchWrap());
        String act = actionLabel == null ? "" : actionLabel.trim();
        if (act.length() > 36) act = act.substring(0, 36) + "…";
        if (!act.isEmpty()) {
            card.addView(Ui.center(Ui.text(this, "要点的按钮：" + act, 13.5f, Ui.MUTED, false)),
                    Ui.margins(this, Ui.matchWrap(), 0, 5, 0, 0));
        }

        Runnable dismiss = () -> {
            if (answered[0]) return;
            answered[0] = true;
            pendingConfirmDismiss = null;
            done.accept(false);
        };
        pendingConfirmDismiss = dismiss;

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button no = bigButton("算了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        Button yes = callButton("确认", new int[]{0xFF1BB9A0, 0xFF0B8B7C}, R.drawable.ic_check);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        np.setMargins(0, Ui.dp(this, 18), Ui.dp(this, 6), 0);
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(0, Ui.dp(this, 78), 1f);
        yp.setMargins(Ui.dp(this, 6), Ui.dp(this, 18), 0, 0);
        row.addView(no, np);
        row.addView(yes, yp);
        card.addView(row, Ui.matchWrap());
        no.setTextSize(24);
        yes.setTextSize(24);

        yes.setOnClickListener(v -> {
            if (answered[0]) return;
            answered[0] = true;
            pendingConfirmDismiss = null;
            closePanels();
            done.accept(true);
        });
        no.setOnClickListener(v -> {
            if (answered[0]) return;
            answered[0] = true;
            pendingConfirmDismiss = null;
            closePanels();
            TtsSpeaker.get(this).speak("好的，不做了。");
            done.accept(false);
        });

        WindowManager.LayoutParams lp = cardLp(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(screenH * 0.20f));
        try {
            wm.addView(card, lp);
            confirmView = card;
        } catch (Exception e) {
            Log.e(TAG, "showAgentConfirm addView failed: " + e);
            pendingConfirmDismiss = null;
            if (!answered[0]) { answered[0] = true; done.accept(false); }
            return;
        }
        TtsSpeaker.get(this).speak("需要你确认：" + (summary == null ? "" : summary)
                + "。确认的话，点绿色按钮；不想做就点算了。");
    }

    /** Big gradient call button on the confirmation card (teal for video, blue for voice). */
    private Button callButton(String label, int[] colors, int iconRes) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(24);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        g.setCornerRadius(Ui.dp(this, 20));
        b.setBackground(g);
        b.setElevation(Ui.dp(this, 3));
        b.setStateListAnimator(null);
        b.setMinHeight(Ui.dp(this, 78));
        b.setMinimumHeight(Ui.dp(this, 78));
        b.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        Ui.setButtonIcon(b, iconRes, Color.WHITE, 24);
        return b;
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

    // ---------------------------------------------------------------- voice input (plan A, push-to-talk)

    /**
     * WeChat-style hold-to-talk. The finger going down on the "按住 说话" button starts the
     * system recognizer; lifting the finger stops it and shows the process (正在识别 → 正在理解)
     * before the confirmation card appears. Nothing is dialled without the confirmation tap.
     */
    private void beginVoiceHold() {
        if (dead) return;
        if (AgentEngine.isRunning() || PhoneAgentEngine.isRunning()) {
            Toast.makeText(this, "正在办另一件事，请稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        if (voiceState != VOICE_IDLE) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "voice: RECORD_AUDIO not granted");
            Toast.makeText(this, "还没有麦克风权限，请让家人在设置里打开", Toast.LENGTH_LONG).show();
            TtsSpeaker.get(this).speak("还没有麦克风权限，请让家人在设置里打开。");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "voice: no recognition service available");
            Toast.makeText(this, "这台手机暂时不能语音识别，请点图标", Toast.LENGTH_LONG).show();
            TtsSpeaker.get(this).speak("这台手机暂时不能语音识别，请点图标。");
            return;
        }
        TtsSpeaker.get(this).stop();
        voiceState = VOICE_LISTENING;
        voiceHeardSomething = false;
        voiceResultDelivered = false;
        pendingTranscript = null;
        voicePartial = "";
        voiceHoldStart = SystemClock.uptimeMillis();
        if (dotView != null) dotView.invalidate();
        updateVoiceUi();
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new VoiceListener());
            Intent ri = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "zh-CN");
            ri.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            ri.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            ri.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            // Push-to-talk: ask the engine not to cut the user off while the finger is still down.
            // Engines that ignore this are still fine: their result waits for the finger to lift.
            ri.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 30000L);
            ri.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 30000L);
            ri.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L);
            recognizer.startListening(ri);
            handler.removeCallbacks(voiceHoldLimit);
            handler.removeCallbacks(voiceTick);
            handler.postDelayed(voiceHoldLimit, VOICE_HOLD_LIMIT_MS);
            handler.post(voiceTick);
            Log.i(TAG, "voice: hold started, recognizer="
                    + (recognizer == null ? "null" : recognizer.getClass().getSimpleName()));
        } catch (Exception e) {
            Log.e(TAG, "voice: beginVoiceHold failed " + e);
            stopRecognizer();
            onVoiceFailed("语音识别没能启动，请再试一次");
        }
    }

    /** The finger was lifted (or the 60s hold limit was reached): finish and wait for the text. */
    private void endVoiceHold(boolean fromLimit) {
        if (voiceState != VOICE_LISTENING) return;
        handler.removeCallbacks(voiceHoldLimit);
        handler.removeCallbacks(voiceTick);
        long held = SystemClock.uptimeMillis() - voiceHoldStart;
        // The engine already returned its final text while the finger was still down.
        if (pendingTranscript != null) {
            String text = pendingTranscript;
            pendingTranscript = null;
            if (text.trim().isEmpty()) {
                onVoiceFailed("没听清，您再说一次好吗？");
            } else {
                startParsing(text);
            }
            return;
        }
        if (!fromLimit && held < VOICE_MIN_HOLD_MS && voicePartial.trim().isEmpty()) {
            Log.i(TAG, "voice: released too early, held=" + held + "ms");
            stopRecognizer();
            onVoiceFailed("说话时间太短，请按住按钮，说完再松开。");
            return;
        }
        voiceState = VOICE_RECOGNIZING;
        if (dotView != null) dotView.invalidate();
        updateVoiceUi();
        if (recognizer == null) {
            onVoiceFailed("没听清，您再说一次好吗？");
            return;
        }
        try {
            recognizer.stopListening();
        } catch (Exception e) {
            Log.w(TAG, "voice: stopListening failed " + e);
        }
        handler.removeCallbacks(voiceResultTimeout);
        handler.postDelayed(voiceResultTimeout, VOICE_RESULT_TIMEOUT_MS);
        Log.i(TAG, "voice: released after " + held + "ms, waiting for final text");
    }

    /** Reflects the push-to-talk state inside the main panel (timer, live words, process stage). */
    private void updateVoiceUi() {
        if (voiceStatusView == null || voicePartialView == null || voiceHoldBtn == null) return;
        if (voiceState == VOICE_LISTENING) {
            long ms = Math.max(0L, SystemClock.uptimeMillis() - voiceHoldStart);
            int sec = (int) (ms / 1000L);
            boolean engineDone = pendingTranscript != null;
            voiceStatusView.setText(engineDone ? "听完了，松开即可"
                    : String.format(Locale.CHINA, "正在听…  %02d:%02d", sec / 60, sec % 60));
            voiceStatusView.setTextColor(0xFF0B7F71);
            voiceStatusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            voiceHoldBtn.setText("松开 结束");
            voiceHoldBtn.setAlpha(1f);
        } else if (voiceState == VOICE_RECOGNIZING) {
            voiceStatusView.setText("正在识别您说的话…");
            voiceStatusView.setTextColor(0xFF0B7F71);
            voiceStatusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            voiceHoldBtn.setText("正在识别…");
            voiceHoldBtn.setAlpha(0.78f);
        } else if (voiceState == VOICE_PARSING) {
            voiceStatusView.setText("正在理解您说的话…");
            voiceStatusView.setTextColor(0xFF0B7F71);
            voiceStatusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            voiceHoldBtn.setText("正在理解…");
            voiceHoldBtn.setAlpha(0.78f);
        } else {
            voiceStatusView.setText("按住不放，说完再松开");
            voiceStatusView.setTextColor(Ui.MUTED);
            voiceStatusView.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            voiceHoldBtn.setText("按住 说话");
            voiceHoldBtn.setAlpha(1f);
            voicePartialView.setVisibility(View.GONE);
            return;
        }
        String p = voicePartial == null ? "" : voicePartial.trim();
        if (voiceState == VOICE_PARSING && !p.isEmpty()) p = "听到了：" + p;
        if (p.isEmpty()) {
            voicePartialView.setVisibility(View.GONE);
        } else {
            voicePartialView.setText(p);
            voicePartialView.setVisibility(View.VISIBLE);
        }
    }

    private void showVoiceMessageCard(String message, boolean retry) {
        closePanels();
        voiceView = null;
        int cardW = Ui.dp(this, 330);
        LinearLayout card = makeCard();
        FrameLayout ring = new FrameLayout(this);
        ring.setBackground(Ui.ovalGradient(new int[]{0xFFFFF1DF, 0xFFFFE5CB}));
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.ovalGradient(new int[]{0xFFFFC266, 0xFFFF8A3D}));
        badge.setElevation(Ui.dp(this, 4));
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.ic_mic);
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.addView(ic, new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34), Gravity.CENTER));
        ring.addView(badge, new FrameLayout.LayoutParams(Ui.dp(this, 68), Ui.dp(this, 68), Gravity.CENTER));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(Ui.dp(this, 92), Ui.dp(this, 92));
        badgeLp.gravity = Gravity.CENTER_HORIZONTAL;
        badgeLp.bottomMargin = Ui.dp(this, 6);
        card.addView(ring, badgeLp);

        TextView title = Ui.center(Ui.text(this, message == null || message.isEmpty() ? "没太听清，您再说一次好吗？" : message, 21, Ui.INK, true));
        card.addView(title, Ui.matchWrap());
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button again = bigButton("再说一次", 0xFF0F9D8A, Color.WHITE, R.drawable.ic_mic);
        Button cancel = bigButton("算了", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        again.setTextSize(21);
        cancel.setTextSize(21);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, Ui.dp(this, 72), 1.25f);
        ap.setMargins(0, Ui.dp(this, 16), Ui.dp(this, 5), 0);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, Ui.dp(this, 72), 1f);
        cp.setMargins(Ui.dp(this, 5), Ui.dp(this, 16), 0, 0);
        row.addView(cancel, cp);
        row.addView(again, ap);
        card.addView(row, Ui.matchWrap());
        again.setOnClickListener(v -> {
            closePanels();
            showPanel();
        });
        cancel.setOnClickListener(v -> {
            closePanels();
            TtsSpeaker.get(this).speak("好的。");
        });
        WindowManager.LayoutParams lp = cardLp(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(screenH * 0.24f));
        try {
            wm.addView(card, lp);
            voiceView = card;
        } catch (Exception e) {
            Log.e(TAG, "showVoiceMessageCard failed: " + e);
        }
        if (message != null && !message.isEmpty()) TtsSpeaker.get(this).speak(message);
    }

    private class VoiceListener implements RecognitionListener {
        @Override public void onReadyForSpeech(Bundle params) { Log.i(TAG, "voice: ready"); }
        @Override public void onBeginningOfSpeech() { voiceHeardSomething = true; Log.i(TAG, "voice: speech began"); }
        @Override public void onRmsChanged(float rmsdB) {}
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onEndOfSpeech() { Log.i(TAG, "voice: end of speech"); }

        @Override
        public void onPartialResults(Bundle partialResults) {
            if (voiceState != VOICE_LISTENING) return;
            String text = firstResult(partialResults);
            if (text.isEmpty()) return;
            voicePartial = text;
            updateVoiceUi();
        }

        @Override
        public void onResults(Bundle results) {
            boolean stillHolding = voiceState == VOICE_LISTENING;
            if (!stillHolding && voiceState != VOICE_RECOGNIZING) return;
            handler.removeCallbacks(voiceHoldLimit);
            handler.removeCallbacks(voiceResultTimeout);
            handler.removeCallbacks(voiceTick);
            String text = firstResult(results);
            Log.i(TAG, "voice: final results text=" + text + " stillHolding=" + stillHolding);
            destroyRecognizerOnly();
            if (text.isEmpty()) {
                pendingTranscript = null;
                RunLog.warn(FloatingDotService.this, "没听清语音，请再说一次");
                onVoiceFailed("没听清，您再说一次好吗？");
                return;
            }
            RunLog.info(FloatingDotService.this, "听到了：" + text);
            voicePartial = text;
            if (stillHolding) {
                // The engine stopped on its own (e.g. the speaker paused). Keep the words and
                // wait for the finger to lift, so the user stays in control of the ending.
                pendingTranscript = text;
                updateVoiceUi();
                return;
            }
            startParsing(text);
        }

        @Override
        public void onError(int error) {
            if (voiceState != VOICE_LISTENING && voiceState != VOICE_RECOGNIZING) return;
            handler.removeCallbacks(voiceHoldLimit);
            handler.removeCallbacks(voiceResultTimeout);
            handler.removeCallbacks(voiceTick);
            Log.i(TAG, "voice: onError " + error + " state=" + voiceState);
            destroyRecognizerOnly();
            pendingTranscript = null;
            String msg;
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                msg = "没听清，您再说一次好吗？";
            } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                msg = "还没有麦克风权限，请让家人在设置里打开";
            } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                    || error == SpeechRecognizer.ERROR_SERVER) {
                msg = "语音识别没连上，请再试一次，或者点图标";
            } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                msg = "语音识别正忙，请稍等一下再说";
            } else {
                msg = "没听清，您再说一次好吗？";
            }
            onVoiceFailed(msg);
        }

        @Override public void onEvent(int eventType, Bundle params) {}
    }

    private static String firstResult(Bundle results) {
        if (results == null) return "";
        ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null || list.isEmpty()) return "";
        String s = list.get(0);
        return s == null ? "" : s.trim();
    }

    private void destroyRecognizerOnly() {
        try {
            if (recognizer != null) { recognizer.destroy(); }
        } catch (Exception ignored) {}
        recognizer = null;
    }

    private void stopRecognizer() {
        try {
            if (recognizer != null) { recognizer.cancel(); recognizer.destroy(); }
        } catch (Exception ignored) {}
        recognizer = null;
    }

    /** Stop listening or abandon parsing and return the dot to its normal logo look. */
    private void cancelVoice() {
        handler.removeCallbacks(voiceHoldLimit);
        handler.removeCallbacks(voiceResultTimeout);
        handler.removeCallbacks(voiceTick);
        stopRecognizer();
        voiceState = VOICE_IDLE;
        pendingTranscript = null;
        voicePartial = "";
        removeViewQuietly(voiceView);
        voiceView = null;
        if (dotView != null) dotView.invalidate();
        updateVoiceUi();
    }

    private void onVoiceFailed(String message) {
        handler.removeCallbacks(voiceHoldLimit);
        handler.removeCallbacks(voiceResultTimeout);
        handler.removeCallbacks(voiceTick);
        stopRecognizer();
        voiceState = VOICE_IDLE;
        pendingTranscript = null;
        voicePartial = "";
        if (dotView != null) dotView.invalidate();
        Log.i(TAG, "voice: failed -> " + message);
        showVoiceMessageCard(message, true);
    }

    private void startParsing(final String transcript) {
        voiceState = VOICE_PARSING;
        pendingTranscript = null;
        voicePartial = transcript;
        if (dotView != null) dotView.invalidate();
        updateVoiceUi();
        final Context app = getApplicationContext();
        final List<Contact> contacts = Prefs.getContacts(this);
        new Thread(() -> {
            VoiceCommandParser.Result r;
            try {
                r = VoiceCommandParser.resolve(app, transcript, contacts);
            } catch (Exception e) {
                Log.e(TAG, "voice: parse crashed " + e);
                r = new VoiceCommandParser.Result();
                r.error = "解析出错";
                r.reply = "没太听清，您再说一次好吗？";
            }
            final VoiceCommandParser.Result result = r;
            handler.post(() -> onVoiceParsed(result));
        }, "voice-parse").start();
    }

    private void onVoiceParsed(VoiceCommandParser.Result r) {
        if (dead) return;
        voiceState = VOICE_IDLE;
        pendingTranscript = null;
        voicePartial = "";
        if (dotView != null) dotView.invalidate();
        Log.i(TAG, "voice: parsed intent=" + r.intent + " contactId=" + r.contactId
                + " conf=" + r.confidence + " error=" + r.error);
        if (!r.ok()) {
            RunLog.warn(this, "没听清语音，请再说一次");
            showVoiceMessageCard("没太听清，您再说一次好吗？", true);
            return;
        }
        if (VoiceCommandParser.INTENT_VIDEO.equals(r.intent) && r.contact != null) {
            RunLog.info(this, "听懂了：" + (r.corrected == null || r.corrected.isEmpty() ? r.reply : r.corrected));
            showConfirm(r.contact, PolicyEngine.MODE_VIDEO);
        } else if (VoiceCommandParser.INTENT_VOICE.equals(r.intent) && r.contact != null) {
            RunLog.info(this, "听懂了：" + (r.corrected == null || r.corrected.isEmpty() ? r.reply : r.corrected));
            showConfirm(r.contact, PolicyEngine.MODE_VOICE);
        } else if (VoiceCommandParser.INTENT_TAXI.equals(r.intent)) {
            RunLog.info(this, "听懂了：想打车（打车还没接入）");
            handleTaxi();
        } else {
            RunLog.info(this, "没听懂这句话，会再问一次");
            showVoiceMessageCard(r.reply, true);
        }
    }

    // ---------------------------------------------------------------- agent

    /**
     * The user confirmed a contact and the call type (video / voice). Run the guarded WeChat
     * skill in the background. The call is placed only when the on-device dial gate is open
     * (default on; the debug probe can still close it to rehearse without dialling).
     */
    private void startCallRequest(Contact c, String mode) {
        if (AgentEngine.isRunning()) {
            Toast.makeText(this, "正在办另一件事，请稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        final boolean voice = PolicyEngine.MODE_VOICE.equals(mode);
        final boolean allowDial = Prefs.isDialGateOpen(this);
        Log.i(TAG, "Call request confirmed for contact id=" + c.id + " mode=" + (voice ? "voice" : "video")
                + " allowDial=" + allowDial);
        RunLog.info(this, "你确认了：给「" + displayName(c) + "」打" + (voice ? "语音" : "视频")
                + (allowDial ? "" : "（演练模式，不会真的拨出）"));
        failedState = false;
        Toast.makeText(this, "正在找「" + displayName(c) + "」…", Toast.LENGTH_SHORT).show();
        TtsSpeaker.get(this).speak("好的，正在给" + displayName(c) + (voice ? "打语音" : "打视频") + "，请稍等。");
        final Contact target = c;
        final String callMode = voice ? PolicyEngine.MODE_VOICE : PolicyEngine.MODE_VIDEO;
        new Thread(() -> {
            AgentEngine.Result r = AgentEngine.execute(getApplicationContext(), target, allowDial, callMode,
                    result -> handler.post(() -> onAgentFinished(result)));
        }, "agent-run").start();
    }

    private String displayName(Contact c) {
        return c.nickname == null || c.nickname.trim().isEmpty() ? c.wechatName : c.nickname;
    }

    private void onAgentFinished(AgentEngine.Result r) {
        if (dead) return;
        Log.i(TAG, "Call run finished mode=" + r.mode + " status=" + r.status + " message=" + r.message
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
        setVis(voiceView, View.GONE);
    }

    private void doRestoreAfterCapture() {
        if (!hiddenForCapture) return;
        hiddenForCapture = false;
        setVis(dotView, View.VISIBLE);
        setVis(panelView, View.VISIBLE);
        setVis(contactsView, View.VISIBLE);
        setVis(confirmView, View.VISIBLE);
        setVis(voiceView, View.VISIBLE);
    }

    private void setVis(View v, int vis) {
        if (v == null) return;
        try {
            v.setVisibility(vis);
            if (v.getParent() != null) v.requestLayout();
        } catch (Exception ignored) {}
    }
}
