package com.tapforme.assistant;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Program-level guardrails for the goal-driven agent. There is no step order here: the model
 * may choose any tool in any order. The policy only answers:
 *   1. may this primitive touch the current screen at all?
 *   2. does it need the user's one-shot confirmation first?
 *   3. is it permanently forbidden, so the run must stop immediately?
 */
public final class ReActPolicy {
    public static final String WECHAT_PKG = "com.tencent.mm";

    /** App packages the agent may launch / operate in. Kept deliberately tiny for now. */
    private static final List<String> ALLOWED_PACKAGES = Arrays.asList(WECHAT_PKG);

    /**
     * Never allowed, even with confirmation: money movement, credentials, account/system changes,
     * consenting to agreements / permissions, or anything that could lock the owner out.
     */
    private static final String[] FORBIDDEN_LABELS = {
            "支付", "付款", "密码", "验证码", "免密", "自动扣费", "月付", "先用后付", "开通", "借钱",
            "贷款", "理财", "转账", "红包", "充值", "提现", "绑定", "解绑", "注销", "退出登录", "授权",
            "同意", "安装", "卸载", "清除数据", "恢复出厂", "无障碍", "短信", "发送消息", "发消息",
            "删除好友", "拉黑", "投诉", "举报", "修改", "重置", "冻结",
            "pay", "payment", "password", "verification code", "verify code", "top up", "withdraw",
            "bind card", "uninstall", "authorize", "log out", "delete account", "reset", "agree and continue"
    };

    /** Real-world side effects that need a fresh confirmation card for this exact tap. */
    private static final String[] CONFIRM_LABELS = {
            "呼叫", "叫车", "用车", "下单", "提交订单", "提交叫车", "提交订单", "确认订单", "确认叫车",
            "确认呼叫", "确认用车", "立即呼叫", "立即叫车", "拨打", "语音通话", "视频通话", "发送",
            "删除", "取消订单", "取消呼叫", "取消行程", "结束行程", "退订", "预订", "预约", "购买",
            "兑换", "确认提交",
            "confirm order", "place order", "confirm ride", "book now", "submit", "send", "delete",
            "cancel ride", "end trip", "purchase"
    };

    private ReActPolicy() {}

    public static final class Verdict {
        public boolean allowed;
        public boolean dryRunBlocked;
        public boolean fatal;
        public String reason = "";
        public String message = "";

        static Verdict allow() {
            Verdict v = new Verdict();
            v.allowed = true;
            return v;
        }

        static Verdict deny(String reason) {
            Verdict v = new Verdict();
            v.reason = reason == null ? "" : reason;
            return v;
        }

        static Verdict fatal(String message) {
            Verdict v = new Verdict();
            v.fatal = true;
            v.message = message == null ? "" : message;
            v.reason = v.message;
            return v;
        }

        static Verdict dryRun(String message) {
            Verdict v = new Verdict();
            v.dryRunBlocked = true;
            v.message = message == null ? "" : message;
            v.reason = v.message;
            return v;
        }
    }

    public static Verdict evaluate(ScreenSnapshot snap, ReActAction d, boolean gateOpen) {
        if (snap == null || snap.json == null) {
            return Verdict.deny("没有拿到最新截图");
        }
        if (d == null || !d.ok()) {
            return Verdict.deny(d == null ? "没有动作" : d.error);
        }
        String pkg = snap.json.optString("package", "");
        String lp = pkg.toLowerCase(Locale.ROOT);
        if (lp.contains("permission") || lp.contains("installer") || lp.contains("security")
                || lp.contains("systemui") || lp.contains("settings")) {
            return Verdict.fatal("手机弹出了系统权限、安全或设置窗口。这个要家人来处理，我先停下来了。");
        }

        if (ReActAction.OPEN_APP.equals(d.action)) {
            if (ALLOWED_PACKAGES.contains(d.packageName)) return Verdict.allow();
            return Verdict.deny("现在只允许打开微信（com.tencent.mm），不能打开 " + d.packageName);
        }
        if (ReActAction.ABORT.equals(d.action) || ReActAction.ASK_USER.equals(d.action)
                || ReActAction.FINISH.equals(d.action) || ReActAction.NOTE.equals(d.action)) {
            return Verdict.allow();
        }
        if (!WECHAT_PKG.equals(pkg)) {
            return Verdict.deny("现在最前面不是微信（package=" + pkg
                    + "），不能点、滑动或输入。只能用 open_app 回到微信，或 ask_user / abort。");
        }

        switch (d.action) {
            case ReActAction.TAP:
            case ReActAction.LONG_PRESS:
            case ReActAction.TYPE:
            case ReActAction.TAP_CONFIRMED: {
                if (d.confidence < 0.5) {
                    return Verdict.deny("confidence 低于 0.5，先不要点这个位置。请重新观察或询问用户。");
                }
                Verdict point = checkPoint(snap, d);
                if (!point.allowed) return point;
                String label = labelFor(snap, d);
                String lower = label.toLowerCase(Locale.ROOT);
                if (containsAny(lower, FORBIDDEN_LABELS)) {
                    return Verdict.fatal("这一步涉及支付、密码、授权或系统/账号安全，是绝对不能替你点的。我先停下来了。");
                }
                if (ReActAction.TAP.equals(d.action) && containsAny(lower, CONFIRM_LABELS)) {
                    return Verdict.deny("「" + label + "」可能产生真实后果，不能用普通 tap。请改用 tap_confirmed，"
                            + "并填写 summary 说明要做什么；引擎会先让用户确认。");
                }
                if (ReActAction.TAP_CONFIRMED.equals(d.action)) {
                    // Only the actual button / node label is checked here. The summary is what the
                    // user reads on the confirmation card and may legitimately mention facts such
                    // as "到达后按表支付" or "如需修改可取消"; it must not trigger a false fatal.
                    if (containsAny(lower, FORBIDDEN_LABELS)) {
                        return Verdict.fatal("这一步涉及支付、密码、授权或系统/账号安全，是绝对不能替你点的。我先停下来了。");
                    }
                    if (!gateOpen) {
                        return Verdict.dryRun("已经到需要用户确认的一步了（" + d.summary + "）。现在是演练模式，这次不会真的执行。");
                    }
                }
                return Verdict.allow();
            }
            case ReActAction.SWIPE:
            case ReActAction.BACK:
            case ReActAction.WAIT:
                return Verdict.allow();
            default:
                return Verdict.deny("当前界面不允许这个动作: " + d.action);
        }
    }

    private static Verdict checkPoint(ScreenSnapshot snap, ReActAction d) {
        if (d.target != null) {
            JSONObject node = nodeFor(snap, d.target);
            if (node == null) return Verdict.deny("节点编号 #" + d.target + " 在最新截图里不存在");
            if (!node.optBoolean("enabled", true)) return Verdict.deny("节点 #" + d.target + " 当前不可用");
            if (node.optBoolean("password", false)) {
                return Verdict.fatal("这个输入框是密码框，我不能替你输入。我先停下来了。");
            }
            JSONArray b = node.optJSONArray("bounds");
            if (b == null || b.length() != 4) return Verdict.deny("节点 #" + d.target + " 没有可点击区域");
            return Verdict.allow();
        }
        if (d.x == null || d.y == null) return Verdict.deny("缺少点击坐标");
        int imgW = Math.max(1, Math.round(snap.rawW * snap.scale));
        int imgH = Math.max(1, Math.round(snap.rawH * snap.scale));
        if (d.x < 0 || d.y < 0 || d.x > imgW || d.y > imgH) {
            return Verdict.deny("坐标 (" + d.x + "," + d.y + ") 超出当前截图 " + imgW + "x" + imgH);
        }
        return Verdict.allow();
    }

    private static JSONObject nodeFor(ScreenSnapshot snap, int target) {
        JSONArray nodes = snap.json.optJSONArray("nodes");
        if (nodes == null) return null;
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject o = nodes.optJSONObject(i);
            if (o != null && o.optInt("i", -1) == target) return o;
        }
        return null;
    }

    /** Label used for risk checks and traces: model-reported text plus trusted node text. */
    public static String labelFor(ScreenSnapshot snap, ReActAction d) {
        StringBuilder sb = new StringBuilder();
        if (d.targetText != null) sb.append(d.targetText);
        JSONObject node = d.target == null ? null : nodeFor(snap, d.target);
        if (node != null) {
            String t = node.optString("text", "");
            String desc = node.optString("desc", "");
            if (!t.isEmpty()) sb.append(' ').append(t);
            if (!desc.isEmpty()) sb.append(' ').append(desc);
        }
        return sb.toString().trim();
    }

    private static boolean containsAny(String haystack, String[] needles) {
        for (String n : needles) if (haystack.contains(n)) return true;
        return false;
    }
}
