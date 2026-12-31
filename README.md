<p align="center">
  <img src="logo/tapforme-lockup-horizontal.png" alt="TapForMe · 帮我点手机" width="780">
</p>

# 帮我点手机 · TapForMe

一个给长辈用的安卓小助手：屏幕上常驻一个圆形的小白点，点开后是几个一眼能认的大按钮——**打视频、打语音、打车**，还可以**按住说话**。选好联系人、确认之后，由手机上的智能体看屏幕、一步步点进微信，把视频或语音通话拨出去。

英文名 **TapForMe** 就是“替我点一下”。

仓库地址：<https://github.com/minyang2020/tap-for-me>（公开源码，采用 MIT License）。最新安装包见 [Releases](https://github.com/minyang2020/tap-for-me/releases)。

> **项目状态：稳定版是 0.3.0；另有 v0.4.0-preview 测试版（GitHub Pre-release，未真机验收，请勿当正式版使用）。** 真机上已实测：微信视频与语音通话都能从确认卡一路拨出，也能在非微信/错误聊天/搜索框残留旧词时自动恢复；v0.2.1 修复了搜索框旧文字叠加，v0.3.0 去掉了小白点白边并把语音改成“按住说话、松开结束”。v0.3.0 的改动只经过编译与代码复核，还没有真机验收。**v0.4.0-preview（测试版）** 在「家人设置 → 通用 Agent（实验）」里加入目标驱动的新引擎：模型自己决定步骤，不再走通话阶段机；默认只演练；同时新增「运行日志」页，手机上的步骤截图自动只保留最近 4 张。滴滴打车入口仍是占位，不会叫车或下单。详见 [STATUS.md](STATUS.md)。

## 品牌标识

三套标识由剪映生成，合起来是一套完整的品牌组：暖橙渐变里一颗微笑的小白点，外面荡开两圈涟漪，像一次轻轻的点击。

| 主图标（A） | 横版组合（B） | 单色线稿（C） |
| :---: | :---: | :---: |
| <img src="logo/tapforme-icon-1024.png" width="120" alt="主图标：暖橙圆角方形里的微笑小白点和两圈涟漪"> | <img src="logo/tapforme-lockup-horizontal.png" width="280" alt="TapForMe 帮我点手机 横版组合"> | <img src="logo/tapforme-mark-mono.png" width="120" alt="暖橙线条的单色线稿徽标"> |
| `logo/tapforme-icon-1024.png` | `logo/tapforme-lockup-horizontal.png` | `logo/tapforme-mark-mono.png` |

- **A 做主 Logo**：已接入 Android 启动图标（含圆形版本）、首页与浮层头部、在线更新页；`logo/tapforme-icon-512.png` 可用于 GitHub 头像等场景。
- **B 做横版组合**：放在本页页眉；深暖棕文字配透明底，适合浅色背景，不直接放在深色底上。
- **C 做单色小徽标**：暖橙线条透明底，深浅背景与极小尺寸都能用；另提供 256px 的 `logo/tapforme-mark-mono-256.png`。

完整文件清单、尺寸与使用注意见 [logo/README.md](logo/README.md)。

### 应用内图标与视觉

界面按 `design/` 里的设计稿实现：暖橙 / 青绿双主色、白底圆角卡片、渐变主按钮、统一的可着色矢量图标（`res/drawable/ic_*.xml`，无第三方图标库）。点开小白点后的主面板是三张渐变磁贴（打视频 / 打语音 / 打车）加一条“按住说话”的青绿长按钮；确认卡用颜色区分——绿色是打视频、蓝色是打语音。

## v0.4.0-preview（测试版）：通用手机 Agent（实验）

这是一次方向性尝试：**不再写死先点哪里、再点哪里**。新引擎 `PhoneAgentEngine` 每一轮只做：

> 截图 + 无障碍节点 → 把目标、最近历史和当前屏幕交给模型 → 模型从 12 个工具里选一个 → `ReActPolicy` 安全裁决 → 执行 → 重新看屏幕。

模型自己决定点哪里、长按什么、怎么滑、输错后要不要返回重来、是否记笔记、什么时候问用户、什么时候算完成。旧的微信通话阶段机仍保留给已发布的小白点通话入口；新引擎目前是**独立实验入口**，还没有接替打车磁贴或自动进入滴滴小程序。

- **入口**：家人设置 → 更多 →「通用 Agent（实验）」→ 写一句目标 →「开始试」。运行中小白点变红 X，点一下即停。
- **工具**：`tap`、`long_press`、`type`（剪贴板 + 点输入框 + 长按弹编辑菜单，粘贴由模型下一步自己点）、`swipe`（四向或精确 from/to）、`back`、`wait`、`open_app`（仅微信）、`note`、`ask_user`、`tap_confirmed`、`finish`、`abort`。
- **安全闸门默认关闭**：演练模式只做可逆操作；遇到 `tap_confirmed`（叫车、下单、确认用车、发起通话、发送、删除等）立即返回 `dry_run_ready`。在实验页打开「允许执行需要确认的操作」后，每次仍会弹确认卡，必须用户亲手点「确认」才执行那一次点击。
- **永久禁止，确认也不能放行**：支付、付款、密码、验证码、免密/自动扣费/月付、借钱理财、转账红包充值提现、绑卡解绑、注销/退出登录、授权、同意协议、安装卸载、改系统设置、清除数据、发消息/删除好友等；命中即停。只允许操作微信；系统权限、安装器、安全/设置页面直接停。
- **边界与限制**：确认卡上的 `summary` 是模型对当前这一步的概括，程序还不会独立核对订单金额或按钮语义；`finish` 是模型根据截图自报完成，没有旧的阶段机那种代码级成功判定。`ask_user` 会提问并结束本轮，不会自动续跑。因此这是实验预览，**不是可交付给长辈下单的完成品**。
- **运行日志与截图清理**：家人设置 → 更多 →「运行日志」能看到它做了什么、结果怎样（最近 120 条，每条只有时间、级别和一句大白话，不记录输入的文字/密码/API Key）；页面顶部显示当前截图数量与占用，可一键清理。每次运行/启动时会自动只保留本应用最近 4 张步骤截图，多余的和残留临时文件会删掉；只动本应用私有目录，不会碰手机相册。

架构、工具契约、红线、调试探针和 74 项策略测试见 [docs/PHONE-AGENT-REACT-v0.4-preview.md](docs/PHONE-AGENT-REACT-v0.4-preview.md)。

## 现在能做什么（0.3.0）

- **常驻小白点**：悬浮在其他应用上，可拖动、松手贴边并记住位置；默认 **60dp**，可在「小白点外观」里用滑杆调成 **44–88dp**，改完立刻生效。
- **圆形、无白边**：默认显示圆形品牌 Logo（`DotIcon.logoCircle` 放大裁切，橙色填满圆、没有白环）；也可以换成自己相册里的图片——支持 JPG / PNG / WebP、不超过 10 MB，拖动和缩放后裁成圆形保存，只存在本机。
- **长按收起**：按住小白点约 0.55 秒会震动并把它收起（Toast 提示、语音“好的，小白点收起来了。”）；想再用时从桌面打开「帮我点手机」点「打开小白点」即可。
- **按住说话**：主面板底部是“按住 说话”。按住不放开始听，按钮下方实时显示**已说时长**（`正在听… 00:05`）和引擎返回的**部分识别文字**；松开手指才结束，随后依次显示「正在识别您说的话…」→「正在理解您说的话…」（并显示“听到了：…”），不会在你还想说话时自动截断（上限 60 秒，过短会提示“说话时间太短”）。
- **语音解析**：系统 `SpeechRecognizer`（这台小米手机上实测走 `com.xiaomi.mibrain.speech/.asr.AsrService`）→ 现有大模型结合常用联系人名单纠错，输出受限 JSON（`video_call` / `voice_call` / `taxi` / `unknown` + 联系人 id + 置信度）→ App 本地再校验白名单与联系人存在；拿不准就追问，不猜着执行。模型只解析，不拨出。
- **打视频 / 打语音**：语音或点击选好联系人后弹出确认卡（“给 X 打微信视频，对吗？”/“给 X 打微信语音，对吗？”），点下确认按钮才真正执行。
- **微信通话技能**：自动打开微信，从首页或其它页面回到搜索，搜索并进入微信显示名完全一致的会话；点「+」→ 面板上的「视频通话」→ 在弹出的选择条里按模式点「视频通话」或「语音通话」→ 重新截图看到通话页才算成功。手机已经停在目标聊天页时也能接着走。
- **失败会自己找回来**：微信不在最前面时重新切回微信（最多 3 次）；进错聊天自动返回、不发送任何内容；搜索框残留旧文字时先点“清除”再输入，且粘贴过一次后不再重复输入。
- **显眼的停止与失败反馈**：执行中（以及听你说话时）白点变成红色圆形，中间是一个白色 **X**，点一下即取消；失败显示红色「!」并语音播报。
- **9 个页面**：长辈首页（MainActivity）、家人设置（SettingsActivity）、大模型设置（ModelSettingsActivity）、常用联系人（ContactsActivity）、添加/修改联系人（ContactEditActivity）、关于与当前能力（AboutActivity）、小白点外观（DotAppearanceActivity）、调整图片（CropActivity）、在线更新（UpdateActivity）。
- **大模型服务商预设**：DeepSeek 官方（新装默认）、火山方舟 Agent Plan（唯一真机实测过的预设）、通义千问、智谱 BigModel、Kimi、硅基流动、OpenAI、Google Gemini，以及自定义 OpenAI 兼容接口。每家各自保存 Key、模型与端点，互不覆盖；除火山方舟外其余预设未逐一实测，模型名可以手改。
- **在线更新**：家人设置 → 更多 → 在线更新。从 GitHub Releases 查最新版、下载 APK，校验包名 / 签名一致 / 版本号更大后交给系统安装器；首次安装需要允许“安装未知应用”。下载安装的端到端链路尚未真机走完。
- **机上加密的模型 Key**：API Key 用 Android Keystore（AES-GCM）保存在本机，不回显、不入日志；旧的单服务商配置会自动迁移为火山方舟并保留原 Key。

## 安全边界（不是靠提示词“拜托模型别乱来”）

每一轮循环是：截屏 + 无障碍树 → 云端模型只提议一个 JSON 动作 → **外置 `PolicyEngine` 裁决** → `ActionExecutor` 用无障碍手势执行 → 重新截屏确认状态是否真的变了。

- **只在微信前台时动作**：当前通话技能只允许 `com.tencent.mm` 在前台时操作；不在微信时只做“切回微信”这一件事，超过 3 次即停。
- **只走固定阶段**：`FIND_CONTACT → OPEN_MORE → CALL_SHEET → VERIFY_CALL`。模型说“完成了”不算数，必须重新截图识别到通话页才算成功；语音模式看到视频通话页会判失败，反之亦然。
- **只进配置的那个人**：搜索结果、聊天标题必须与配置的微信显示名完全一致；进了别的聊天会自动返回，不点输入框、不发消息。
- **不做的事情**：不点聊天输入框、不发消息、不点红包/转账/位置/相册等面板按钮、不自动挂断。面板里只允许点「视频通话」图标，弹出的选择条里只允许按本次模式点「视频通话」或「语音通话」。
- **确认为先**：任何通话都要先经过联系人选择和确认卡按钮；语音识别解析出的意图不能绕过确认卡。
- **拨号闸门**：`Prefs.isDialGateOpen()` 自 0.2.0 起默认 `true`（确认后真正拨出）；调试构建可用 `setdial --ez on false` 关掉它做演练（停在点击前，返回 `dry_run_ready`）。
- **有上限**：最多 32 轮 / 18 个动作 / 120 秒；单任务互斥；可随时取消；按住说话最长 60 秒、识别结果最多等 9 秒。
- **留痕可查**：每一步截图、模型原文、策略裁决、坐标与执行结果写入应用私有目录的 `files/agent/run.json`。

更完整的设计与风险讨论见 [PLAN-v0.2.md](PLAN-v0.2.md)、[AGENT-DESIGN.md](AGENT-DESIGN.md) 和 [MVP-PRD.md](MVP-PRD.md)；页面拆分与界面规格见 [docs/PRD-页面拆分-v0.3.md](docs/PRD-页面拆分-v0.3.md) 与 [design/README.md](design/README.md)。早期文档中的“妈妈/儿子”是贯穿的使用场景，当前实际实现以 [STATUS.md](STATUS.md) 为准。

## 工程结构

```text
android/                             纯 Java + Android 平台 API，无第三方运行时依赖
  app/src/main/java/com/tapforme/assistant/
    MainActivity.java                 长辈首页：准备进度、开始使用、进行中状态与停止
    SettingsActivity.java             家人设置：准备清单、小白点外观、在线更新、关于
    ModelSettingsActivity.java        大模型设置：服务商预设、独立 Key/模型/端点、保存并测试
    ContactsActivity.java             常用联系人（最多 8 位）
    ContactEditActivity.java          添加 / 修改 / 删除联系人
    AboutActivity.java                关于与当前能力、隐私说明
    DotAppearanceActivity.java        小白点外观：默认 Logo / 相册图片、大小滑杆
    CropActivity.java                 图片拖动、缩放、圆形裁剪并保存 512px
    UpdateActivity.java               在线更新页：检查、下载、安装
    FloatingDotService.java           小白点悬浮窗：长按收起、主面板、确认卡、按住说话、结果播报
    VoiceCommandParser.java           语音文字 → 大模型纠错解析 → 本地校验
    AgentEngine.java                  阶段机 + 每阶段一步 ReAct + 自动恢复 + 轨迹落盘
    PolicyEngine.java                 动作白名单、阶段规则、模式校验、拨号闸门
    AgentPrompt.java / AgentDecision.java  提示词与严格 JSON 解析
    ScreenSnapshot.java               无障碍树 + 截图 + 编号标注
    ActionExecutor.java               手势、剪贴板、粘贴辅助、打开微信
    ArkClient.java                    OpenAI 兼容模型客户端（HTTPS）
    ModelProvider.java                9 个服务商预设
    UpdateManager.java / ApkProvider.java  检查更新、下载校验、安全分享 APK
    DotIcon.java                      圆形 Logo / 自定义图片裁切
    HelperAccessibilityService.java   无障碍服务
    Prefs.java / TtsSpeaker.java / Ui.java / Contact.java
  app/src/debug/                     仅调试构建：adb 可触发的探针广播
tools/adb_pull_app.js               从 debug 应用私有目录二进制安全地拉文件
logo/                               三套品牌标识（A 主图标 / B 横版组合 / C 单色线稿）
docs/                               PRD 页面拆分（v0.1 → v0.3）
design/                             设计稿源文件、渲染脚本与总览图
```

## 构建

要求：JDK 17 及以上、Android SDK（Platform 34）、Gradle 8.7（仓库自带 wrapper）。首次构建需要能访问 Google Maven / Maven Central。

```bash
cd android
./gradlew assembleDebug
```

Windows 用 `gradlew.bat assembleDebug`。APK 输出在 `android/app/build/outputs/apk/debug/app-debug.apk`。

如果本机 `ANDROID_HOME` 没有配置，可在 `android/local.properties` 写 `sdk.dir=<你的 Android SDK 路径>`（此文件已被忽略）。调试签名默认用 AGP 自动生成的 debug keystore；维护者的多个版本使用同一把调试签名，所以能直接在线覆盖安装。设置环境变量 `TAPFORME_DEBUG_KEYSTORE=<keystore 路径>`（以及可选的 `TAPFORME_DEBUG_STORE_PASSWORD`、`TAPFORME_DEBUG_KEY_ALIAS`、`TAPFORME_DEBUG_KEY_PASSWORD`）即可沿用。**别人的签名不同，在线更新会拒绝安装并提示去 GitHub 下载正式包。** 正式发布请配置自己的 release 签名，不要把任何 keystore 提交到仓库。

## 真机安装与初次配置

1. 安装：从 [Releases](https://github.com/minyang2020/tap-for-me/releases) 下载最新 APK 装到手机；或 `adb install -r android/app/build/outputs/apk/debug/app-debug.apk`。已装旧版的，打开 App →「家人设置」→「在线更新」→「检查更新」→「下载并安装」。
2. 打开「帮我点手机」首页，点「开始准备」进入「家人设置」，按清单逐项完成：悬浮窗权限、无障碍服务（不要关闭设备上已有的其它无障碍服务）、麦克风权限、大模型、常用联系人。都完成后会出现「开始使用」。
3. 大模型：新装默认 DeepSeek 官方，只需填 API Key（模型默认 `deepseek-flash`）；用过旧版的会自动迁移为火山方舟 Agent Plan（`glm-5.3-flash`）。点「保存并测试」会发一条纯文字请求确认连通。
4. 常用联系人：给长辈看的称呼 + 微信里**一字不差的显示名或备注**（用于搜索，必须唯一可辨认），最多 8 位。
5. 点「开始使用」或首页「打开小白点」，屏幕上出现圆形小白点；长按可收起。

依赖：系统有可用的中文 TTS 引擎与语音识别服务（小米 Mi 10 Pro / Android 13 上为 `com.xiaomi.mibrain.speech`）；微信 8.0.81 上做过真机验证。

## 调试与验证

调试功能只存在于 debug 构建（`src/debug`），不会进入 release。

```powershell
$adb = 'adb'
$serial = '<device-serial>'
$action = 'com.tapforme.assistant.DEBUG_PROBE'
$component = 'com.momhelper/com.tapforme.assistant.DebugProbeReceiver'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd status
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd result
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd addcontact --es nickname '测试' --es wechat '测试联系人'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd run_video --es contact '测试'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd run_voice --es contact '测试'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd voice_parse --es text '给两姐打个语音'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd setdotsize --ei dp 72
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd setdial --ez on false
```

`run_video` / `run_voice` 会真实触发引擎；只有在安全测试联系人明确可接听时才可开着闸门跑。`setdial --ez on false` 可关掉拨号闸门做演练。其它探针命令：`asr_info`、`dot_appearance`、`reset_appearance`、`check_update`、`open`（settings/model/contacts/contact_edit/about/appearance/crop/update）。所有调试命令与真机结果记录见 [STATUS.md](STATUS.md)。

`tools/adb_pull_app.js` 用于从 debug 应用私有目录拉取截图/轨迹（二进制安全）：

```bash
ADB=adb node tools/adb_pull_app.js <serial> files/agent/run.json ./run.json
```

## 隐私与合规提醒

- 运行时屏幕截图、以及按住说话识别出的文字，会发送到**你配置的云端模型接口**，用于当次决策；应用不另设服务器、不收集统计。语音识别由手机系统的识别服务完成（小米设备上可能使用小爱云端识别），录音本身不保存在 App 里。
- 无障碍自动化属于敏感权限。本项目只用于**自己或获明确授权使用的设备与账号**；不要用来偷窥、欺骗、绕过验证码、自动付款或替他人做未经同意的操作。
- 微信、滴滴等应用的用户协议可能限制自动化操作；平台改版、风险控制、验证码、登录失效都可能让流程停下。停下是设计行为，不要绕过。
- 原型不进入支付、下单、充值或挂断电话；叫车功能尚未实现。请只对信任的家人使用真实拨出。
- `artifacts/` 内是真实设备截图、轨迹和构建日志，可能包含姓名、联系人和本机路径，已被 `.gitignore` 排除，**永远不要提交**。`.secrets/`、`local.properties`、`*.keystore` 同样不得提交。

## 已知缺口

- v0.3.0 的长按说话、去白边、实时计时/识别文字仅编译与代码复核，未真机验收；系统语音引擎是否持续返回部分识别结果、对抬手结束的响应速度需回家实测。
- v0.4-preview 通用 Agent 只完成编译、独立 JVM 策略/解析测试（74 项）和代码复核，**没有真机跑过任何一步**；模型实际能否稳定看懂微信/小程序页面、确认卡流程、取消联动都待实测。
- 通用 Agent 目前只允许微信；`tap_confirmed` 的按钮风险靠模型填写的 `target_text`/节点文字做关键词判断，`summary` 也是模型生成，缺少独立 OCR/订单金额核对；`finish` 没有代码级结果复验；`ask_user` 是终止式提问。旧通话入口仍走阶段机，打车磁贴仍是占位。
- 在线更新的“下载 → 系统安装器安装 → 覆盖升级”未端到端真机走完。
- 滴滴打车是占位入口；微信只验证过 8.0.81 + 小米 Mi 10 Pro；`applicationId` 仍沿用 `com.momhelper` 以保留旧数据；调试探针只在 debug 构建。
- 还没有 release 签名构建、自动化测试/CI。

## 许可证

[MIT License](LICENSE) © 2026 minyang2020。

简单说：可以自由使用、复制、修改、合并、发布、分发、再授权或销售本软件，但需保留版权与许可声明；软件按“原样”提供，不附带任何担保。
