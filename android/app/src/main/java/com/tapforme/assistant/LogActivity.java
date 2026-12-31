package com.tapforme.assistant;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 运行日志：用大白话记录每次任务做了什么、结果怎样，同时显示 App 自己保存的截图占了多少，
 * 并提供手动清理按钮。日志和截图都只在本机，不会上传。
 */
public class LogActivity extends Activity {
    private static final int MAX_SHOWN = 120;

    private LinearLayout logPanel;
    private TextView stats;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        ScrollView[] out = new ScrollView[1];
        LinearLayout body = Ui.scrollBody(this, out);
        setContentView(out[0]);

        body.addView(Ui.topBar(this, "运行日志"));
        TextView sub = Ui.text(this, "只记关键步骤，简单看得懂。日志和截图都只存在这台手机上。",
                13, Ui.INK_2, false);
        body.addView(sub, Ui.matchWrap());

        // ---- summary card
        LinearLayout summary = Ui.panel(this, 20, 14, 14);
        summary.addView(Ui.sectionLabel(this, "现在占了多少"));
        stats = Ui.text(this, "", 15.5f, Ui.INK, true);
        summary.addView(stats, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
        TextView hint = Ui.text(this,
                "截图只保留最近 " + RunStorage.KEEP_SCREENSHOTS + " 张，旧的会自动删掉；每次开始和结束任务也会再检查一遍。只清理本应用里的截图，不会动手机相册。",
                12, Ui.MUTED, false);
        hint.setLineSpacing(Ui.dp(this, 2), 1f);
        summary.addView(hint, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button cleanShots = Ui.button(this, "清理截图", 0xFFEEF2F6, Ui.INK, R.drawable.ic_delete);
        Button cleanLog = Ui.button(this, "清空日志", 0xFFEEF2F6, Ui.INK, R.drawable.ic_close);
        cleanShots.setTextSize(14.5f);
        cleanLog.setTextSize(14.5f);
        cleanShots.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        cleanLog.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        cleanShots.setMinHeight(Ui.dp(this, 48));
        cleanLog.setMinHeight(Ui.dp(this, 48));
        cleanShots.setAllCaps(false);
        cleanLog.setAllCaps(false);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
        lp1.setMargins(0, 0, Ui.dp(this, 5), 0);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
        lp2.setMargins(Ui.dp(this, 5), 0, 0, 0);
        row.addView(cleanShots, lp1);
        row.addView(cleanLog, lp2);
        summary.addView(row, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));
        body.addView(summary, Ui.margins(this, Ui.matchWrap(), 0, 14, 0, 0));

        // ---- log list
        body.addView(Ui.sectionLabel(this, "运行记录（最新的在上面）"),
                Ui.margins(this, Ui.matchWrap(), 0, 18, 0, 8));
        logPanel = Ui.panel(this, 20, 14, 6);
        body.addView(logPanel, Ui.matchWrap());

        cleanShots.setOnClickListener(v -> {
            int n = RunStorage.clearScreenshots(this);
            refresh();
            Toast.makeText(this, n > 0 ? "已清理 " + n + " 张截图" : "没有需要清理的截图", Toast.LENGTH_SHORT).show();
        });
        cleanLog.setOnClickListener(v -> {
            RunLog.clear(this);
            refresh();
            Toast.makeText(this, "日志已清空", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        int count = RunStorage.countScreenshots(this);
        long bytes = RunStorage.screenshotsBytes(this);
        List<RunLog.Entry> entries = RunLog.recent(this);
        stats.setText("截图 " + count + " 张（" + RunStorage.formatSize(bytes) + "） · 日志 " + entries.size() + " 条");

        logPanel.removeAllViews();
        if (entries.isEmpty()) {
            TextView empty = Ui.text(this,
                    "还没有运行记录。\n开始一次任务后，这里会写下它做了什么、结果怎样。",
                    14, Ui.MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setLineSpacing(Ui.dp(this, 4), 1f);
            empty.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 26));
            logPanel.addView(empty, Ui.matchWrap());
            return;
        }
        int shown = Math.min(entries.size(), MAX_SHOWN);
        for (int i = 0; i < shown; i++) {
            RunLog.Entry e = entries.get(i);
            if (i > 0) logPanel.addView(Ui.divider(this));
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            TextView meta = Ui.text(this, e.time + " · " + e.level, 12, levelColor(e.level), true);
            item.addView(meta, Ui.matchWrap());
            TextView msg = Ui.text(this, e.message, 15f, Ui.INK, false);
            msg.setLineSpacing(Ui.dp(this, 2), 1f);
            item.addView(msg, Ui.margins(this, Ui.matchWrap(), 0, 3, 0, 0));
            logPanel.addView(item, Ui.matchWrap());
        }
        if (entries.size() > shown) {
            TextView more = Ui.text(this, "只显示最近 " + shown + " 条，更早的记录会自动清掉。",
                    12, Ui.MUTED, false);
            more.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
            logPanel.addView(more, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private int levelColor(String level) {
        if (RunLog.OK.equals(level)) return Ui.GREEN_STRONG;
        if (RunLog.WARN.equals(level)) return Ui.AMBER_INK;
        if (RunLog.ERROR.equals(level)) return Ui.RED;
        return Ui.MUTED;
    }
}
