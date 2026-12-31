package com.tapforme.assistant;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Hard guard rails that do not trust the model. Every proposed step must pass here before
 * ActionExecutor runs it. For the WeChat call skills (video or voice) the policy is an explicit
 * whitelist of screens and labels; the call is only placed after the user confirmed the
 * contact and mode in the in-app confirmation card.
 */
public final class PolicyEngine {
    public static final String WECHAT_PKG = "com.tencent.mm";

    public static final String MODE_VIDEO = "video";
    public static final String MODE_VOICE = "voice";

    public static final String PHASE_FIND = "FIND_CONTACT";
    public static final String PHASE_OPEN_MORE = "OPEN_MORE";
    public static final String PHASE_CALL_SHEET = "CALL_SHEET";
    public static final String PHASE_VERIFY_CALL = "VERIFY_CALL";

    private PolicyEngine() {}

    /** Mutable facts owned by the engine for the current run. */
    public static final class State {
        public String phase = PHASE_FIND;
        public Contact contact;
        public String mode = MODE_VIDEO;
        public boolean allowDial = false;
        public boolean pasteSeeded = false;
        public boolean pasted = false;
    }

    public static final class Verdict {
        public boolean allowed = false;
        public boolean fatal = false;
        /** The decision would be allowed, but the prototype's "no real dial" gate blocked it. */
        public boolean dryRunBlocked = false;
        public String reason = "";

        static Verdict deny(String reason, boolean fatal) {
            Verdict v = new Verdict();
            v.reason = reason;
            v.fatal = fatal;
            return v;
        }

        static Verdict allow(String reason) {
            Verdict v = new Verdict();
            v.allowed = true;
            v.reason = reason;
            return v;
        }
    }

    public static Verdict evaluate(ScreenSnapshot snap, AgentDecision d, State st) {
        if (snap == null || snap.raw == null) {
            return Verdict.deny("没有拿到屏幕截图，不能继续", true);
        }
        if (!snap.json.optString("screenshot_error", "").isEmpty()) {
            return Verdict.deny("截图失败(" + snap.json.optString("screenshot_error") + ")，不能继续", true);
        }
        String pkg = snap.json.optString("package", "");
        if (!WECHAT_PKG.equals(pkg)) {
            return Verdict.deny("前台不是微信（当前=" + pkg + "），停止", true);
        }
        if (!d.isValid()) {
            return Verdict.deny("决策格式无效: " + d.parseError, false);
        }
        if (d.observed.isEmpty()) d.observed = "unknown";

        JSONArray nodes = snap.json.optJSONArray("nodes");
        int nodeCount = nodes == null ? 0 : nodes.length();
        if (("tap".equals(d.action) || "type".equals(d.action))) {
            if (nodeCount == 0) {
                if (d.x == null || d.y == null) {
                    return Verdict.deny("元素列表为空时必须用 xy+target_text", false);
                }
            } else {
                if (d.target == null) {
                    return Verdict.deny("当前有无障碍节点，tap/type 必须用 target 编号而不是 xy", false);
                }
                if (!nodeExists(nodes, d.target)) {
                    return Verdict.deny("target=" + d.target + " 不在本次屏幕节点列表中", false);
                }
            }
        }
        if ("abort".equals(d.action)) {
            return Verdict.deny("模型主动放弃: " + (d.why.isEmpty() ? "没有给出原因" : d.why), true);
        }
        if ("finish".equals(d.action)) {
            return Verdict.deny("微信视频任务不能由模型自行宣布完成，必须由界面复验", true);
        }
        if (!("wait".equals(d.action) || "abort".equals(d.action)) && d.confidence < 0.5) {
            return Verdict.deny("置信度太低(" + d.confidence + ")，不确定就不操作", false);
        }
        if (PHASE_FIND.equals(st.phase)) return evaluateFind(d, st, nodeCount);
        if (PHASE_OPEN_MORE.equals(st.phase)) return evaluateOpenMore(d, st, nodeCount);
        if (PHASE_CALL_SHEET.equals(st.phase)) return evaluateCallSheet(d, st);
        if (PHASE_VERIFY_CALL.equals(st.phase)) return evaluateVerify(d, st);
        return Verdict.deny("未知阶段: " + st.phase, true);
    }

    private static boolean nodeExists(JSONArray nodes, int id) {
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject o = nodes.optJSONObject(i);
            if (o != null && o.optInt("i", -1) == id) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ FIND_CONTACT

    private static Verdict evaluateFind(AgentDecision d, State st, int nodeCount) {
        Contact c = st.contact;
        if (c == null) return Verdict.deny("没有目标联系人", true);
        String obs = d.observed;
        String label = clean(d.targetText);
        switch (obs) {
            case "wechat_home":
                if ("tap".equals(d.action) && isSearch(label)) return Verdict.allow("首页点搜索入口");
                if ("wait".equals(d.action)) return Verdict.allow("等待界面稳定");
                return Verdict.deny("微信首页只允许点『搜索』，当前想点「" + d.targetText + "」", false);

            case "search_page":
                if ("type".equals(d.action)) {
                    if (st.pasteSeeded) return Verdict.deny("已经发起过输入，不能重复输入", false);
                    if (st.pasted) {
                        return Verdict.deny("搜索框里已经粘贴过内容；如果结果不对，先点搜索框右侧的『清除』按钮把旧文字清空，再重新输入", false);
                    }
                    if (!d.text.equals(c.wechatName)) {
                        return Verdict.deny("只允许输入配置的微信显示名，模型想输入的内容不匹配", true);
                    }
                    return Verdict.allow("只把配置的显示名交给输入框（剪贴板+长按，等待下一步确认『粘贴』）");
                }
                if ("tap".equals(d.action)) {
                    if (isClearSearch(label)) return Verdict.allow("点搜索框右侧的清除按钮，把旧文字清空");
                    if (isPaste(label)) {
                        if (!st.pasteSeeded) return Verdict.deny("当前没有等待粘贴的联系人名", false);
                        return Verdict.allow("点击『粘贴』");
                    }
                    if (isSearch(label) && st.pasted) return Verdict.allow("点键盘上的搜索");
                    if (isContactLabel(label, c) || isSendMessage(label)) {
                        return Verdict.deny("当前还是搜索输入页，结果尚未出现，不能点联系人/发消息", false);
                    }
                    return Verdict.deny("搜索输入页不允许点「" + d.targetText + "」", false);
                }
                if ("back".equals(d.action)) return Verdict.allow("返回上一页");
                if ("wait".equals(d.action)) return Verdict.allow("等待界面稳定");
                return Verdict.deny("搜索输入页不允许动作 " + d.action, false);

            case "search_results":
                if ("tap".equals(d.action)) {
                    if (isExactContact(label, c)) return Verdict.allow("点搜索结果里的目标联系人");
                    return Verdict.deny("搜索结果页只允许点显示名完全匹配的目标联系人「" + c.wechatName + "」", false);
                }
                if ("back".equals(d.action)) return Verdict.allow("返回上一页");
                if ("wait".equals(d.action)) return Verdict.allow("等待搜索结果");
                return Verdict.deny("搜索结果页不允许动作 " + d.action, false);

            case "contact_card":
                if ("tap".equals(d.action) && isSendMessage(label)) return Verdict.allow("点『发消息』进入聊天");
                if ("back".equals(d.action)) return Verdict.allow("返回上一页");
                if ("wait".equals(d.action)) return Verdict.allow("等待界面稳定");
                return Verdict.deny("联系人资料页只允许点『发消息』，当前想点「" + d.targetText + "」", false);

            case "chat":
                // The engine switches to OPEN_MORE when the title matches the target contact,
                // and backs out automatically when WeChat happened to open some other chat.
                if ("back".equals(d.action)) return Verdict.allow("离开不是目标的聊天");
                if ("wait".equals(d.action)) return Verdict.allow("核对聊天标题");
                return Verdict.deny("聊天页只允许返回或等待", false);

            case "other_page":
                // WeChat can be left on any page by the user (通讯录/发现/我/设置/朋友圈...).
                // The agent recovers by pressing back or tapping the bottom "微信"/"通讯录" tab.
                if ("back".equals(d.action)) return Verdict.allow("返回上一级");
                if ("tap".equals(d.action) && isNavTab(label)) return Verdict.allow("点底部导航「" + label + "」回微信");
                if ("wait".equals(d.action)) return Verdict.allow("等待界面稳定");
                return Verdict.deny("其它页面只允许 back 或点底部「微信」「通讯录」，不能点「" + d.targetText + "」", false);

            case "starting":
                if ("wait".equals(d.action)) return Verdict.allow("等待微信打开");
                return Verdict.deny("微信仍在启动，只能 wait", false);

            case "login_or_security":
                return Verdict.deny("微信出现登录失效、验证码或账号安全提示，停下", true);

            case "unknown":
                if ("wait".equals(d.action)) return Verdict.allow("等待未知过渡界面");
                return Verdict.deny("无法识别当前微信界面，不能点击", false);

            default:
                return Verdict.deny("当前屏幕类型「" + obs + "」不在微信找联系人阶段允许范围", false);
        }
    }

    // ------------------------------------------------------------ OPEN_MORE

    private static Verdict evaluateOpenMore(AgentDecision d, State st, int nodeCount) {
        Contact c = st.contact;
        String obs = d.observed;
        String label = clean(d.targetText);
        if ("chat".equals(obs)) {
            if (!titleMatches(c, d.chatTitle)) {
                if ("back".equals(d.action)) return Verdict.allow("离开不是目标的聊天");
                if ("wait".equals(d.action)) return Verdict.allow("核对聊天标题");
                return Verdict.deny("聊天标题与目标不一致，只能返回或等待", false);
            }
            if ("tap".equals(d.action) && isPlus(label)) return Verdict.allow("聊天页点右下角『+』");
            if ("wait".equals(d.action)) return Verdict.allow("等待聊天页稳定");
            return Verdict.deny("聊天页只允许点右下角『+』，当前想点「" + d.targetText + "」", false);
        }
        if ("more_panel".equals(obs)) {
            if ("tap".equals(d.action) && isVideo(label)) {
                if (!st.allowDial) {
                    Verdict v = Verdict.deny("演练：已定位『视频通话』入口，本次没有真正拨出", false);
                    v.dryRunBlocked = true;
                    return v;
                }
                return Verdict.allow("点面板上的『视频通话』打开通话方式选择");
            }
            if ("tap".equals(d.action) && isVoice(label)) {
                // 微信的“+”面板里没有“语音通话”这个图标；这个目标只可能来自已经弹出的通话方式
                // 选择面板（它浮在“+”面板上面，模型有时仍把整屏归类为 more_panel）。
                if (!MODE_VOICE.equals(st.mode)) {
                    return Verdict.deny("当前是打视频，不能点『语音通话』", true);
                }
                if (!st.allowDial) {
                    Verdict v = Verdict.deny("演练：已定位通话方式选择面板，本次没有真正拨出", false);
                    v.dryRunBlocked = true;
                    return v;
                }
                return Verdict.allow("点通话方式面板里的『语音通话』（用户已在界面确认）");
            }
            if ("wait".equals(d.action)) return Verdict.allow("等待功能面板稳定");
            if ("tap".equals(d.action)) {
                if (isForbiddenPanelAction(label)) return Verdict.deny("功能面板里的「" + d.targetText + "」属于禁止入口", true);
            }
            return Verdict.deny("功能面板只允许点『视频通话』，当前想点「" + d.targetText + "」", false);
        }
        if ("call_sheet".equals(obs)) {
            return evaluateCallSheet(d, st);
        }
        if ("starting".equals(obs) || "unknown".equals(obs)) {
            if ("wait".equals(d.action)) return Verdict.allow("等待界面稳定");
        }
        if ("login_or_security".equals(obs)) {
            return Verdict.deny("微信出现登录失效、验证码或账号安全提示，停下", true);
        }
        return Verdict.deny("打开更多面板阶段出现了不允许的界面「" + obs + "」", true);
    }

    // ------------------------------------------------------------ CALL_SHEET

    /**
     * The bottom sheet WeChat shows after tapping the "视频通话" icon in the "+" panel. It has
     * two rows with the same labels as the call types: 视频通话 (camera) and 语音通话 (phone),
     * plus 取消. Only the row matching the confirmed mode may be tapped.
     */
    private static Verdict evaluateCallSheet(AgentDecision d, State st) {
        String obs = d.observed;
        String label = clean(d.targetText);
        // 选择面板浮在“+”面板上面，加号面板的图标仍然可见；模型有时会把整屏仍归类为
        // more_panel。两个标签都按“选择面板”的规则处理，避免误判。
        if ("call_sheet".equals(obs) || "more_panel".equals(obs)) {
            if ("wait".equals(d.action)) return Verdict.allow("等待选择面板稳定");
            if ("tap".equals(d.action)) {
                boolean voice = MODE_VOICE.equals(st.mode);
                if (voice && isVoice(label)) return Verdict.allow("点『语音通话』（用户已在界面确认）");
                if (!voice && isVideo(label)) return Verdict.allow("点『视频通话』（用户已在界面确认）");
                if (label.equals("取消") || label.contains("取消")) return Verdict.deny("不能点取消", false);
                if (isVoice(label) || isVideo(label)) {
                    return Verdict.deny("当前是" + (voice ? "语音" : "视频") + "模式，只能点对应的那一个选项，不能点「"
                            + d.targetText + "」", true);
                }
                return Verdict.deny("当前是" + (voice ? "语音" : "视频") + "模式，只能点对应的那一个选项，不能点「"
                        + d.targetText + "」", false);
            }
            return Verdict.deny("通话方式选择面板只允许点选中的那一种通话", false);
        }
        if ("permission_dialog".equals(obs)) {
            return Verdict.deny("系统权限弹窗挡住了通话，需要先授权", true);
        }
        if ("login_or_security".equals(obs)) {
            return Verdict.deny("微信出现登录失效、验证码或账号安全提示，停下", true);
        }
        if ("wait".equals(d.action) && ("starting".equals(obs) || "unknown".equals(obs)
                || "chat".equals(obs) || "more_panel".equals(obs))) {
            return Verdict.allow("等待通话方式选择面板出现");
        }
        return Verdict.deny("还没看到通话方式选择面板（" + obs + "），只能 wait", false);
    }

    // ------------------------------------------------------------ VERIFY_CALL

    private static Verdict evaluateVerify(AgentDecision d, State st) {
        if ("call_page".equals(d.observed)) {
            // Handled by the engine: success is decided from the re-observed screen.
            return Verdict.deny("已观察到呼叫页，由引擎复验结束", false);
        }
        if ("permission_dialog".equals(d.observed)) {
            return Verdict.deny("系统权限弹窗挡住了通话，需要先授权", true);
        }
        if ("login_or_security".equals(d.observed)) {
            return Verdict.deny("微信出现登录失效、验证码或账号安全提示，停下", true);
        }
        // 刚才那一下可能没生效，选择面板还停在屏幕上：允许再点一次与模式相符的那一项。
        if (("call_sheet".equals(d.observed) || "more_panel".equals(d.observed)) && "tap".equals(d.action)) {
            boolean voice = MODE_VOICE.equals(st.mode);
            String label = clean(d.targetText);
            if (voice && isVoice(label)) return Verdict.allow("选择面板还在，再点一次『语音通话』");
            if (!voice && isVideo(label)) return Verdict.allow("选择面板还在，再点一次『视频通话』");
        }
        if ("wait".equals(d.action)) return Verdict.allow("等待呼叫页出现（只观察，不再点击）");
        return Verdict.deny("验证呼叫阶段只允许 wait/abort，禁止再点任何按钮", false);
    }

    // ------------------------------------------------------------ helpers

    private static String clean(String s) {
        if (s == null) return "";
        String t = s.replace("\u3000", " ").trim();
        while (t.length() >= 2) {
            char a = t.charAt(0), b = t.charAt(t.length() - 1);
            boolean qa = a == '"' || a == '\'' || a == '“' || a == '‘' || a == '「' || a == '『' || a == '《';
            boolean qb = b == '"' || b == '\'' || b == '”' || b == '’' || b == '」' || b == '』' || b == '》';
            if (qa && qb) t = t.substring(1, t.length() - 1).trim();
            else break;
        }
        return t.replace(" ", "");
    }

    static boolean isSearch(String label) {
        String s = clean(label);
        return s.equals("搜索") || s.equals("搜索图标") || s.equals("放大镜") || s.equals("搜索框")
                || s.equals("搜一搜") || s.equals("搜索本地或网络结果") || s.equals("顶部搜索框");
    }

    static boolean isPaste(String label) {
        String s = clean(label);
        return s.equals("粘贴") || s.equals("粘贴文本") || s.equals("Paste");
    }

    static boolean isClearSearch(String label) {
        String s = clean(label);
        return s.contains("清除") || s.contains("清空") || s.equals("×") || s.equals("✕") || s.equals("X") || s.equals("x");
    }

    static boolean isSendMessage(String label) {
        return clean(label).equals("发消息");
    }

    static boolean isPlus(String label) {
        String s = clean(label);
        return s.equals("+") || s.equals("＋") || s.equals("加号") || s.equals("更多") || s.equals("更多功能");
    }

    static boolean isVideo(String label) {
        return clean(label).equals("视频通话");
    }

    static boolean isVoice(String label) {
        String s = clean(label);
        return s.equals("语音通话") || s.equals("语音聊天");
    }

    static boolean isNavTab(String label) {
        String s = clean(label);
        return s.equals("微信") || s.equals("通讯录") || s.equals("聊天") || s.equals("消息");
    }

    static boolean isForbiddenPanelAction(String label) {
        String s = clean(label);
        String[] bad = {"红包", "转账", "位置", "语音输入", "收藏", "相册", "拍摄", "照片", "文件", "卡券", "名片", "音乐"};
        for (String b : bad) if (s.contains(b)) return true;
        return false;
    }

    static boolean isContactLabel(String label, Contact c) {
        return c != null && isExactContact(label, c);
    }

    static boolean isExactContact(String label, Contact c) {
        if (c == null) return false;
        String l = clean(label);
        String want = clean(c.wechatName);
        return !want.isEmpty() && l.equals(want);
    }

    static boolean titleMatches(Contact c, String title) {
        return c != null && !c.wechatName.trim().isEmpty() && title != null
                && title.trim().equals(c.wechatName.trim());
    }
}
