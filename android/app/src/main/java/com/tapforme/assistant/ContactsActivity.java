package com.tapforme.assistant;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 常用联系人: the only people the elder can pick for a video call. */
public class ContactsActivity extends Activity {
    public static final int MAX_CONTACTS = 8;
    private LinearLayout body;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 32));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        body.removeAllViews();
        body.addView(Ui.topBar(this, "常用联系人"));
        List<Contact> contacts = Prefs.getContacts(this);
        int n = contacts.size();

        TextView lead = Ui.text(this, "长辈点「视频」后，会从这里选人。最多添加 8 位。", 13, 0xFF6A7D90, false);
        body.addView(lead, Ui.margins(this, Ui.matchWrap(), 2, 10, 2, 0));

        LinearLayout countRow = new LinearLayout(this);
        countRow.setOrientation(LinearLayout.HORIZONTAL);
        countRow.setGravity(Gravity.CENTER_VERTICAL);
        String remain = n >= MAX_CONTACTS ? "已满 8 位，要加人请先删一位。" : "已添加 " + n + " 位，还可以添加 " + (MAX_CONTACTS - n) + " 位";
        countRow.addView(Ui.text(this, remain, 12.5f, 0xFF6A7D90, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pill = Ui.text(this, n + " / 8", 12, 0xFF516478, true);
        pill.setBackground(Ui.roundStroke(Color.WHITE, Ui.dp(this, 10), Ui.dp(this, 1), 0xFFE0E9F1));
        pill.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        countRow.addView(pill);
        body.addView(countRow, Ui.margins(this, Ui.matchWrap(), 2, 12, 2, 12));

        if (n == 0) {
            LinearLayout empty = Ui.panel(this, 24, 20, 24);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.addView(Ui.iconBox(this, R.drawable.ic_person_add, 0xFFFFE8D1, 0xFFE4863E, 68, 24));
            TextView t = Ui.text(this, "还没有常用联系人", 17, Ui.INK, true);
            empty.addView(t, Ui.margins(this, Ui.matchWrap(), 0, 14, 0, 0));
            TextView s = Ui.text(this, "先在微信里加好家人；然后回到这里，把 TA 的名字添进来。", 13, 0xFF6B7D90, false);
            s.setGravity(Gravity.CENTER);
            s.setLineSpacing(Ui.dp(this, 3), 1f);
            empty.addView(s, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
            body.addView(empty, Ui.margins(this, Ui.matchWrap(), 0, 2, 0, 14));
        } else {
            for (int i = 0; i < n; i++) {
                final Contact c = contacts.get(i);
                body.addView(contactCard(c, i), Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 12));
            }
            LinearLayout note = new LinearLayout(this);
            note.setOrientation(LinearLayout.HORIZONTAL);
            note.setGravity(Gravity.TOP);
            note.addView(Ui.iconBox(this, R.drawable.ic_info, Color.TRANSPARENT, 0xFF7B8D9F, 18, 9));
            TextView nt = Ui.text(this, "点一位联系人可以修改；要删人，进入 TA 的资料页。", 12.5f, 0xFF6B7D90, false);
            note.addView(nt, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 8, 0, 0, 0));
            body.addView(note, Ui.margins(this, Ui.matchWrap(), 2, 4, 2, 0));
        }

        // push the CTA to the bottom of the screen when content is short
        body.setMinimumHeight(scroll.getHeight() > 0 ? scroll.getHeight() : getResources().getDisplayMetrics().heightPixels - Ui.dp(this, 80));
        View spacer = new View(this);
        body.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        boolean full = n >= MAX_CONTACTS;
        Button add = Ui.primary(this, "添加联系人", R.drawable.ic_person_add, 56, v -> {
            if (full) {
                android.widget.Toast.makeText(this, "最多添加 8 位，要加人请先删一位。", android.widget.Toast.LENGTH_SHORT).show();
            } else {
                startActivity(new Intent(this, ContactEditActivity.class));
            }
        });
        add.setAlpha(full ? 0.55f : 1f);
        body.addView(add, Ui.margins(this, Ui.matchWrap(), 0, 18, 0, 0));
    }

    private View contactCard(Contact c, int idx) {
        LinearLayout row = Ui.panel(this, 21, 14, 13);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView avatar = Ui.text(this, firstChar(c), 18, Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(Ui.ovalGradient(Ui.avatarGradient(String.valueOf(idx))));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        row.addView(avatar, ap);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.text(this, displayName(c), 17, 0xFF172939, true));
        col.addView(Ui.text(this, "微信：" + c.wechatName, 12, 0xFF7B8EA1, false));
        row.addView(col, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 12, 0, 0, 0));
        android.widget.ImageView chev = new android.widget.ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF9AACBD));
        row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        row.setOnClickListener(v -> {
            Intent i = new Intent(this, ContactEditActivity.class);
            i.putExtra(ContactEditActivity.EXTRA_ID, c.id);
            startActivity(i);
        });
        return row;
    }

    static String displayName(Contact c) {
        return c.nickname == null || c.nickname.trim().isEmpty() ? c.wechatName : c.nickname;
    }

    static String firstChar(Contact c) {
        String s = displayName(c);
        if (s == null || s.trim().isEmpty()) return "?";
        return s.trim().substring(0, 1);
    }
}
