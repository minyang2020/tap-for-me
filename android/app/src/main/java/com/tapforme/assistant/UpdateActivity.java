package com.tapforme.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

/**
 * "在线更新": check GitHub Releases, download the newer APK, then hand it to the system installer.
 * Nothing installs silently; the system dialog asks the user to confirm.
 */
public class UpdateActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private LinearLayout contentBox;
    private Button checkBtn;
    private TextView progressText;
    private ProgressBar progressBar;

    private UpdateManager.Info info;
    private boolean checking = false;
    private boolean downloading = false;
    private File downloadedFile = null;
    private String downloadError = null;
    private String verifyError = null;
    private boolean pendingInstall = false;
    private long lastPercent = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 36));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        body.addView(Ui.topBar(this, "在线更新"));

        // ---- current version card
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setBackground(Ui.roundStroke(0xFFFFFFFF, Ui.dp(this, 22), Ui.dp(this, 1), 0xFFE2E8F0));
        brand.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        ImageView logo = new ImageView(this);
        Bitmap lb = DotIcon.logo(this);
        if (lb != null) logo.setImageBitmap(DotIcon.circle(lb, 160));
        brand.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(this, "帮我点手机", 18, Ui.INK, true));
        col.addView(Ui.text(this, "当前版本 v" + UpdateManager.currentVersionName(this), 12.5f, Ui.MUTED, false));
        brand.addView(col, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 12, 0, 0, 0));
        body.addView(brand, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));

        TextView lead = Ui.text(this, "检查 GitHub 上有没有新版本。有新版本时，点一下就能下载安装，不用再连电脑。", 13, 0xFF6A7D90, false);
        lead.setLineSpacing(Ui.dp(this, 3), 1f);
        body.addView(lead, Ui.margins(this, Ui.matchWrap(), 2, 12, 2, 12));

        contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(contentBox, Ui.matchWrap());

        checkBtn = Ui.primary(this, "检查更新", 0, 56, v -> startCheck());
        body.addView(checkBtn, Ui.margins(this, Ui.matchWrap(), 0, 14, 0, 0));

        TextView note = Ui.text(this, "更新包来自 GitHub Releases（minyang2020/tap-for-me），只从 GitHub 下载。下载后由系统安装器确认安装，不会悄悄替换；如果安装包签名和现在这个版本不一样，会拒绝安装。", 11.5f, 0xFF8A9BAD, false);
        note.setLineSpacing(Ui.dp(this, 3), 1f);
        body.addView(note, Ui.margins(this, Ui.matchWrap(), 2, 16, 2, 0));

        render();
        startCheck();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInstall) {
            pendingInstall = false;
            if (getPackageManager().canRequestPackageInstalls()) {
                body.postDelayed(this::doInstall, 350);
            }
        }
    }

    private void startCheck() {
        if (downloading || checking) return;
        checking = true;
        info = null;
        downloadError = null;
        render();
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            final UpdateManager.Info r = UpdateManager.check(app);
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                checking = false;
                info = r;
                render();
            });
        }, "update-check").start();
    }

    private void startDownload() {
        if (info == null || !info.ok || !info.available || downloading) return;
        downloading = true;
        downloadError = null;
        verifyError = null;
        downloadedFile = null;
        lastPercent = -1;
        render();
        final android.content.Context app = getApplicationContext();
        final UpdateManager.Info target = info;
        new Thread(() -> {
            try {
                File f = UpdateManager.download(app, target, (done, total) -> main.post(() -> onProgress(done, total)));
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    downloading = false;
                    downloadedFile = f;
                    verifyError = UpdateManager.verifyApk(app, f);
                    render();
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    downloading = false;
                    downloadError = "下载没成功：" + friendly(e);
                    render();
                });
            }
        }, "update-download").start();
    }

    private static String friendly(Exception e) {
        String m = e.getMessage();
        if (e instanceof java.net.UnknownHostException) return "网络连不上，请检查网络后再试";
        if (e instanceof java.net.SocketTimeoutException) return "网络有点慢，请稍后再试";
        if (m != null && (m.startsWith("下载") || m.startsWith("不能创建") || m.startsWith("重定向"))) return m;
        return "请稍后再试（" + e.getClass().getSimpleName() + "）";
    }

    private void onProgress(long done, long total) {
        if (!downloading) return;
        long pct = total > 0 ? Math.min(100, done * 100 / total) : -1;
        if (progressBar != null) {
            if (total > 0) {
                progressBar.setIndeterminate(false);
                progressBar.setProgress((int) pct);
            } else {
                progressBar.setIndeterminate(true);
            }
        }
        if (progressText != null) {
            progressText.setText("正在下载… " + (pct >= 0 ? pct + "%  " : "") + "（" + mb(done)
                    + (total > 0 ? " / " + mb(total) : "") + "）");
        }
    }

    private static String mb(long bytes) {
        return String.format(Locale.ROOT, "%.2f MB", bytes / 1024.0 / 1024.0);
    }

    private void render() {
        if (contentBox == null) return;
        contentBox.removeAllViews();
        progressBar = null;
        progressText = null;

        if (checking) {
            checkBtn.setEnabled(false);
            checkBtn.setText("正在检查…");
            checkBtn.setAlpha(0.6f);
            contentBox.addView(Ui.center(Ui.text(this, "正在连接 GitHub 检查新版本…", 14, Ui.MUTED, false)), Ui.matchWrap());
            return;
        }

        if (info == null) {
            checkBtn.setEnabled(true);
            checkBtn.setText("检查更新");
            checkBtn.setAlpha(1f);
            return;
        }

        if (!info.ok) {
            checkBtn.setEnabled(true);
            checkBtn.setText("再检查一次");
            checkBtn.setAlpha(1f);
            LinearLayout err = banner(0xFFFEF0EF, 0xFFF7D4D1, 0xFFC53A34, "没检查成功", info.error);
            contentBox.addView(err, Ui.matchWrap());
            return;
        }

        if (!info.available) {
            checkBtn.setEnabled(true);
            checkBtn.setText("再检查一次");
            checkBtn.setAlpha(1f);
            LinearLayout ok = banner(0xFFEAF8F4, 0xFFCDEDE4, 0xFF146F62, "已经是最新版本",
                    "当前 v" + info.currentVersionName + " 就是最新版，不用更新。");
            contentBox.addView(ok, Ui.matchWrap());
            return;
        }

        // A newer release exists.
        checkBtn.setEnabled(false);
        checkBtn.setText("发现新版本");
        checkBtn.setAlpha(0.6f);

        LinearLayout card = Ui.panel(this, 22, 16, 14);
        card.setOrientation(LinearLayout.VERTICAL);
        TextView kicker = Ui.text(this, "发现新版本", 12.5f, 0xFF0B7F71, true);
        card.addView(kicker);
        String title = info.tag;
        if (!info.name.isEmpty() && !info.name.equals(info.tag)) title = info.name + "（" + info.tag + "）";
        TextView tvTitle = Ui.text(this, title, 22, Ui.INK, true);
        card.addView(tvTitle, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 0));
        String notes = info.notes == null ? "" : info.notes.trim();
        if (!notes.isEmpty()) {
            TextView tvNotes = Ui.text(this, notes, 13.5f, Ui.INK_2, false);
            tvNotes.setLineSpacing(Ui.dp(this, 4), 1f);
            tvNotes.setTextIsSelectable(true);
            card.addView(tvNotes, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        }
        TextView meta = Ui.text(this, "安装包：" + info.assetName + (info.assetSize > 0 ? " · " + mb(info.assetSize) : ""), 12, Ui.MUTED, false);
        card.addView(meta, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        contentBox.addView(card, Ui.matchWrap());

        if (downloading) {
            progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progressBar.setMax(100);
            progressBar.setIndeterminate(true);
            progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF0F9D8A));
            progressBar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xFF0F9D8A));
            contentBox.addView(progressBar, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));
            progressText = Ui.text(this, "正在下载…", 13, Ui.INK_2, true);
            contentBox.addView(progressText, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
            return;
        }

        if (downloadError != null) {
            TextView err = Ui.text(this, downloadError, 13, 0xFFC53A34, true);
            contentBox.addView(err, Ui.margins(this, Ui.matchWrap(), 2, 12, 2, 0));
        }

        if (downloadedFile != null) {
            if (verifyError == null) {
                contentBox.addView(banner(0xFFEAF8F4, 0xFFCDEDE4, 0xFF146F62, "下载完成，可以安装了",
                        "点下面的按钮，系统会问你要不要安装；装完打开就是新版本。"), Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));
            } else {
                contentBox.addView(banner(0xFFFEF0EF, 0xFFF7D4D1, 0xFFC53A34, "安装包检查没通过", verifyError),
                        Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));
            }
            Button install = Ui.primary(this, verifyError == null ? "安装更新" : "重新下载", 0, 54, v -> {
                if (verifyError == null) doInstall();
                else startDownload();
            });
            contentBox.addView(install, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));
            return;
        }

        Button dl = Ui.primary(this, "下载并安装", 0, 54, v -> startDownload());
        contentBox.addView(dl, Ui.margins(this, Ui.matchWrap(), 0, 14, 0, 0));
    }

    private LinearLayout banner(int bg, int border, int color, String title, String sub) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.roundStroke(bg, Ui.dp(this, 16), Ui.dp(this, 1), border));
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 11), Ui.dp(this, 14), Ui.dp(this, 11));
        box.addView(Ui.text(this, title, 14.5f, color, true));
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.text(this, sub, 12.5f, color, false);
            s.setLineSpacing(Ui.dp(this, 2), 1f);
            box.addView(s, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 0));
        }
        return box;
    }

    private void doInstall() {
        if (downloadedFile == null) return;
        String err = UpdateManager.verifyApk(this, downloadedFile);
        if (err != null) {
            verifyError = err;
            render();
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            pendingInstall = true;
            Toast.makeText(this, "请打开「允许安装未知应用」，回来后会自动继续", Toast.LENGTH_LONG).show();
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(this, "请到系统设置里允许本应用安装未知应用", Toast.LENGTH_LONG).show();
            }
            return;
        }
        try {
            startActivity(UpdateManager.installIntent(this, downloadedFile));
            Toast.makeText(this, "请按系统提示确认安装", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            verifyError = "没能打开系统安装器，请再试一次。";
            render();
        }
    }
}
