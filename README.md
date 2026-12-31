<p align="center">
  <img src="logo/tapforme-lockup-horizontal.png" alt="TapForMe · 帮我点手机" width="780">
</p>

# 帮我点手机 · TapForMe

一个给长辈用的安卓小助手：屏幕上常驻一个会笑的小白点，点开后只有「打车」「视频」两件事。选联系人、确认之后，由手机上的智能体看屏幕、一步步点进微信，把视频电话拨出去。

英文名 **TapForMe** 就是“替我点一下”。

仓库地址：<https://github.com/minyang2020/tap-for-me>（公开源码，采用 MIT License）。

> **项目状态：0.1 原型，尚不能当作成品给长辈长期使用。** 已真机验证微信视频流程能走到「视频通话」按钮前并安全停下；真实拨出默认关闭、尚未做真人拨出验收。滴滴打车目前是占位，不会叫车或下单。详见 [STATUS.md](STATUS.md)。

## 品牌标识

三套标识由剪映生成，合起来是一套完整的品牌组：暖橙渐变里一颗微笑的小白点，外面荡开两圈涟漪，像一次轻轻的点击。

| 主图标（A） | 横版组合（B） | 单色线稿（C） |
| :---: | :---: | :---: |
| <img src="logo/tapforme-icon-1024.png" width="120" alt="主图标：暖橙圆角方形里的微笑小白点和两圈涟漪"> | <img src="logo/tapforme-lockup-horizontal.png" width="280" alt="TapForMe 帮我点手机 横版组合"> | <img src="logo/tapforme-mark-mono.png" width="120" alt="暖橙线条的单色线稿徽标"> |
| `logo/tapforme-icon-1024.png` | `logo/tapforme-lockup-horizontal.png` | `logo/tapforme-mark-mono.png` |

- **A 做主 Logo**：已接入 Android 启动图标（含圆形版本）；另提供 512px 的 `logo/tapforme-icon-512.png` 可用于 GitHub 头像等场景。
- **B 做横版组合**：放在本页页眉；深暖棕文字配透明底，适合浅色背景，不直接放在深色底上。
- **C 做单色小徽标**：暖橙线条透明底，深浅背景与极小尺寸都能用；另提供 256px 的 `logo/tapforme-mark-mono-256.png` 方便做徽标或站点图标。

完整文件清单、尺寸与使用注意见 [logo/README.md](logo/README.md)。

### 应用内操作图标

设置页、悬浮菜单和联系人弹层里不再用系统 emoji：暖橙与青绿的渐变徽章配上统一的白色线性/面性矢量图标（「打车」「视频」、确认、播放、停止、删除等）。图标全部是 `android/app/src/main/res/drawable/` 里可着色的 vector drawable，不依赖图片、字体或第三方图标库；设置页品牌小图标也复用同一套视觉。

悬浮菜单仍是两个一眼能认的大磁贴：橙色出租车、青绿摄像机；确认卡把「打视频」做成最醒目的主按钮。执行中白点变成红色「停」，点它即可取消，小白点随后恢复。

## 为什么做

很多长辈不识字或看不清小字，但会用微信视频找家人。与其逼他们记住“先点右下角我 → 搜索 → 输名字 → 加号 → 视频通话”，不如让手机里的小助手替他们完成这些固定步骤，把决定权留给一句简单的“给谁打”和一次确认。

项目从“妈妈叫车小助手”起步，后来发现先做微信视频更安全，也能先验证整套“看屏幕—做决定—受约束地点击—复验”的骨架，于是把名字改成了更直白、也不限于打车的 **帮我点手机 / TapForMe**。

## 现在能做什么

- **常驻小白点**：悬浮在其他应用上，可拖动、松手贴边并记住位置。
- **两件事的菜单**：点开只有「打车」「视频」两个大按钮。
- **微信视频**：
  1. 从配置好的常用联系人里选一个人，再确认一次；
  2. 自动打开微信，搜索这个联系人的准确微信显示名；
  3. 只进入名字完全匹配的那个会话，点开「+」面板；
  4. 视觉模型定位「视频通话」按钮后，由外置策略层决定是否真的点击。
- **显眼的停止与失败反馈**：执行中白点变成红色「停」；失败后显示红色「!」并用系统语音播报。
- **机上加密的模型 Key**：API Key 用 Android Keystore（AES-GCM）保存在本机；屏幕截图仅发送给使用者自己配置的模型接口，用于当次决策。

## 安全边界（不是靠提示词“拜托模型别乱来”）

每一轮循环是：截屏 + 无障碍树 → 云端模型只提议一个 JSON 动作 → **外置 `PolicyEngine` 裁决** → `ActionExecutor` 用无障碍手势执行 → 重新截屏确认状态是否真的变了。

- **只在自己的包白名单里动作**：当前微信技能只允许 `com.tencent.mm` 在前台时操作，跑出微信立即失败。
- **只走固定阶段**：`FIND_CONTACT → OPEN_MORE → VERIFY_CALL`。模型说“完成了”不算数，必须重新截图识别到通话页才算成功。
- **只进配置的那个人**：搜索结果、聊天标题必须与配置的微信显示名完全一致；不唯一或对不上就停。
- **不做的事情**：不点聊天输入框、不发消息、不点语音通话、不点红包/转账/位置等面板按钮、不自动挂断。
- **默认只演练**：即使使用者点了确认，默认也会在点击「视频通话」前停下（`dry_run_ready`），不会真的拨出。
- **有上限**：最多 32 轮 / 18 个动作 / 120 秒；同一步最多反思重试一次；单任务互斥；可随时取消。
- **留痕可查**：每一步截图、模型原文、策略裁决、坐标与执行结果写入应用私有目录的 `files/agent/run.json`。

更完整的设计与风险讨论见 [PLAN-v0.2.md](PLAN-v0.2.md)、[AGENT-DESIGN.md](AGENT-DESIGN.md) 和 [MVP-PRD.md](MVP-PRD.md)。它们是早期方案文档，文中“妈妈/儿子”是贯穿的使用场景；当前实际实现以 [STATUS.md](STATUS.md) 为准。

## 工程结构

```text
android/                             纯 Java + Android 平台 API，无第三方运行时依赖
  app/src/main/java/com/tapforme/assistant/
    MainActivity.java                 设置页：权限、模型配置、常用联系人
    FloatingDotService.java           小白点悬浮窗、菜单、确认与结果播报
    AgentEngine.java                  阶段机 + 每阶段一步 ReAct + 轨迹落盘
    PolicyEngine.java                 动作白名单、阶段规则、拨号闸门
    AgentPrompt.java / AgentDecision.java  提示词与严格 JSON 解析
    ScreenSnapshot.java               无障碍树 + 截图 + 编号标注
    ActionExecutor.java               手势、剪贴板、粘贴辅助
    ArkClient.java                    云端模型客户端（HTTPS）
    HelperAccessibilityService.java   无障碍服务
    Prefs.java / TtsSpeaker.java / Ui.java / Contact.java
  app/src/debug/                     仅调试构建：adb 可触发的探针广播
tools/adb_pull_app.js               从 debug 应用私有目录二进制安全地拉文件
logo/                               三套品牌标识（A 主图标 / B 横版组合 / C 单色线稿）
android/app/src/main/res/mipmap-*/  由 A 生成的 Android 启动图标（含圆形版本）
android/app/src/main/res/drawable/   可着色的矢量操作图标与界面线性图标（无第三方图标库）
```

## 构建

要求：JDK 17 及以上、Android SDK（Platform 34）、Gradle 8.7（仓库自带 wrapper）。首次构建需要能访问 Google Maven / Maven Central。

```bash
cd android
./gradlew assembleDebug
```

Windows 用 `gradlew.bat assembleDebug`。APK 输出在 `android/app/build/outputs/apk/debug/app-debug.apk`。

如果本机 `ANDROID_HOME` 没有配置，可在 `android/local.properties` 写 `sdk.dir=<你的 Android SDK 路径>`（此文件已被忽略）。

调试签名默认用 AGP 自动生成的 debug keystore。若想像维护者一样在多台机器/多次构建间保持同一个调试签名，可设置环境变量 `TAPFORME_DEBUG_KEYSTORE=<keystore 路径>`（以及可选的 `TAPFORME_DEBUG_STORE_PASSWORD`、`TAPFORME_DEBUG_KEY_ALIAS`、`TAPFORME_DEBUG_KEY_PASSWORD`）。正式发布请配置自己的 release 签名，不要把任何 keystore 提交到仓库。

## 真机安装与初次配置

1. `adb install -r android/app/build/outputs/apk/debug/app-debug.apk`。
2. 打开「帮我点手机」，按页面提示开启 **悬浮窗** 与 **无障碍** 权限（小米/澎湃系统可能还需要允许“后台弹出界面”等，视系统而定；重新安装后常被系统重置，需要再开一次）。
3. 在“大模型”一栏填入兼容火山方舟 Agent Plan 的接口地址、模型名和 API Key，保存后点“测试模型（文字）”。
   - 当前默认：`https://ark.cn-beijing.volces.com/api/plan/v3` / `glm-5.3-flash`。
   - 当前默认配置面向这个接口；换其他厂商需要自行适配请求路径及请求体。
4. 在“常用联系人”添加：给长辈看的昵称，以及微信里**一字不差的显示名或备注**（用于搜索，必须唯一可辨认）。
5. 点“启动小白点”。没必要时不要打开拨号闸门。

依赖：系统有可用的中文 TTS 引擎（小米设备上验证使用 `com.xiaomi.mibrain.speech`）；微信 8.0.81、Android 13 的小米 Mi 10 Pro 上做过真机验证。

## 调试与验证

调试功能只存在于 debug 构建（`src/debug`），不会进入 release。默认关闭真实拨出。

```powershell
$adb = 'adb'
$serial = '<device-serial>'
$action = 'com.tapforme.assistant.DEBUG_PROBE'
$component = 'com.momhelper/com.tapforme.assistant.DebugProbeReceiver'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd status
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd result
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd addcontact --es nickname '测试' --es wechat '测试联系人'
& $adb -s $serial shell am broadcast -a $action -n $component --es cmd run_video --es contact '测试'
```

只有在安全测试联系人明确可接听、且你确实要验证真实拨出时，才考虑 `setdial --ez on true`；不认识或不能接听的对象绝对不要开闸。所有调试命令与真机结果记录见 [STATUS.md](STATUS.md)。

`tools/adb_pull_app.js` 用于从 debug 应用私有目录拉取截图/轨迹（二进制安全）：

```bash
ADB=adb node tools/adb_pull_app.js <serial> files/agent/run.json ./run.json
```

Windows 下可设 `$env:ADB = '...\platform-tools\adb.exe'`，或设置 `ANDROID_HOME` 让它自动查找。

## 隐私与合规提醒

- 运行时屏幕截图会发送到**你配置的云端模型接口**。不要把含有验证码、支付信息、他人隐私的屏幕交给不可信的接口；在给长辈长期使用前，应说明这一点并取得同意。
- 无障碍自动化属于敏感权限。本项目只用于**自己或获明确授权使用的设备与账号**；不要用来偷窥、欺骗、绕过验证码、自动付款或替他人做未经同意的操作。
- 微信、滴滴等应用的用户协议可能限制自动化操作；平台改版、风险控制、验证码、登录失效都可能让流程停下。停下是设计行为，不要绕过。
- 原型不进入支付、下单、充值或挂断电话；叫车功能尚未实现。
- `artifacts/` 内是真实设备截图、轨迹和构建日志，可能包含姓名、联系人和本机路径，已被 `.gitignore` 排除，**永远不要提交**。`.secrets/`、`local.properties`、`*.keystore` 同样不得提交。

## 距离“可以公开开源”还差什么

- [x] 项目更名、包名与文档统一、忽略私人运行产物、移除硬编码本机签名路径、补充构建脚本与 README。
- [x] **选定开源许可证**：采用 [MIT License](LICENSE)，全文见 `LICENSE`。
- [x] 完成三套品牌标识，并将 A 接入 Android 启动图标与设置页品牌头图、B 接入 README 页眉；应用内操作图标改为白色矢量图标与渐变卡片。
- [ ] 将沿用的旧 `applicationId` `com.momhelper`（以及内部 legacy 存储键）迁移为新标识；这会使用户数据不随旧安装保留，需要设计迁移或接受重新配置。
- [ ] 移除或收紧调试探针、准备 release 构建与独立签名、补齐发布前安全审计与自动化测试。
- [ ] 验证真实拨出、更多机型/系统，以及完成滴滴叫车的受控实现。

## 许可证

[MIT License](LICENSE) © 2026 minyang2020。

简单说：可以自由使用、复制、修改、合并、发布、分发、再授权或销售本软件，但需保留版权与许可声明；软件按“原样”提供，不附带任何担保。
