# 帮我点手机（TapForMe）· 实现与真机验证状态

更新时间：2026-12-31（Asia/Shanghai）  
版本：**0.3.0**（versionCode 4）；上一版 0.2.1（versionCode 3）已发布 GitHub Release。  
验证环境：Xiaomi Mi 10 Pro（`cmi`），Android 13 / SDK 33，屏幕 1080×2340，density 440；微信 8.0.81、滴滴 8.1.4。模型：火山方舟 Agent Plan `glm-5.3-flash`。语音识别：系统 `SpeechRecognizer`，实际服务 `com.xiaomi.mibrain.speech/.asr.AsrService`。

> **当前结论**：真机上已验证——按住/语音解析出的“打视频”“打语音”经确认卡后，微信 8.0.81 能真实拨出，结果状态 `success`；演练闸门关闭时可停在点击前（`dry_run_ready`）；手机不在微信/目标聊天/搜索框有旧词等情况的恢复逻辑已实现。**0.3.0 的改动（去白边、长按说话、实时计时与识别文字）只完成编译与代码复核，尚未真机验收。** 滴滴打车仍是占位。在线更新的下载与安装尚未端到端真机走完。

## 0.3.0 改动（2026-12-31，未经真机）

- **小白点去掉白边**：`DotIcon.circle` 改为纯圆形裁切（无白底圆、无白环）；新增 `DotIcon.logoCircle(ctx,size)` 把品牌圆角方形放大 14% 后圆形裁切，让橙色填满圆。悬浮点、外观页预览、在线更新页品牌圆标均改用新画法；首页大图与设置页缩略图保持原样。
- **语音改为长按说话**：主面板按钮为「按住 说话」，按住开始听、松开才结束；识别中实时显示 `正在听… 00:05` 与引擎返回的部分识别文字；松手后依次显示「正在识别您说的话…」「正在理解您说的话…」，理解阶段显示“听到了：…”。引擎若提前自行结束识别，结果会先保存并提示“听完了，松开即可”，等手指抬起再进入解析。按住不足 0.4 秒且没识别到字会提示“说话时间太短”；最长按住 60 秒；松手后等识别结果最多 9 秒；失败提示卡改为「再说一次」回到主面板（不再是旧的点击即开麦监听卡）。小圆点说话/识别/理解期间保持红色 X（可点取消）。
- 版本：`android/app/build.gradle` versionCode 4 / versionName 0.3.0；`gradle :app:assembleDebug --offline` 成功（仅过时 API 提示）。
- 尚未做的验收：小米语音引擎是否持续回调 `onPartialResults`、`stopListening()` 后多久返回结果、部分识别文字是否清晰；圆形 Logo 在真机悬浮窗上的观感。需在真机上按住说话、观察计时与文字、松手后确认能弹出确认卡。

## 0.2.x 已实现并经真机验证的能力

- **9 个页面按设计稿拆分**：长辈首页、家人设置、大模型设置、常用联系人、添加/修改联系人、关于、小白点外观、调整图片、在线更新。界面采用暖橙/青绿、白底圆角卡片、渐变主按钮与矢量图标。
- **大模型服务商预设**：DeepSeek（默认）/ 火山方舟 Agent Plan（已实测）/ 通义千问 / 智谱 / Kimi / 硅基流动 / OpenAI / Gemini / 自定义接口；每家独立保存 Key、模型、端点；旧版配置自动迁移为火山方舟；Key 仍由 AndroidKeyStore AES-GCM 加密保存。
- **小白点**：圆形 Logo 或用户相册图片（JPG/PNG/WebP ≤10MB，可拖动缩放裁剪为 512px 圆形，仅存本机）；大小 44–88dp 默认 60dp，可滑杆即时调整；长按约 0.55 秒收起（震动 + 提示 + TTS）。
- **浮层美化**：主面板（打视频 / 打语音 / 打车 三张渐变磁贴 + 按住说话）、联系人选择、确认卡（视频绿色、语音蓝色）、语音提示卡、失败卡。
- **微信语音通话**：新增 `voice_call` 意图、`CALL_SHEET` 阶段与模式（`PolicyEngine.MODE_VIDEO/MODE_VOICE`）。路径：聊天页点「+」→ 点面板「视频通话」图标 → 底部选择条里按模式点「视频通话」或「语音通话」→ 复验 `call_page`。选择条浮在面板上时模型可能把它误归类为 `more_panel`，策略已同时接受两种观察；错模式点击为致命错误。真实拨出默认开启（`isDialGateOpen` 默认 true），但必须先点确认卡；debug 可用 `setdial` 关闸门演练。
- **红点文字**：执行中/语音中红色圆形内显示白色「X」，失败显示「!」。
- **自动恢复**：微信不在最前 → 重新打开微信（最多 3 次）；FIND/OPEN_MORE 进入错误聊天 → 自动返回、不发送内容；搜索框已有旧文字 → 先点“清除”再输入，已粘贴过一次后禁止重复输入（防止文字叠加）。
- **语音解析**：系统 ASR → `glm-5.3-flash` 输出 `{intent,contactId,corrected,confidence,reply}` → `VoiceCommandParser.validate` 本地校验意图白名单、联系人在名单内、置信度 ≥0.55；不确定返回 `unknown` 追问；taxi 只提示“打车还在准备中，这次先不叫车。”，不会叫车。
- **在线更新**：`UpdateManager` 调 GitHub Releases latest API，比较版本号，下载到 `files/updates/` 并校验大小；`UpdateManager.verifyApk` 校验包名、签名 SHA-256 与当前安装一致、versionCode 更大；`ApkProvider`（authority `<applicationId>.apkprovider`，非导出）分享给系统安装器；首次需允许安装未知应用。`check_update` 探针已实测能发现 v0.2.1（`available=true`，679,796 字节），下载与安装未实测。
- **发布**：v0.2.1 已提交 `c1f9c67` 并推送；GitHub Release `v0.2.1` 附 `TapForMe-0.2.1.apk`（679,796 字节），本地副本 `artifacts/TapForMe-0.2.1.apk`。

## 真机验证记录（摘录）

| 项目 | 结果 | 证据（`artifacts/` 为本机私有产物，已忽略不提交） |
|---|---|---|
| 语音解析探针 | 「给两姐打个视频」→ `video_call`、联系人命中、`corrected=给梁姐打个视频`、置信度 0.85；「帮我叫个车」→ `taxi`（reply 已固定为占位提示）；「今天天气怎么样」→ `unknown` | `voice_parse` 广播结果 |
| 系统语音识别 | 18:13 真机按住/语音输入「给陈浩打个视频」→ 小米 ASR 返回文字 → 解析 `video_call` 置信度 0.98 → 弹出确认卡 | logcat `TapForMe` |
| 语音通话真实拨出 | `run_voice` 对联系人「闵阳」：`status=success`、loops 3 / actions 1，消息“语音通话已经拨给闵阳了。”；截图显示微信出现语音通话记录 | `artifacts/run-voice-test2.json`、`artifacts/call-voice-ok.png` |
| 视频通话真实拨出 | `run_video` 对「闵阳」：搜索→聊天→+→视频通话→选择条→复验 call_page，`status=success`，消息“视频已经拨给闵阳了。” | `artifacts/run-video-test2.json`、`artifacts/call-video-ok.png` |
| 演练闸门 | `setdial off` 后从搜索页走到视频通话入口前：`status=dry_run_ready`，不拨出 | 当次 run.json |
| 新界面 | 首页（未运行小白点/已运行）、主面板、联系人选择「打语音给谁？」、蓝色语音确认卡均已截图目视正常 | `v2-home.png`、`v2-home2.png`、`v2-panel.png`、`v2-contacts.png`、`v2-confirm-voice.png` |
| 0.2.0 首测失败 → 修复 | 首次 `run_voice` 因通话选择条仍开着、模型把整屏归类 `more_panel` 直接点“语音通话”被策略拒绝而失败；策略/提示词修复后复测通过（见上） | 首次 run.json 与修复后 `run-voice-test2.json` |
| 恢复：进错聊天 | 手动把微信停在联系人「陈浩」(CC) 的聊天页再 `run_video` 闵阳：自动返回成功，但落到带旧搜索词“CC”的页面后，模型反复 type/paste 把文字叠加成“CC......”，循环 16 次后 abort。**已修复**（清空按钮 + 禁止重复输入），**修复后未再真机复测**。 | 当次 run.json 与后续代码 diff |
| 在线更新检查 | 安装 0.2.0 后 `check_update`：`ok=true, available=true, tag=v0.2.1, assetName=TapForMe-0.2.1.apk, assetSize=679796`；发布前为 `error=项目还没有发布版本` | 广播结果 |
| 构建 | 0.2.1：`gradle :app:assembleDebug --offline` 成功，APK 679,796 字节；0.3.0：构建成功（仅 deprecation 提示） | `artifacts/build-v2.log`、`artifacts/build-v3.log` |

## 尚未验证 / 明确没做

- **0.3.0 全部改动未真机验收**：长按说话计时/部分识别文字/松手出结果、圆形无白边悬浮点观感、长按收起、大小滑杆即时生效。
- **在线更新端到端**：下载 → 校验 → 系统安装器确认 → 覆盖升级尚未真机走完；首次需用户授权“安装未知应用”；若签名不同会拒绝安装。
- **恢复逻辑修复后的复测**：搜索框“清除”按钮识别与旧词防叠加只做了代码修改，未真机复测。
- **其它页面截图**：大模型设置、联系人编辑、关于、外观、裁剪、在线更新等页面未逐页截图目视。
- **语音识别效果**：带明显口音的普通话识别准确率未做真人验收；小米 ASR 对 `EXTRA_PARTIAL_RESULTS` 与静音超时参数的支持情况未知。
- **滴滴打车**：入口仅占位，不叫车、不下单、不支付；设备上的滴滴仍停在首次启动的协议同意页，未代用户同意或登录。
- **其它微信版本/机型**：只在微信 8.0.81 + 小米 Mi 10 Pro 实测；微信改版可能让流程安全失败。
- **发布就绪**：仍为 debug 签名包；`applicationId` 沿用 `com.momhelper`（保留旧数据）；调试探针只在 debug 构建；无自动化测试/CI。

## 关键文件

- `android/app/src/main/java/com/tapforme/assistant/AgentEngine.java` — 阶段机、单步循环、复验、自动恢复、取消、轨迹。
- `PolicyEngine.java` — 动作白名单、阶段规则、视频/语音模式校验、拨号闸门。
- `AgentPrompt.java`、`AgentDecision.java` — 提示词与严格 JSON 解析（截图像素坐标制）。
- `FloatingDotService.java` — 悬浮点绘制、长按收起/说话、主面板、确认卡、语音状态与结果、播报。
- `VoiceCommandParser.java` — 语音文字纠错解析与本地校验。
- `DotIcon.java`、`DotAppearanceActivity.java`、`CropActivity.java` — 圆形 Logo/自定义图片、大小、裁剪。
- `ModelSettingsActivity.java`、`ModelProvider.java`、`ArkClient.java`、`Prefs.java` — 服务商预设与模型客户端、加密配置。
- `UpdateManager.java`、`ApkProvider.java`、`UpdateActivity.java` — 在线更新。
- `MainActivity.java`、`SettingsActivity.java`、`ContactsActivity.java`、`ContactEditActivity.java`、`AboutActivity.java`、`Ui.java`、`TtsSpeaker.java`、`HelperAccessibilityService.java`、`ActionExecutor.java`、`ScreenSnapshot.java`。
- `android/app/src/debug/java/com/tapforme/assistant/DebugProbeReceiver.java` — 仅 debug 的广播探针。
- `README.md`、`docs/PRD-页面拆分-v0.3.md`、`design/README.md` — 使用、规格与设计稿。

## 维护者调试命令

以下命令会操作真机/真实微信账号，仅用于授权的测试设备。普通配置请用 App 界面；不要覆盖或关闭设备上已有的其他无障碍服务。重装后需先启动一次 App（`am start -n com.momhelper/com.tapforme.assistant.MainActivity`），否则处于 stopped state 的应用收不到广播。

```powershell
$adb = 'D:\Android\Sdk\platform-tools\adb.exe'
$serial = '<device-serial>'
$action = 'com.tapforme.assistant.DEBUG_PROBE'
$component = 'com.momhelper/com.tapforme.assistant.DebugProbeReceiver'

& $adb -s $serial shell am broadcast -a $action -n $component --es cmd status
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd result
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd startdot
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd voice_parse --es text '给两姐打个语音'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd run_video --es contact '测试'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd run_voice --es contact '测试'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd setdotsize --ei dp 72
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd check_update

# 演练：关掉拨号闸门（默认 true，确认后会真实拨出）
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd setdial --ez on false
```

探针结果写在应用私有目录 `files/probe/latest_result.json`，同时打日志 `TapForMe`；轨迹在 `files/agent/run.json`。可先 `adb shell am start -n com.momhelper/com.tapforme.assistant.MainActivity`，再用 `adb shell screencap -p /sdcard/x.png` + `adb pull` 截图（不要用 PowerShell 重定向，PNG 会损坏）。

构建（本机）：`cd android`；设 `JAVA_HOME=D:\java\jdk-21.0.5`、`ANDROID_HOME=D:\Android\Sdk`、`GRADLE_USER_HOME=D:\workspace\ideas\.gradle-home`、`TAPFORME_DEBUG_KEYSTORE=D:\workspace\ideas\.toolchain\tap-for-me-debug.keystore`；`gradle.bat :app:assembleDebug --offline -q`。不要提交任何 keystore、`local.properties`、`artifacts/` 或 `.secrets/`。
