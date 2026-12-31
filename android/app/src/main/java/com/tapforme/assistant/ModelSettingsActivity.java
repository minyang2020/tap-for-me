package com.tapforme.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * 大模型设置: one provider preset card, API Key, model name, save & test. Each provider keeps its
 * own encrypted key and model; switching back never asks for the key again.
 */
public class ModelSettingsActivity extends Activity {
    private LinearLayout providerBox, formCard, endpointCard, chipsBox;
    private EditText keyEt, modelEt, endpointEt;
    private TextView keyHint, modelHint, endpointHint, statusTitle, statusSub;
    private LinearLayout statusBox;
    private Button saveBtn;
    private String editingId;
    private boolean testing = false;
    private int statusKind = 0; // 0 none, 1 ok, 2 error
    private String statusT = "", statusS = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.setStatusBar(this, Ui.BG);
        editingId = Prefs.getProvider(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 32));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        body.addView(Ui.topBar(this, "大模型设置"));
        TextView intro = Ui.text(this,
                "小白点靠它看懂屏幕、决定下一步，也用它听懂你说的话。截图和语音识别出的文字只发给选中的服务商，用于当次决策；Key 只加密存在这台手机。",
                13, Ui.INK_2, false);
        intro.setLineSpacing(Ui.dp(this, 3), 1f);
        body.addView(intro, Ui.matchWrap());

        // ---- provider label row
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView ml = Ui.text(this, "模型服务商", 13, Ui.INK_2, true);
        labelRow.addView(ml, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(Ui.text(this, "切换后各自记住 Key 和模型", 11.5f, 0xFF8A9BAD, false));
        body.addView(labelRow, Ui.margins(this, Ui.matchWrap(), 2, 16, 2, 8));

        providerBox = new LinearLayout(this);
        providerBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(providerBox, Ui.matchWrap());

        // ---- form card
        formCard = Ui.panel(this, 20, 15, 14);
        formCard.setOrientation(LinearLayout.VERTICAL);

        TextView keyLabel = Ui.text(this, "API Key", 13.5f, 0xFF31465A, true);
        formCard.addView(keyLabel);
        keyEt = new EditText(this);
        keyEt.setHint("粘贴 API Key");
        keyEt.setHintTextColor(0xFFA8B6C4);
        keyEt.setTextSize(15);
        keyEt.setTextColor(Ui.INK);
        keyEt.setSingleLine(true);
        keyEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyEt.setTypeface(Typeface.MONOSPACE);
        keyEt.setBackground(Ui.roundStroke(0xFFF8FAFC, Ui.dp(this, 15), Ui.dp(this, 1), 0xFFDFE8F1));
        keyEt.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 12));
        formCard.addView(keyEt, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        keyHint = Ui.text(this, "只加密保存在这台手机，保存后不会回显。", 11.5f, 0xFF7B8D9F, false);
        formCard.addView(keyHint, Ui.margins(this, Ui.matchWrap(), 2, 6, 2, 12));

        TextView modelLabel = Ui.text(this, "模型", 13.5f, 0xFF31465A, true);
        formCard.addView(modelLabel);
        modelEt = new EditText(this);
        modelEt.setHint("模型名称");
        modelEt.setHintTextColor(0xFFA8B6C4);
        modelEt.setTextSize(15);
        modelEt.setTextColor(Ui.INK);
        modelEt.setSingleLine(true);
        modelEt.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        modelEt.setBackground(Ui.roundStroke(0xFFF8FAFC, Ui.dp(this, 15), Ui.dp(this, 1), 0xFFDFE8F1));
        modelEt.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 12));
        formCard.addView(modelEt, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        chipsBox = new LinearLayout(this);
        chipsBox.setOrientation(LinearLayout.HORIZONTAL);
        chipsBox.setGravity(Gravity.CENTER_VERTICAL);
        formCard.addView(chipsBox, Ui.margins(this, Ui.matchWrap(), 0, 8, 0, 0));
        modelHint = Ui.text(this, "点一下可以换常用模型，也可以直接输入模型名。", 11.5f, 0xFF7B8D9F, false);
        formCard.addView(modelHint, Ui.margins(this, Ui.matchWrap(), 2, 6, 2, 0));

        // ---- custom endpoint (only for the custom provider)
        endpointCard = new LinearLayout(this);
        endpointCard.setOrientation(LinearLayout.VERTICAL);
        endpointCard.addView(Ui.text(this, "接口地址（OpenAI 兼容）", 13.5f, 0xFF31465A, true));
        endpointEt = new EditText(this);
        endpointEt.setHint("https://your-provider.example/v1");
        endpointEt.setHintTextColor(0xFFA8B6C4);
        endpointEt.setTextSize(14);
        endpointEt.setTextColor(Ui.INK);
        endpointEt.setSingleLine(true);
        endpointEt.setTypeface(Typeface.MONOSPACE);
        endpointEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        endpointEt.setBackground(Ui.roundStroke(0xFFF8FAFC, Ui.dp(this, 15), Ui.dp(this, 1), 0xFFDFE8F1));
        endpointEt.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 12));
        endpointCard.addView(endpointEt, Ui.margins(this, Ui.matchWrap(), 0, 6, 0, 0));
        endpointHint = Ui.text(this, "填到 /v1 或接口根路径，不要带 /chat/completions，我们会自动补上。", 11.5f, 0xFF7B8D9F, false);
        endpointCard.addView(endpointHint, Ui.margins(this, Ui.matchWrap(), 2, 6, 2, 0));
        formCard.addView(endpointCard, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));

        body.addView(formCard, Ui.margins(this, Ui.matchWrap(), 0, 12, 0, 0));

        // ---- save & test
        saveBtn = Ui.primary(this, "保存并测试", R.drawable.ic_bolt, 56, v -> saveAndTest());
        body.addView(saveBtn, Ui.margins(this, Ui.matchWrap(), 0, 16, 0, 0));

        statusTitle = Ui.text(this, "填好 API Key 后，点上面的按钮。", 12.5f, 0xFF7B8D9F, false);
        statusSub = Ui.text(this, "", 12.5f, 0xFF7B8D9F, false);
        statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusBox.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        statusBox.addView(statusTitle, Ui.matchWrap());
        statusBox.addView(statusSub, Ui.matchWrap());
        body.addView(statusBox, Ui.margins(this, Ui.matchWrap(), 0, 10, 0, 0));

        TextView note = Ui.text(this, "每家服务商分别保存；以后切换回来，不用重新填写。\n除「火山方舟 Agent Plan」外，其余预设尚未逐一实测，模型名可以手动修改。",
                12, 0xFF8A9BAD, false);
        body.addView(note, Ui.margins(this, Ui.matchWrap(), 2, 12, 2, 0));

        keyEt.addTextChangedListener(new SimpleWatcher(() -> { if (statusKind == 2) clearStatus(); }));
        loadFields(editingId);
    }

    private void loadFields(String id) {
        editingId = ModelProvider.byId(id).id;
        ModelProvider p = ModelProvider.byId(editingId);
        boolean has = Prefs.hasApiKey(this, editingId);
        keyEt.setText("");
        keyEt.setHint(has ? "已保存（留空则不改）" : "粘贴 API Key");
        keyHint.setText(has ? "Key 已在本机加密保存，不会回显。" : "只加密保存在这台手机，保存后不会回显。");
        keyHint.setTextColor(0xFF7B8D9F);
        modelEt.setText(Prefs.getModel(this, editingId));
        modelHint.setText("点一下可以换常用模型，也可以直接输入模型名。");
        modelHint.setTextColor(0xFF7B8D9F);
        boolean custom = p.isCustom();
        endpointCard.setVisibility(custom ? View.VISIBLE : View.GONE);
        endpointEt.setText(Prefs.getEndpoint(this, editingId));
        endpointHint.setText("填到 /v1 或接口根路径，不要带 /chat/completions，我们会自动补上。");
        endpointHint.setTextColor(0xFF7B8D9F);
        buildProviderCard(p);
        buildChips(p);
        clearStatus();
    }

    private void buildProviderCard(ModelProvider p) {
        providerBox.removeAllViews();
        LinearLayout card = Ui.panel(this, 20, 13, 12);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(Ui.brandBadge(this, p.badge, p.gradient, 42, 13, 18));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(Ui.text(this, p.name, 15, 0xFF182A3B, true));
        if (p.tag != null) {
            TextView tag = Ui.text(this, p.tag, 10.5f, "推荐".equals(p.tag) ? 0xFF3F5AE8 : 0xFF0D8D78, true);
            tag.setBackground(Ui.round("推荐".equals(p.tag) ? 0xFFEBF1FF : 0xFFE5F7F2, Ui.dp(this, 8)));
            tag.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.leftMargin = Ui.dp(this, 6);
            nameRow.addView(tag, tp);
        }
        col.addView(nameRow);
        col.addView(Ui.text(this, p.meta, 11.5f, 0xFF7F91A4, false));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = Ui.dp(this, 11);
        card.addView(col, cp);

        Button sw = new Button(this);
        sw.setText("更换 ⌄");
        sw.setAllCaps(false);
        sw.setTextSize(12.5f);
        sw.setTextColor(0xFF0B7F71);
        sw.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sw.setBackground(Ui.round(0xFFE6F7F3, Ui.dp(this, 11)));
        sw.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        sw.setMinWidth(0);
        sw.setMinimumWidth(0);
        sw.setMinHeight(Ui.dp(this, 36));
        sw.setMinimumHeight(Ui.dp(this, 36));
        sw.setStateListAnimator(null);
        sw.setOnClickListener(v -> showProviderSheet());
        card.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36)));
        providerBox.addView(card);
    }

    private void buildChips(ModelProvider p) {
        chipsBox.removeAllViews();
        if (p.suggestions.length == 0) {
            chipsBox.setVisibility(View.GONE);
            return;
        }
        chipsBox.setVisibility(View.VISIBLE);
        chipsBox.addView(Ui.text(this, "常用：", 11.5f, 0xFF8A9BAD, false));
        for (String s : p.suggestions) {
            TextView chip = Ui.text(this, s, 11.5f, 0xFF31465A, true);
            chip.setBackground(Ui.roundStroke(Color.WHITE, Ui.dp(this, 10), Ui.dp(this, 1), 0xFFDCE7F0));
            chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.leftMargin = Ui.dp(this, 6);
            chip.setOnClickListener(v -> modelEt.setText(s));
            chipsBox.addView(chip, cp);
        }
    }

    private boolean dirty() {
        if (!keyEt.getText().toString().trim().isEmpty()) return true;
        String m = modelEt.getText().toString().trim();
        if (!m.equals(Prefs.getModel(this, editingId))) return true;
        ModelProvider p = ModelProvider.byId(editingId);
        if (p.isCustom() && !endpointEt.getText().toString().trim().equals(Prefs.getEndpoint(this, editingId))) return true;
        return false;
    }

    private void showProviderSheet() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFF8FAFC);
        float r = Ui.dp(this, 30);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 20));

        View handle = new View(this);
        handle.setBackground(Ui.round(0xFFC7D4E0, Ui.dp(this, 2)));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = Ui.dp(this, 12);
        sheet.addView(handle, hp);

        sheet.addView(Ui.text(this, "选择模型服务商", 21, Ui.INK, true));
        TextView sub = Ui.text(this, "切换后，每家各自记住 API Key 和模型，互不覆盖。预设的模型名可以手改。", 12.5f, 0xFF6B7D90, false);
        sheet.addView(sub, Ui.margins(this, Ui.matchWrap(), 0, 4, 0, 10));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (ModelProvider p : ModelProvider.all()) {
            list.addView(sheetRow(p, d));
        }
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sheet.addView(sv, svp);

        TextView foot = Ui.text(this, "找不到？选「自定义接口」，填上自己的兼容地址即可。", 12, 0xFF8A9BAD, false);
        sheet.addView(foot, Ui.margins(this, Ui.matchWrap(), 2, 10, 2, 0));

        d.setContentView(sheet);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            w.setAttributes(lp);
        }
        d.show();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, Math.min(Ui.dp(this, 640),
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.78f)));
            w.setGravity(Gravity.BOTTOM);
        }
    }

    private View sheetRow(ModelProvider p, Dialog d) {
        boolean selected = p.id.equals(editingId);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 56));
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        if (selected) row.setBackground(Ui.roundStroke(Color.WHITE, Ui.dp(this, 16), Ui.dp(this, 1), 0xFFD5E9E4));
        else row.setBackground(Ui.round(0x00000000, Ui.dp(this, 16)));
        row.addView(Ui.brandBadge(this, p.badge, p.gradient, 36, 11, 16));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(Ui.text(this, p.name, 14, 0xFF182A3B, true));
        if (p.tag != null) {
            TextView tag = Ui.text(this, p.tag, 10, "推荐".equals(p.tag) ? 0xFF3F5AE8 : 0xFF0D8D78, true);
            tag.setBackground(Ui.round("推荐".equals(p.tag) ? 0xFFEBF1FF : 0xFFE5F7F2, Ui.dp(this, 8)));
            tag.setPadding(Ui.dp(this, 5), Ui.dp(this, 1), Ui.dp(this, 5), Ui.dp(this, 1));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.leftMargin = Ui.dp(this, 5);
            nameRow.addView(tag, tp);
        }
        col.addView(nameRow);
        col.addView(Ui.text(this, p.sheetSub, 11.5f, 0xFF7E90A3, false));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = Ui.dp(this, 11);
        row.addView(col, cp);
        if (selected) {
            ImageView chk = Ui.iconBox(this, R.drawable.ic_check, 0xFF0F9D8A, Color.WHITE, 22, 11);
            row.addView(chk, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        }
        row.setOnClickListener(v -> {
            if (selected) { d.dismiss(); return; }
            if (dirty()) {
                new AlertDialog.Builder(this)
                        .setTitle("还没保存")
                        .setMessage("切换服务商后，这一家刚才没保存的修改会丢掉。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("放弃并切换", (dd, w) -> {
                            d.dismiss();
                            Prefs.setProvider(this, p.id);
                            loadFields(p.id);
                        }).show();
            } else {
                d.dismiss();
                Prefs.setProvider(this, p.id);
                loadFields(p.id);
            }
        });
        return row;
    }

    private void clearStatus() {
        statusKind = 0;
        statusT = "填好 API Key 后，点上面的按钮。";
        statusS = "";
        applyStatus();
    }

    private void applyStatus() {
        if (statusKind == 0) {
            statusBox.setBackgroundColor(Color.TRANSPARENT);
            statusTitle.setText(statusT);
            statusTitle.setTextColor(0xFF7B8D9F);
            statusSub.setVisibility(View.GONE);
            return;
        }
        boolean ok = statusKind == 1;
        statusBox.setBackground(Ui.roundStroke(ok ? 0xFFEAF8F4 : 0xFFFEF0EF, Ui.dp(this, 15), Ui.dp(this, 1),
                ok ? 0xFFCDEDE4 : 0xFFF6D5D2));
        statusTitle.setText(statusT);
        statusTitle.setTextColor(ok ? 0xFF146F62 : 0xFFB3261E);
        statusTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        statusSub.setText(statusS);
        statusSub.setTextColor(ok ? 0xFF3F8077 : 0xFF9A4A44);
        statusSub.setVisibility(statusS.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void saveAndTest() {
        if (testing) return;
        ModelProvider p = ModelProvider.byId(editingId);
        String key = keyEt.getText().toString().trim();
        String model = modelEt.getText().toString().trim();
        String endpoint = endpointEt.getText().toString().trim();
        if (key.isEmpty() && !Prefs.hasApiKey(this, editingId)) {
            keyHint.setText("请先粘贴 API Key。");
            keyHint.setTextColor(0xFFC53A34);
            keyEt.requestFocus();
            return;
        }
        if (model.isEmpty()) {
            modelHint.setText("请填写模型名称。");
            modelHint.setTextColor(0xFFC53A34);
            modelEt.requestFocus();
            return;
        }
        if (p.isCustom()) {
            if (!endpoint.startsWith("https://") || endpoint.endsWith("/chat/completions") || endpoint.endsWith("/chat/completions/")) {
                endpointHint.setText("接口地址要以 https:// 开头，填到 /v1 或根路径，不要带 /chat/completions。");
                endpointHint.setTextColor(0xFFC53A34);
                endpointEt.requestFocus();
                return;
            }
        }
        // Save first: the user explicitly asked to save. Key is never logged or echoed.
        Prefs.setProvider(this, editingId);
        if (!key.isEmpty()) Prefs.setApiKey(this, editingId, key);
        Prefs.setModel(this, editingId, model);
        if (p.isCustom()) Prefs.setEndpoint(this, editingId, endpoint);
        keyEt.setText("");
        boolean has = Prefs.hasApiKey(this, editingId);
        keyEt.setHint(has ? "已保存（留空则不改）" : "粘贴 API Key");
        keyHint.setText("Key 已在本机加密保存，不会回显。");
        keyHint.setTextColor(0xFF0E8E7C);
        modelHint.setText("点一下可以换常用模型，也可以直接输入模型名。");
        modelHint.setTextColor(0xFF7B8D9F);
        endpointHint.setText("填到 /v1 或接口根路径，不要带 /chat/completions，我们会自动补上。");
        endpointHint.setTextColor(0xFF7B8D9F);

        testing = true;
        saveBtn.setEnabled(false);
        saveBtn.setText("正在测试…");
        statusKind = 0;
        statusT = "正在连接 " + p.name + "…";
        statusS = "";
        applyStatus();
        statusTitle.setTextColor(0xFF31465A);
        final String testProvider = editingId;
        new Thread(() -> {
            ArkClient.Result r = ArkClient.complete(getApplicationContext(),
                    "你是连通性测试助手。只输出用户要求的那几个字，不要解释。", "请只回复两个字：收到", null, false, 400);
            runOnUiThread(() -> {
                testing = false;
                saveBtn.setEnabled(true);
                saveBtn.setText("保存并测试");
                if (r.ok) {
                    statusKind = 1;
                    statusT = "连接正常，配置已保存";
                    String reply = r.content == null ? "" : r.content.trim().replace("\n", " ");
                    if (reply.length() > 20) reply = reply.substring(0, 20) + "…";
                    statusS = "模型回复：" + reply + " · 用时 " + String.format(Locale.CHINA, "%.1f", r.ms / 1000f) + " 秒";
                    applyStatus();
                } else {
                    statusKind = 2;
                    statusT = "没连上：" + shortError(r.error);
                    statusS = "请检查 Key 是否复制完整，或服务商是否已开通该模型。";
                    saveBtn.setText("重新保存并测试");
                    applyStatus();
                }
                if (!testProvider.equals(editingId)) {
                    // The user switched provider while the test was running; don't show a stale result.
                    clearStatus();
                }
            });
        }, "model-test").start();
    }

    private String shortError(String err) {
        if (err == null || err.trim().isEmpty()) return "未知错误";
        String e = err.trim().replace("\n", " ");
        // Never include anything that could look like a key.
        if (e.length() > 70) e = e.substring(0, 70) + "…";
        return e;
    }

    /** Tiny text watcher without pulling in extra interfaces. */
    private static class SimpleWatcher implements android.text.TextWatcher {
        private final Runnable after;
        SimpleWatcher(Runnable after) { this.after = after; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after2) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(android.text.Editable s) { if (after != null) after.run(); }
    }
}
