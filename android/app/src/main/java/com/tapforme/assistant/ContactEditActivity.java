package com.tapforme.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 添加 / 修改联系人. */
public class ContactEditActivity extends Activity {
    public static final String EXTRA_ID = "contact_id";
    private EditText nickEt, wxEt;
    private TextView nickHint, wxHint;
    private String editingId = null;
    private List<Contact> contacts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        contacts = new ArrayList<>(Prefs.getContacts(this));
        editingId = getIntent().getStringExtra(EXTRA_ID);
        Contact existing = null;
        if (editingId != null) {
            for (Contact c : contacts) if (editingId.equals(c.id)) { existing = c; break; }
            if (existing == null) editingId = null;
        }
        final boolean edit = existing != null;
        final Contact current = existing;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 32));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        body.addView(Ui.topBar(this, edit ? "修改联系人" : "添加联系人"));
        TextView lead = Ui.text(this, "只有这里配置的家人，才会出现在长辈的视频菜单里。", 13, 0xFF6A7D90, false);
        body.addView(lead, Ui.margins(this, Ui.matchWrap(), 2, 10, 2, 14));

        // ---- nickname card
        LinearLayout c1 = Ui.panel(this, 22, 15, 15);
        c1.setOrientation(LinearLayout.VERTICAL);
        c1.addView(Ui.text(this, "长辈怎么称呼 TA？", 14.5f, 0xFF21374A, true));
        nickEt = field("例如：姐姐");
        c1.addView(nickEt, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        nickHint = Ui.text(this, "这个称呼会显示在菜单里，也会被念出来。", 11.5f, 0xFF7B8D9F, false);
        c1.addView(nickHint, Ui.margins(this, Ui.matchWrap(), 2, 7, 2, 0));
        body.addView(c1, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 12));

        // ---- wechat name card
        LinearLayout c2 = Ui.panel(this, 22, 15, 15);
        c2.setOrientation(LinearLayout.VERTICAL);
        c2.addView(Ui.text(this, "微信里显示的准确名字或备注", 14.5f, 0xFF21374A, true));
        wxEt = field("例如：姐姐");
        c2.addView(wxEt, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        wxHint = Ui.text(this, "必须和微信里显示的一字不差。为防重名，建议在微信里给 TA 设一个家人知道的备注。", 11.5f, 0xFF7B8D9F, false);
        wxHint.setLineSpacing(Ui.dp(this, 2), 1f);
        c2.addView(wxHint, Ui.margins(this, Ui.matchWrap(), 2, 7, 2, 0));
        body.addView(c2, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 12));

        // ---- tip
        LinearLayout tip = new LinearLayout(this);
        tip.setOrientation(LinearLayout.HORIZONTAL);
        tip.setGravity(Gravity.TOP);
        tip.setBackground(Ui.roundStroke(0xFFF0FAF7, Ui.dp(this, 16), Ui.dp(this, 1), 0xFFD6EFE7));
        tip.setPadding(Ui.dp(this, 12), Ui.dp(this, 11), Ui.dp(this, 12), Ui.dp(this, 11));
        tip.addView(Ui.iconBox(this, R.drawable.ic_info, Color.TRANSPARENT, 0xFF0F9D8A, 20, 10));
        LinearLayout tipCol = new LinearLayout(this);
        tipCol.setOrientation(LinearLayout.VERTICAL);
        tipCol.addView(Ui.text(this, "小提示", 13, 0xFF146F62, true));
        TextView tt = Ui.text(this, "点开微信里 TA 的资料页，名字那一行是什么，这里就填什么。", 12.5f, 0xFF3F6A63, false);
        tt.setLineSpacing(Ui.dp(this, 2), 1f);
        tipCol.addView(tt, Ui.margins(this, Ui.matchWrap(), 0, 3, 0, 0));
        tip.addView(tipCol, Ui.margins(this, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 9, 0, 0, 0));
        body.addView(tip, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 4));

        View spacer = new View(this);
        body.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 18)));

        Button save = Ui.primary(this, "保存联系人", R.drawable.ic_check, 56, v -> save(edit));
        body.addView(save, Ui.margins(this, Ui.matchWrap(), 0, 0, 0, 0));

        if (edit) {
            Button del = Ui.ghost(this, "删除这位联系人", R.drawable.ic_delete, v -> confirmDelete(current));
            del.setTextColor(0xFFB3261E);
            body.addView(del, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));
        }

        if (edit) {
            nickEt.setText(existing.nickname == null ? "" : existing.nickname);
            wxEt.setText(existing.wechatName == null ? "" : existing.wechatName);
        }
        nickEt.addTextChangedListener(new Watcher(() -> resetHint(nickHint, "这个称呼会显示在菜单里，也会被念出来。")));
        wxEt.addTextChangedListener(new Watcher(() -> resetHint(wxHint, "必须和微信里显示的一字不差。为防重名，建议在微信里给 TA 设一个家人知道的备注。")));
        if (!edit) nickEt.requestFocus();
    }

    private EditText field(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(0xFFA8B6C4);
        et.setTextSize(16);
        et.setTextColor(Ui.INK);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setBackground(Ui.roundStroke(0xFFF8FAFC, Ui.dp(this, 15), Ui.dp(this, 1), 0xFFDFE8F1));
        et.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        return et;
    }

    private void resetHint(TextView hint, String normal) {
        hint.setText(normal);
        hint.setTextColor(0xFF7B8D9F);
        hint.setTypeface(Typeface.DEFAULT);
    }

    private void error(TextView hint, String msg) {
        hint.setText(msg);
        hint.setTextColor(0xFFC53A34);
        hint.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    }

    private void save(boolean edit) {
        String nick = nickEt.getText().toString().trim();
        String wx = wxEt.getText().toString().trim();
        boolean bad = false;
        if (nick.isEmpty()) {
            error(nickHint, "请填写长辈对 TA 的称呼。");
            bad = true;
        }
        if (nick.length() > 20) {
            error(nickHint, "称呼最多 20 个字。");
            bad = true;
        }
        if (wx.isEmpty()) {
            error(wxHint, "请填写微信里显示的准确名字或备注。");
            bad = true;
        }
        if (!wx.isEmpty()) {
            for (Contact c : contacts) {
                if (c.id.equals(editingId)) continue;
                if (c.wechatName != null && c.wechatName.trim().equalsIgnoreCase(wx)) {
                    error(wxHint, "已经添加过「" + c.wechatName + "」了。同一个微信只需要添加一次。");
                    bad = true;
                    break;
                }
            }
        }
        if (bad) return;
        if (editingId == null) {
            if (contacts.size() >= ContactsActivity.MAX_CONTACTS) {
                new AlertDialog.Builder(this).setTitle("联系人已满").setMessage("最多添加 8 位常用联系人，请先删除一位。").setPositiveButton("知道了", null).show();
                return;
            }
            Contact c = new Contact();
            c.id = UUID.randomUUID().toString();
            c.nickname = nick;
            c.wechatName = wx;
            c.photoUri = "";
            contacts.add(c);
        } else {
            for (Contact c : contacts) {
                if (c.id.equals(editingId)) { c.nickname = nick; c.wechatName = wx; break; }
            }
        }
        Prefs.setContacts(this, contacts);
        hideKeyboard();
        finish();
    }

    private void confirmDelete(Contact c) {
        new AlertDialog.Builder(this)
                .setTitle("删除这位联系人？")
                .setMessage("删除「" + ContactsActivity.displayName(c) + "」后，长辈的视频菜单里就不会再出现 TA 了。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    List<Contact> left = new ArrayList<>();
                    for (Contact x : contacts) if (!x.id.equals(c.id)) left.add(x);
                    Prefs.setContacts(this, left);
                    finish();
                }).show();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
    }

    private static class Watcher implements TextWatcher {
        private final Runnable r;
        Watcher(Runnable r) { this.r = r; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(Editable s) { r.run(); }
    }
}
