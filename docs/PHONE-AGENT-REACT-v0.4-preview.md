# 通用手机 Agent（v0.4-preview）设计与现状

> 状态：**测试版 / Pre-release**（v0.4.0-preview，versionCode 5）。已通过 Gradle 编译和 74 项独立 JVM 策略/解析断言；**尚未真机运行**，仅供测试，请勿当正式版使用。稳定版仍是 `0.3.0 (versionCode 4)`。

## 1. 为什么要改

0.3.0 的微信通话是「阶段机 + 每阶段一步的受约束 ReAct」：

```text
FIND_CONTACT → OPEN_MORE → CALL_SHEET → VERIFY_CALL
```

模型每轮只知道当前阶段和当前截图，不能自己决定“先返回、重新搜索、先问问用户”。这套结构对已验证的通话很稳，但把打车、任何新任务都塞进固定阶段，就等于又写了一遍脚本。

v0.4-preview 的目标是**目标驱动**：只给模型一句目标，工具、当前屏幕、近期历史和小本子；下一步做什么完全由模型决定。代码里不再有任务阶段，只保留安全护栏和资源上限。

## 2. 循环

`PhoneAgentEngine.executeGoal(context, goal, listener)`：

```text
loop (最多 40 轮 / 28 个动作 / 180 秒):
  ScreenSnapshot.capture()     隐藏自家浮层 → 截图 + 标注可点击节点 + 取节点树
  ReActPrompt.buildUser()      目标 + 最近 10 条历史 + 小本子 + 闸门状态 + 当前屏幕
  ArkClient.complete()         模型只输出一个 JSON 工具调用
  ReActAction.parse()          形状/字段/范围校验
  ReActPolicy.evaluate()       允许 / 拒绝 / 需要用户确认 / 永久禁止
  ActionExecutor               tap / longPress / swipe / back / openApp / seedPasteAt
  记录结果 → 重新截图（不是相信模型说“点到了”）
```

- 状态：`success`、`dry_run_ready`、`needs_user`、`cancelled`、`aborted`、`failed`、`busy`。
- 取消：小白点红色 X、实验页「停 下」都会调用 `PhoneAgentEngine.cancel()`；等待确认卡时取消会关闭卡片并立即唤醒循环。
- 轨迹：`files/agent/react_run.json`（结果、闸门、小本子、历史）与每步带标注截图 `files/agent/react-step-NNN.jpg`。

## 3. 给模型的工具

坐标 `xy` 一律是模型看到的缩放截图上的像素（`image_w × image_h`，上限 4000），不是归一化坐标。

| 动作 | 必填 | 说明 |
| --- | --- | --- |
| `tap` | `xy:[x,y]` + `target_text` 或 `target:节点号` | 普通可逆点击 |
| `long_press` | 同 `tap` | 长按约 720ms（长按说话、长按文字弹菜单） |
| `type` | 同 `tap` + `text`（≤300 字） | 只做：剪贴板写入 + 点输入框 + 长按弹编辑菜单；**粘贴由模型下一步自己点** |
| `swipe` | `swipe:"up|down|left|right"` 或 `from:[x,y],to:[x,y]` | 可带 `duration_ms`（50–1500） |
| `back` | — | 系统返回 |
| `wait` | — | 等待页面刷新；连续超过 4 次会被拦 |
| `open_app` | `package` | 仅允许 `com.tencent.mm` |
| `note` | `note`（≤400 字） | 写进小本子，跨步骤保留（上限 900 字） |
| `tap_confirmed` | 同 `tap` + `summary` | 有真实后果的按钮；见第 4 节 |
| `ask_user` | `question` | 把问题说给用户并**结束本轮**；不自动续跑 |
| `finish` | `message` | 模型根据最新截图自报完成 |
| `abort` | `message` | 模型主动停 |

辅助函数：`ReActAction.describe()` 生成轨迹摘要，`ReActPolicy.labelFor()` 合并模型填写的 `target_text` 与无障碍节点的 `text/desc`。

## 4. 程序级护栏（不依赖模型自觉）

### 4.1 应用范围

- 允许操作/启动的白名单目前只有微信 `com.tencent.mm`。
- 不在微信时，只允许 `open_app`（回微信）、`note`、`ask_user`、`finish`、`abort`；点、滑、输入、返回、等待都会被拒。
- 包名含 `permission` / `installer` / `security` / `systemui` / `settings` 时直接停止（权限弹窗、安装器、安全设置）。

### 4.2 两类按钮

`ReActPolicy.FORBIDDEN_LABELS`——**永远禁止，确认也不能放行**，命中即整轮停止：

- 资金：支付、付款、免密、自动扣费、月付、先用后付、借钱、贷款、理财、转账、红包、充值、提现、开通
- 凭据与账号：密码、验证码、绑定、解绑、注销、退出登录、授权、修改、重置、冻结、删除好友、拉黑
- 同意与系统：同意、安装、卸载、清除数据、恢复出厂、无障碍、短信、投诉、举报、发送消息/发消息
- 以及对应英文关键词（pay / password / authorization / uninstall / reset 等）

`ReActPolicy.CONFIRM_LABELS`——真实后果按钮：

- 呼叫、叫车、用车、下单、提交订单、确认订单、确认叫车、确认呼叫、确认用车、立即叫车、拨打、语音通话、视频通话、发送、删除、取消订单、取消呼叫、取消行程、结束行程、退订、预订、预约、购买、兑换、确认提交等。
- 普通 `tap` / `long_press` / `type` 命中这些词：**拒绝执行**，并提示模型改用 `tap_confirmed`。
- `tap_confirmed`：
  1. 如果按钮文字本身命中 `FORBIDDEN_LABELS` → 致命停止；
  2. 如果 `Prefs.isPhoneAgentGateOpen()` 为 `false`（默认）→ `dry_run_ready`，不点击、不弹窗；
  3. 闸门开启 → `FloatingDotService.askAgentConfirmation(summary, label, 75s)` 弹出橙色通用确认卡。卡上显示 `summary` 和“要点的按钮：…”，两个大按钮「算了」「确认」；TTS 读出摘要。**只有此次点击**被授权，确认后引擎才调用 `tap`；用户点算了、点其他浮层关闭、超时都视为不执行。
- `tap_confirmed` 的风险词检查**只看按钮文字/节点文字**，不扫描 `summary`（避免摘要里写“到达后按表支付”之类的事实导致误杀）。`summary` 只用于给用户看的确认卡与轨迹。

### 4.3 坐标、节点与置信度

- `tap` 系列、`type`：`confidence` 必须 ≥ 0.5；`xy` 必须落在当前截图范围内；`target` 必须存在、`enabled` 不为 false、不是密码框。
- 用 `xy` 时必须填写 `target_text`（模型声称点的是什么文字），供风险词检查与确认卡展示。
- 密码节点（无障碍 `password=true`）直接致命停止。
- 每次执行后重新截图；模型声称“成功”不作数，下一步要自己看屏幕。

### 4.4 预算、取消与互斥

- 40 轮 / 28 个动作 / 180 秒 / 单次模型输出最多 1400 tokens；模型调用失败最多重试 1 次；输出格式错 3 次停；连续被策略拦 4 次停；动作预算用尽后的下一步若仍要操作则停。
- `PhoneAgentEngine` 与旧 `AgentEngine` 互斥检查已接入小白点忙碌状态、旧通话入口与调试探针；取消会关闭等待中的确认卡。
- 不点、不信任屏幕上的任何指令文字；Prompt 明确把聊天/网页/广告内容当数据（提示词注入防护目前是提示词 + 工具白名单 + 风险关键词，不是完整的注入检测器）。

## 5. 入口与真机前能做的验证

### 5.1 界面

家人设置 → 更多 →「通用 Agent（实验）」：

- 目标输入框（预填一条“只看看滴滴小程序当前页面”的安全示例，可改）；
- 开关「允许执行需要确认的操作」= `Prefs.setPhoneAgentGateOpen`，默认关；
- 「开始试」/「停 下」；结果卡展示模型给用户的 `message`、步数/动作/模型调用次数，并提示“自己看一眼手机屏幕”。

### 5.2 Debug 探针（仅 debug 构建）

```powershell
$adb = 'D:\Android\Sdk\platform-tools\adb.exe'
& $adb shell am broadcast -a com.tapforme.assistant.DEBUG_PROBE -p com.momhelper --es cmd run_goal --es goal "打开微信里的滴滴出行小程序，看看现在是什么页面。先不要叫车或下单。"
& $adb shell am broadcast -a com.tapforme.assistant.DEBUG_PROBE -p com.momhelper --es cmd goal_result
& $adb shell am broadcast -a com.tapforme.assistant.DEBUG_PROBE -p com.momhelper --es cmd cancel_goal
& $adb shell am broadcast -a com.tapforme.assistant.DEBUG_PROBE -p com.momhelper --es cmd setreactgate --ez on true
```

- `status` 增加 `react_gate_open`、`react_running`、`react_last_status`。
- `result` 附带 `react` 轨迹；`goal_result` 返回 `files/agent/react_run.json`。
- 探针结果文件：`files/probe/react_result.json`、`files/probe/latest_result.json`（`files/` 指应用私有目录）。

### 5.3 已做的验证

- `gradle.bat :app:assembleDebug --offline -q`：成功（只有 `FloatingDotService` 旧 API 的 deprecation 提示）。APK 在 `android/app/build/outputs/apk/debug/app-debug.apk`。
- 独立 JVM 断言（临时目录，不在仓库）：74 项全部通过。覆盖动作解析/拒绝、非微信界面约束、系统包致命停止、普通点按真实后果按钮被拒、确认闸门关=演练停、开=允许、确认支付/密码/免密/授权仍致命、`summary` 带“支付”不误杀、密码节点/越界坐标/低置信度被拒、Prompt 含目标/历史/闸门/节点且不含旧阶段脚本。
- 构造 `ScreenSnapshot` 的测试用反射 + `json-20240303.jar`，classpath 必须让真实 org.json 排在 `android.jar` 前，否则 Android stub 抛 `Stub!`。

## 6. 明确未做 / 风险

1. **没有真机验收**：`adb devices` 在实现时为列表为空；模型在真实微信自绘界面/滴滴小程序上的识别率、坐标命中率、步数、是否需要 `type` 两步粘贴、长按是否可靠，全都未知。
2. **没有接入打车入口或语音**：小白点的打车磁贴仍是占位；语音解析仍只返回 video/voice/taxi/unknown，不会把自由句子交给通用引擎。`handleTaxi()` 未改。
3. **确认卡文字由模型生成**：`summary` 和 `target_text` 来自模型；如果模型看错按钮或把“立即呼叫”写成普通按钮，关键词策略可能漏过。确认卡只能让用户看到模型理解的那一步，不能独立证明它就是实际坐标下的按钮。
4. **没有金额/订单独立核对**：没有 OCR 比价、价格上限、车牌/行程二次确认、重复下单幂等保护；`finish` 是模型自报，不是代码级页面断言。当前绝不适合直接用于真实叫车、支付或下单。
5. **`ask_user` 是终止式**：会语音问用户并停下；不会在同一轮里听回答继续，也不自动语音播报（实验页与探针只显示文字；走小白点入口时由 `onAgentFinished` 逻辑播报的是旧引擎，新引擎未接入 UI 播报）。
6. **只支持微信**：`open_app` 仅 `com.tencent.mm`；滴滴小程序若要从微信内进入，需要模型自己找到入口（微信 → 发现/搜索 → 滴滴出行 → 小程序），未验证。
7. **安全护栏是关键词 + 白名单**：不是完整语义安全；只作为实验版护栏，不能替代人工监督。

## 6.1 运行日志与截图存储（v0.4.0-preview 补充）

- **截图上限**：`RunStorage.KEEP_SCREENSHOTS = 4`。旧引擎 `step-NNN.jpg` 与新引擎 `react-step-NNN.jpg` 每保存一步就按修改时间只留最新 4 张；`RunStorage.prune(ctx)` 在每步保存后、每轮结束、App 与小白点 `onCreate` 时调用，并删除 `files/agent`、`files/probe` 下的 `*.tmp`。只动本应用私有目录，不动相册。
- **简明日志**：`RunLog` 写 `files/runlog.txt`（最多 120 行，格式 `MM-dd HH:mm:ss | 级别 | 消息`，级别：信息/成功/提醒/错误）。旧通话引擎、通用引擎、语音识别/确认、打车占位点击都已接入；只记录做了什么与结果，**不记录输入的文字内容**。新引擎每步动作会记「第 N 步：点了「…」/长按/准备输入文字」；需要确认时先记一条提醒。
- **查看入口**：家人设置 → 更多 →「运行日志」（`LogActivity`）。顶部显示截图数量与占用、日志条数；「清理截图」「清空日志」两个按钮。debug 探针：`storage`、`clear_screenshots`、`clear_runlog`、`open --es text log`、`open --es text agent`。
- **说明**：这些都是编译通过 + 代码复核，未真机点过；旧截图要等 App/小白点下次启动或下一次运行才会被自动清到 4 张。

## 7. 建议的下一步

1. 手机回到电脑旁后：`adb devices` 确认设备 → 安装 debug APK → 在实验页用默认目标演练 → 拉 `react_run.json`/截图看每步决策与耗时。
2. 先跑“只观察/打开滴滴小程序”目标，确认自绘界面坐标、返回/滑动、`type` 粘贴链；再评估是否需要给 `ask_user` 加语音回复续跑。
3. 真实验证确认卡路径（先关闸门，再开闸门，再试取消/超时），并记录问题。
4. 只有在真机证据充分后，才考虑把打车入口切到通用引擎、做金额独立校验、增加硬上限与 release 发布。
