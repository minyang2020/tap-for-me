# 帮我点手机（TapForMe）· 实现与真机验证状态

更新时间：2026-12-31（Asia/Shanghai）  
版本：0.1.0 原型  
验证环境：Xiaomi Mi 10 Pro（`cmi`），Android 13 / SDK 33，屏幕 1080×2340，density 440；微信 8.0.81、滴滴 8.1.4。模型：火山方舟 Agent Plan `glm-5.3-flash`。

> **当前结论**：微信视频技能已在真机上跑到「视频通话」按钮前，由外置策略层安全停下（`dry_run_ready`），默认不会真的拨出。滴滴打车仍是占位，不会叫车或下单。项目刚完成面向开源的品牌更名，本文记录真机验证证据、已知缺口和调试方法。

## 项目更名与开源整理（2026-12-31）

- 原暂名“妈妈叫车小助手 / 妈妈助手 / mom-taxi-agent”改为 **帮我点手机 / TapForMe**，项目目录改为 `tap-for-me`。名字更通俗，也不限定在打车或“妈妈”这一种使用场景。
- Java 包名与 Android namespace：`com.tapforme.assistant`。源码位于 `android/app/src/main/java/com/tapforme/assistant/`，调试探针位于 `android/app/src/debug/java/com/tapforme/assistant/`。
- `applicationId` **暂时保留 `com.momhelper`**，用于原型阶段覆盖升级并保留已加密的 API Key 与联系人。仅用于旧数据兼容的内部标识也保留：SharedPreferences `mom_prefs`、Keystore alias `mom_helper_llm_key_v1`、通知渠道 `mom_helper_fg`。正式开源发布前应统一迁移为新标识（会涉及旧安装数据迁移或要求重新配置）。
- 调试广播 action：`com.tapforme.assistant.DEBUG_PROBE`；显式组件：`com.momhelper/com.tapforme.assistant.DebugProbeReceiver`（接收器类在新包下，应用 ID 暂未换）。
- 界面、通知、语音文案统一为「帮我点手机」，对使用者的称呼由“妈妈/儿子”改为“长辈/家人”；用户可见的失败提示为“没办成，请找家人帮帮忙。”。
- 开源卫生：`.gitignore` 忽略整个 `artifacts/`、`*.apk`、`*.aab`、`.idea/`、`*.iml`，以及 `local.properties`、`.secrets/`、`*.keystore`；调试签名改为可选环境变量 `TAPFORME_DEBUG_KEYSTORE`，不再硬编码本机路径；`tools/adb_pull_app.js` 从 `ADB` / `ANDROID_HOME` / `PATH` 找 adb，包名可用 `TAPFORME_APPLICATION_ID` 覆盖。已补充 [README.md](README.md) 和 Gradle wrapper（`android/gradlew`、`gradlew.bat`、`gradle/wrapper/`）。
- 已公开在 GitHub：<https://github.com/minyang2020/tap-for-me>（`main` 分支），采用 [MIT License](LICENSE)（© 2026 minyang2020）。

## 已实现

- **常驻小白点**：`TYPE_APPLICATION_OVERLAY`，可拖动、松手贴边并记住位置；点开只有「打车」「视频」两个入口。
- **语音与视觉友好的流程**：选联系人、确认、系统中文 TTS 播报；执行中白点变为红色「停」按钮，失败红点显示「!」；点一下即可取消。
- **微信视频技能（核心已接通）**：
  - 外层阶段机 `FIND_CONTACT → OPEN_MORE → VERIFY_CALL`，每个阶段内是一次受约束的单步 ReAct：截屏 → 模型只输出一个 JSON 决策 → `PolicyEngine` 裁决 → `ActionExecutor` 执行 → 下一步重新截图确认。
  - 微信没有可用的无障碍节点，因此微信内采用**视觉坐标**：模型看到的截图长边缩放到 1560（原图 1080×2340 → 720×1560），坐标以它**实际收到的图片像素**为单位，由 `ActionExecutor` 按截图元数据换算回原始屏幕像素。
  - 仅进入常用联系人中**微信显示名/备注完全一致**的会话；搜索不到、名字不一致或进入别的会话会停下。
  - 搜索框输入使用剪贴板种子 + 手势：写入剪贴板 → 点搜索框 → 长按唤起菜单 → 模型识别到「粘贴」并点击 → 点结果 → 在会话内点「+」→ 定位「视频通话」。
  - 面板中只允许点「视频通话」；模型若想点语音通话、红包/转账、位置、相册等，直接拒绝并失败/停下。
  - 模型不能自己宣布成功（`finish` 被拒绝）；必须由重新截图后识别到 `call_page` 才可能判成功。
- **双重拨号闸门**：`Prefs.isDialGateOpen()` 默认 `false`。即使策略允许点击，`AgentEngine` 也只在 `allowDial && gate` 时执行「视频通话」的点击；否则返回 `dry_run_ready`。**默认就是安全干跑。**
- **失败与取消**：单任务互斥；`cancel` 在当前动作的安全边界生效；模型/策略/执行失败时最多反思重试一次；最多 32 轮、18 个动作、120 秒；对登录/验证弹窗、包切换、非微信界面及时停。
- **本机模型 Key**：`Prefs` 用 Android Keystore AES-GCM 加密保存 API Key；界面可配置端点、模型、Key，可发一条纯文字测试请求。
- **轨迹落盘**：`files/agent/run.json` 记录逐步的截图文件名、模型原始文本、解析出的决策、策略裁决、执行结果、阶段、动作数、耗时和最终结果；调试构建可用广播读取。
- **滴滴**：仅「打车」入口的占位提示，**未接入**。

## 真机验证记录

| 项目 | 结果 | 证据（`artifacts/` 内为本机私有产物，已忽略不提交） |
|---|---|---|
| 最新构建 | 换启动图标与现代化界面后：`assembleDebug` **BUILD SUCCESSFUL in 22s**（33 tasks，4 executed；AGP 8.5.2 / Gradle 8.7 / compileSdk 34 / JDK 21） | `build-ui-02.log`；APK `android/app/build/outputs/apk/debug/app-debug.apk`，470,914 字节（2026-12-31 15:03:13） |
| 安装与包信息 | `adb install -r` 成功；`aapt dump badging` 显示 `application-label:'帮我点手机'`、launchable-activity `com.tapforme.assistant.MainActivity`、package `com.momhelper`、versionName 0.1.0 | 命令输出；界面截图 `app-main-renamed.png` |
| 更名后界面与权限 | 标题「帮我点手机」、新副标题、悬浮窗已开启、无障碍已连接、小白点已运行；白点可见；Key 显示已保存 | `app-main-renamed.png`；`cmd status`：`overlay=true`、`accessibility_enabled=true`、`accessibility_connected=true`、`dot_running=true`、`has_key=true`、`contacts=1`、`dial_gate_open=false`、`agent_running=false` |
| 升级数据保留 | 从旧包 `install -r` 后，原先加密保存的 Key 仍可用（`has_key=true`），测试联系人仍为 1 个 | `cmd status`、`cmd contacts` |
| 更名后微信视频干跑回归 | 联系人「梁（测试）」（微信显示名「梁」）：`status=dry_run_ready`，7 loops / 5 actions；流程 搜索 → 粘贴「梁」→ 点结果 → 识别会话标题一致 → 点「+」→ 定位「视频通话」→ 被演练闸门拦下；**未真正拨出** | `run-rename-dry-01.json` |
| 启动图标与现代化界面 | 原生启动器截图里出现新「帮我点手机」橙底白笑脸图标；设置页品牌头图、带图标按钮、渐变卡片与联系人头像、悬浮菜单打车/视频磁贴、联系人行与确认卡均真机截图目视正常 | `ui-settings-mid-01.png`、`ui-main-final.png`、`ui-panel-new-01.png`、`ui-contacts-new-01.png`、`ui-confirm-new-01.png`、`ui-settings-mid-02.png` |
| 新界面确认 → 微信视频干跑 | 在重装后的最终包上由悬浮确认卡「打视频」真实触发引擎：`status=dry_run_ready`、7 loops / 5 actions；执行期间截图可见微信前台与红色「停」钮；**未真正拨出**（`dial_gate_open=false`） | `ui-running-new-01.png`、`run-ui-new-01.json` |
| 点红色「停」钮取消 | 再次由确认卡启动后约 2.8 s 点击红点「停」：`status=cancelled`、`actions=0`、`loops=1`、`error=用户点了停止`；随后截图白点已恢复正常头像、微信面板上显示“正在停下…”，没有通话 | `run-cancel-ui-01.json`、`ui-after-cancel-new-01.png` |
| 更早的微信干跑 | 在更名前同一套逻辑跑到 `dry_run_ready`：7 loops / 5 actions，约 22.5 s；面板有「视频通话」且候选按钮坐标为测试截图 720×1560 下的 `[446,1078]` | `run-dry-05.json`；步骤截图 `trace-05-step-001/004/006/007.jpg`（更名后未重新拉取命名空间下的逐步截图） |
| 模型视觉决策探针 | debug `ask` 在主屏幕返回正确 JSON 动作（点开桌面文件夹），一次请求 3.552 s，tokens 5190 / 87 / 20（prompt / completion / reasoning） | `probe-home/latest_decision.json` 等早期探针输出 |
| 取消路径 | 更名前广播 `cancel` 与更名后点界面红色「停」钮均已验证：最终 `status=cancelled`、`actions=0`、`loops=1`，error 记录为用户停止；未产生真实外部动作 | 更名前 dry-run 调试记录；更名后界面取消见 `run-cancel-ui-01.json` |
| 中文 TTS | 更名前：manifest 增加 `TTS_SERVICE` 查询后，logcat 出现 `TTS ready, langResult=0 engine=com.xiaomi.mibrain.speech`，`cmd speak` 触发系统 TTS 与音频输出；未做人耳听音验收。更名后只发过一次 `speak`，adb shell 拆词导致日志仅记到首字，**不能据此判定复验通过**；manifest 查询保留 | 更名前 logcat 记录、`app-main-tts.png` |
| 安全边界实测 | 策略在默认闸门关闭时不会把「视频通话」点击交给执行器；`run-rename-dry-01.json` 的该步记录为演练拦截，联系人和会话未出现真实通话 | `run-rename-dry-01.json` |

## 尚未验证 / 明确没做

- **真实拨出**：没有做过真人拨出验收；`VERIFY_CALL` 里 `call_page` 的成功判定、通话中失败提示与挂断界面处理都未在真实拨出后验证。开启 `setdial` 并拨给可接听的安全测试联系人之前，需要用户明确同意。
- **滴滴打车**：菜单入口仅占位；未加载过完整叫车流程，也不会下单/支付。设备上的滴滴还停在首次启动的《协议与规则》同意页；未代用户同意协议或登录。
- **其他微信版本/机型**：只在微信 8.0.81 + 上述小米机型上实测；微信更新可能改变按钮位置、面板或页面文案，届时可能安全失败。
- **TTS 听感与无障碍提示**：引擎绑定和输出有日志证据，但没有真人听音；TTS 依赖设备中文引擎。
- **发布就绪**：许可证已采用 MIT；但还没有 release 签名构建、自动化测试/CI；debug 探针只在 debug 构建，正式发布前应审计/移除；`applicationId` 与内部 legacy 标识尚待迁移。
- 更名后的逐步截图文件名在 `run-rename-dry-01.json` 中有记录，但本次只从设备拉取了 `run.json` 做核对。

## 关键文件

- `android/app/src/main/java/com/tapforme/assistant/AgentEngine.java` — 阶段机、单步循环、复验、取消、轨迹。
- `android/app/src/main/java/com/tapforme/assistant/PolicyEngine.java` — 动作白名单、阶段规则、演练拦截。
- `android/app/src/main/java/com/tapforme/assistant/AgentPrompt.java`、`AgentDecision.java` — 提示词与严格 JSON 解析（截图像素坐标制）。
- `android/app/src/main/java/com/tapforme/assistant/ActionExecutor.java` — 无障碍手势、剪贴板、粘贴辅助。
- `android/app/src/main/java/com/tapforme/assistant/ScreenSnapshot.java` — 无障碍树 + 截图 + 编号标注。
- `android/app/src/main/java/com/tapforme/assistant/ArkClient.java` — HTTPS 直连模型客户端（不打日志输出 Key）。
- `android/app/src/main/java/com/tapforme/assistant/FloatingDotService.java` — 悬浮点、菜单、确认与播报。
- `android/app/src/main/java/com/tapforme/assistant/HelperAccessibilityService.java`、`MainActivity.java`、`Prefs.java`、`Contact.java`、`TtsSpeaker.java`、`Ui.java`。
- `android/app/src/debug/java/com/tapforme/assistant/DebugProbeReceiver.java` — 仅 debug 的广播探针。
- `tools/adb_pull_app.js` — 从 debug 应用私有目录拉文件（二进制安全）。
- `README.md` — 使用、构建、隐私与开源待办；`AGENT-DESIGN.md` / `MVP-PRD.md` / `PLAN-v0.2.md` 为早期设计文档。

## 维护者调试命令

以下命令会操作真机/真实微信账号，仅用于授权的测试设备。普通配置请用 App 界面；不要覆盖或关闭设备上已有的其他无障碍服务。

```powershell
$adb = 'adb'   # 或完整路径
$serial = '<device-serial>'
$action = 'com.tapforme.assistant.DEBUG_PROBE'
$component = 'com.momhelper/com.tapforme.assistant.DebugProbeReceiver'

# 状态 / 最近一次任务
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd status
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd result

# 测试联系人（仅安全测试目标）
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd addcontact --es nickname '测试' --es wechat '测试联系人'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd clearcontacts

# 启动悬浮点 / 微信视频干跑 / 取消
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd startdot
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd run_video --es contact '测试'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd cancel

# 真实拨号闸门（默认 false；只有明确要对安全测试联系人做真实拨出验证时才打开）
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd setdial --ez on false
```

从应用私有目录拉取轨迹（二进制安全；需要 debug 构建且 adb 可用 `run-as`）：

```powershell
$env:ADB = (Get-Command adb).Source
node tools/adb_pull_app.js $serial files/agent/run.json .\run-rename-dry-01.json
```

构建（仓库根目录；本机需 JDK 17+、Android SDK Platform 34，`ANDROID_HOME` 指向 SDK；本机构建还可用本地 Gradle 8.7 替代 wrapper）：

```powershell
cd android
.\gradlew.bat assembleDebug --console=plain
```

可选环境变量：`TAPFORME_DEBUG_KEYSTORE` 指向自己的调试 keystore（另有 `TAPFORME_DEBUG_STORE_PASSWORD`、`TAPFORME_DEBUG_KEY_ALIAS`、`TAPFORME_DEBUG_KEY_PASSWORD`）；不设置时使用 AGP 默认 debug keystore。不要提交任何 keystore、`local.properties`、`artifacts/` 或 `.secrets/`。

重装后 MIUI 可能重置悬浮窗/无障碍授权：在系统设置中重新开启即可，空间不足或 MIUI 优化策略有时需要再试一次。微信自动化在每次运行时都要求先由使用者从联系人中选中并确认；默认干跑在真正拨出前停下。
