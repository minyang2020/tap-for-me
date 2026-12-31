# 帮我点手机 · 页面设计稿 v0.3

> 这是给用户评审的**高保真设计稿**，不是已上线的界面，也没有改动 Android 应用代码。
> 方案说明与交互规则见 [PRD v0.3](../docs/PRD-页面拆分-v0.3.md)。

## v0.3 改了什么

- **把示意笑脸换成真实 Logo**：所有页面里的品牌图标、首页大插画、关于页品牌区，都改为 TapForMe 真实品牌 Logo（`../logo/tapforme-icon-512.png`，与应用启动图标同源），不再用画出来的笑脸矢量。
- **小白点支持用户自己上传图片**：新增「小白点外观」页（05、06、07 与错误态 s6），可保留默认 Logo，也可从相册选一张 JPG / PNG / WebP（≤10 MB），拖动、缩放、裁成圆形后立即生效；随时可「恢复默认 Logo」。图片只保存在本机，不上传、不发给大模型。
- 家人设置「更多」区新增「小白点外观」入口（带当前外观缩略图）；页面编号顺延为 12 个主屏 + 7 个补充状态。

## 先看这两张

- [十二屏总览](./overview.png)：把 7 个页面 + 外观上传/裁剪、运行中、服务商切换等关键画面放在一张板上。
- [状态总览](./states-board.png)：就绪/未就绪、成功/失败、空状态、校验错误、图片无法使用等 7 个补充状态。

## 主稿：12 屏

| 序号 | 画面 | 对应文件 | 说明 |
|---|---|---|---|
| 01 | 首页 · 就绪 | [01-home-ready.png](./screens/01-home-ready.png) | 长辈看到的第一眼：真实品牌 Logo 大插画、“小白点准备好啦”、唯一主按钮「点我，帮我做」 |
| 02 | 首页 · 还差一点 | [02-home-not-ready.png](./screens/02-home-not-ready.png) | 未就绪时给出还差几项与「开始准备」入口；Logo 略降饱和 |
| 03 | 首页 · 正在办事 | [03-home-busy.png](./screens/03-home-busy.png) | 执行中显示大号红色「停 下」与“先隐藏小白点” |
| 04 | 家人设置 | [04-settings.png](./screens/04-settings.png) | 准备清单（示例 2/4）：悬浮窗、无障碍、大模型、常用联系人；「更多」区是小白点外观（带当前 Logo 缩略图）与关于 |
| 05 | 小白点外观 · 默认 | [05-appearance.png](./screens/05-appearance.png) | 屏幕预览显示品牌 Logo；默认 Logo 选中；「我的图片」占位；从相册选择图片行与隐私提示 |
| 06 | 小白点外观 · 已换成我的图片 | [06-appearance-uploaded.png](./screens/06-appearance-uploaded.png) | 圆形预览显示示例风景图、我的图片打勾、成功横幅与「恢复默认 Logo」链接 |
| 07 | 调整图片（裁剪） | [07-crop.png](./screens/07-crop.png) | 圆形裁剪框 + 拖动取景 + 图片大小滑杆（示例 1.2 倍）；「用这张图片 / 重新选择」 |
| 08 | 大模型设置 | [08-model-settings.png](./screens/08-model-settings.png) | 默认推荐 DeepSeek 官方；预设下只需填 API Key 和模型 |
| 09 | 切换模型服务商 | [09-provider-sheet.png](./screens/09-provider-sheet.png) | 底部弹层：DeepSeek 官方、火山方舟 Agent Plan、通义千问、智谱 BigModel、Kimi、硅基流动、OpenAI、Google Gemini、自定义接口 |
| 10 | 常用联系人 | [10-contacts.png](./screens/10-contacts.png) | 列表、2/8 计数、添加入口；示例联系人“妈妈 / 姐姐”均为虚构 |
| 11 | 添加联系人 | [11-contact-edit.png](./screens/11-contact-edit.png) | 两个字段：长辈怎么称呼 TA、微信里显示的准确名字或备注 |
| 12 | 关于与当前能力 | [12-about.png](./screens/12-about.png) | 真实品牌 Logo + 如实说明现在能做什么、还没做好什么、隐私（含小白点图片仅本机）与 MIT 开源 |

## 关键状态：7 屏

| 状态 | 对应文件 |
|---|---|
| 家人设置 · 4/4 全部就绪 | [s1-settings-complete.png](./screens/s1-settings-complete.png) |
| 常用联系人 · 空状态 | [s2-contacts-empty.png](./screens/s2-contacts-empty.png) |
| 修改联系人 · 微信名没找到 | [s3-contact-validation.png](./screens/s3-contact-validation.png) |
| 大模型设置 · 保存并测试成功 | [s4-model-saved.png](./screens/s4-model-saved.png) |
| 大模型设置 · 调用失败（API Key 无效） | [s5-model-error.png](./screens/s5-model-error.png) |
| 小白点外观 · 图片无法使用 | [s6-appearance-error.png](./screens/s6-appearance-error.png) |
| 首页 · 执行中（与主稿 03 相同） | [03-home-busy.png](./screens/03-home-busy.png) |

单屏图均为 876×1784 PNG（390×844 视口的 2 倍图）。总览为 1344×4109，状态总览为 1344×3123。

## 视觉规则

- **角色区分**：长辈首页用大留白、大标题、大按钮，一屏只做一件事；家人设置页用清单和卡片，强调“还缺什么、去哪里”。
- **颜色**：暖橙 `#FF8A3D` → `#FF964D` 代表关怀与品牌；青绿 `#0F9D8A` → `#0B7F71` 代表“可以做/保存”的行动；危险动作用 `#DC2626` 系；底色 `#F4F7FB`、主文字 `#14212E`、次文字 `#6B7D90`。
- **品牌 Logo**：直接用 `../logo/tapforme-icon-512.png`（暖橙圆角方形 + 涟漪白点笑脸），是唯一品牌图标来源；顶栏小图标、首页大插画、关于页、设置页入口缩略图、外观页默认项都用它，不再用 SVG 笑脸占位。
- **图标**：线宽统一的白色可着色矢量图标，放在橙/青绿/淡紫的圆角或圆形底里；不再用 emoji 当功能入口。
- **字体**：中文用 Microsoft YaHei UI（真机实现跟随系统中文字体），拉丁/数字用 Segoe UI，模型名用等宽 Consolas。首页主标题 28–30px、主按钮 20–24px；家人页分组标题 18px 左右，正文/表单 13–15px，辅助说明约 11px。实际实现按系统字体缩放与真机可读性验收。
- **形状**：卡片圆角 20–32px、字段圆角 14–15px、按钮圆角 18–20px；浅色描边 + 轻投影，避免厚重边框。
- **触摸与反馈**：可点区域至少约 48px 高；切换服务商用底部弹层；保存/测试成功与失败都在原位明确反馈，不把错误藏在 Toast 里。
- **无障碍**：图标按钮配 `contentDescription`；文字对比以浅底深字/深底白字为主；颜色不是唯一状态提示，仍配文字“已开启/已配置/没连上”等。

## 小白点外观的设计要点

- **入口**：家人设置 →「更多」→「小白点外观」；长辈首页不加外观入口，仍只有一个主按钮。入口左侧缩略图跟随当前外观（默认是 Logo，自定义后是圆形小图）。
- **默认外观**：TapForMe 品牌 Logo，圆角方形完整显示，不强行裁圆；新装、升级、恢复默认都是它。
- **上传图片**：只从系统照片选择器/文件选择器取图，不申请存储权限；支持 JPG / PNG / WebP、单张 ≤ 10 MB（GIF、SVG、HEIC 等统一提示换一张）；竖拍照片按 EXIF 摆正；超大图先采样解码避免卡顿/OOM。
- **裁剪**：圆形取景框，拖动换位置、滑杆缩放（示例 1.2 倍，建议 1.0–3.0 倍并夹紧边界）；透明 PNG 合成到白色圆底；输出应用私有目录里的小图（建议 512px 边长），先写临时文件再原子替换，不保留原始大图。
- **生效与恢复**：点「用这张图片」确认后立即生效（选好就生效），悬浮小白点原地刷新，不重启服务；「完成」只负责返回；自定义后出现「恢复默认 Logo」文字链接，一键切回并清理旧图。
- **错误处理**：选图取消不改外观；格式不支持 / 超过 10 MB / 解码失败 → 在原位红字提示“这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。”，当前外观保持不变（见 s6）。
- **隐私**：图片只保存在这台手机的应用私有目录，不上传、不发给大模型、不进日志；关于页隐私说明同步写明。

## 大模型设置的设计要点

- 预设服务商：DeepSeek 官方（推荐）、火山方舟 Agent Plan（已实测）、通义千问、智谱 BigModel、Kimi 月之暗面、硅基流动、OpenAI、Google Gemini、自定义接口。
- 选中预设后，页面只要求 **API Key** 和 **模型**；接口基址由预设带出，不占据普通表单。模型可以下拉选常用值，也可以直接手改。
- 每家服务商各自记住自己的 Key 与模型，切换不互相覆盖；只切换不会发起网络请求，点「保存并测试」才会保存并调用一次测试。
- **只有**「自定义接口」才显示「接口地址（OpenAI 兼容）」字段，并要求 `https://`。
- 模型名为截至 2026-12-31 可查到的官方文档/示例值，迭代很快，所以允许手改。**除火山方舟 Agent Plan 已在本项目真机跑通外，其余预设尚未用真实 Key 回归**，界面上不会标“已实测”。实施时要逐家核对请求参数并实测。
- 已有用户升级时，原先保存的火山方舟配置迁移为该服务商的独立配置，保留 Key 与模型；新安装默认 DeepSeek 官方。

## 如何重新生成

文件：

```text
design/
├─ build_mockups.js     # 生成 HTML：node build_mockups.js
├─ render_mockups.js    # 用 Chrome + Playwright 截图
├─ mockups.css          # 视觉样式与 token
├─ assets/sample-photo.svg   # 虚构风景示例图（仅设计稿演示用）
├─ mockups.html         # 12 个主画面（评审板）
├─ states.html          # 7 个补充状态（评审板）
├─ overview.png
├─ states-board.png
└─ screens/*.png
```

步骤：

1. 在 `design/` 目录运行 `node build_mockups.js`，会重写 `mockups.html` 与 `states.html`。
2. 用 Node 20+ 运行 `node render_mockups.js` 重新截图。本机用的是 Hermes 自带 Node v26（`C:\Users\minyang\AppData\Local\hermes\node\node.exe`），系统 Node v16 跑 Playwright 会提示需要 Node 20+。
3. 渲染脚本依赖本机已安装的 Chrome 与 `D:/workspace/node_modules/playwright-core`，没有新增 npm 依赖；在别的电脑可用浏览器直接打开 `mockups.html` 查看，或按同样的 HTML/CSS 用任意截图工具导出。
4. 单页截图使用 `mockups.html?only=<key>`（例如 `?only=appearance`）；主稿和状态屏的 key 写在 `build_mockups.js` 的 `SCREENS` / `STATE_SCREENS` 注册表里。`mockups.html` 引用 `../logo/tapforme-icon-512.png`，请保持 `design/` 与 `logo/` 的相对位置不变。

## 范围说明

- 本目录只有设计稿和复现脚本，是待确认的方案；**页面代码拆分与小白点外观功能尚未实施**，此目录没有进入 APK。
- 示例中的联系人（妈妈、姐姐）、测试回复、耗时与错误提示均为设计占位，不代表真实账号、真实联系人或真实模型响应；`assets/sample-photo.svg` 是虚构示例图，不是用户照片。
- 设计稿不包含真实 API Key、设备序列号、运行轨迹或私人截图。
