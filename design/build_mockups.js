/* TapForMe · page mockup generator (static HTML for design review) */
const fs = require('fs');
const path = require('path');

const ICONS = {
  smile: '<circle cx="12" cy="12" r="9"/><path d="M8.1 13.7c.9 1.9 2.2 2.8 3.9 2.8s3-.9 3.9-2.8"/><path d="M9 9.6h.01"/><path d="M15 9.6h.01"/>',
  taxi: '<path d="M10 2h4"/><path d="m21 8-2 2-1.5-3.7A2 2 0 0 0 15.65 5H8.4a2 2 0 0 0-1.9 1.26L5 10 3 8"/><rect x="3" y="10" width="18" height="8" rx="2"/><path d="M7 17h.01"/><path d="M17 17h.01"/><path d="M5 18v2"/><path d="M19 18v2"/>',
  video: '<path d="m16 13 5.223 3.482a.5.5 0 0 0 .777-.416V7.87a.5.5 0 0 0-.752-.432L16 10.5"/><rect x="2" y="6" width="14" height="12" rx="2.5"/>',
  sliders: '<path d="M4 21v-7"/><path d="M4 10V3"/><path d="M12 21v-9"/><path d="M12 8V3"/><path d="M20 21v-5"/><path d="M20 12V3"/><path d="M1 14h6"/><path d="M9 8h6"/><path d="M17 16h6"/>',
  'arrow-left': '<path d="m12 19-7-7 7-7"/><path d="M19 12H5"/>',
  'arrow-right': '<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>',
  'chevron-right': '<path d="m9 18 6-6-6-6"/>',
  'chevron-down': '<path d="m6 9 6 6 6-6"/>',
  'chevrons-up-down': '<path d="m7 15 5 5 5-5"/><path d="m7 9 5-5 5 5"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  close: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
  stop: '<rect x="5" y="5" width="14" height="14" rx="3" fill="currentColor" stroke="none"/>',
  play: '<path d="M7 4.2 20 12 7 19.8Z" fill="currentColor" stroke="none"/>',
  'shield-check': '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z"/><path d="m9 12 2 2 4-4"/>',
  eye: '<path d="M2.1 12s3.6-7 9.9-7 9.9 7 9.9 7-3.6 7-9.9 7S2.1 12 2.1 12Z"/><circle cx="12" cy="12" r="3"/>',
  bolt: '<path d="M13 2 4.5 13.5H11L10 22l8.5-11.5H12L13 2Z"/>',
  user: '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
  'person-add': '<path d="M15 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="8.5" cy="7" r="4"/><path d="M19 8v6"/><path d="M22 11h-6"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5"/><path d="M12 8h.01"/>',
  lock: '<rect x="4" y="11" width="16" height="10" rx="2.5"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
  key: '<circle cx="7.5" cy="15.5" r="4.5"/><path d="m10.7 12.3 8.8-8.8"/><path d="m16 7 3 3"/><path d="m19 4 3 3"/>',
  link: '<path d="M10 13a5 5 0 0 0 7.07 0l2-2A5 5 0 0 0 12 4l-1.1 1.1"/><path d="M14 11a5 5 0 0 0-7.07 0l-2 2A5 5 0 0 0 12 20l1.1-1.1"/>',
  external: '<path d="M15 3h6v6"/><path d="M10 14 21 3"/><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>',
  plus: '<path d="M12 5v14"/><path d="M5 12h14"/>',
  minus: '<path d="M5 12h14"/>',
  image: '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21"/>',
  upload: '<path d="M12 16V4"/><path d="m7 9 5-5 5 5"/><path d="M4 20h16"/>',
  message: '<path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2Z"/>',
  trash: '<path d="M3 6h18"/><path d="M8 6V4h8v2"/><path d="M19 6l-1 14H6L5 6"/><path d="M10 11v5"/><path d="M14 11v5"/>'
};

function icon(name, size = 20, extra = '') {
  const body = ICONS[name] || '';
  return `<svg class="ico ${extra}" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${body}</svg>`;
}

/* Brand assets (v0.3): real TapForMe logo replaces the old inline smile glyph; sample photo is fictional. */
const LOGO_SRC = '../logo/tapforme-icon-512.png';
const SAMPLE_PHOTO = 'assets/sample-photo.svg';

function signalSvg() {
  return '<svg width="15" height="12" viewBox="0 0 15 12" aria-hidden="true"><rect x="0.8" y="8" width="2.5" height="3.6" rx="0.8" fill="currentColor"/><rect x="4.6" y="5.7" width="2.5" height="5.9" rx="0.8" fill="currentColor"/><rect x="8.4" y="3.3" width="2.5" height="8.3" rx="0.8" fill="currentColor"/><rect x="12.2" y="0.9" width="2.5" height="10.7" rx="0.8" fill="currentColor"/></svg>';
}
function wifiSvg() {
  return '<svg width="16" height="12" viewBox="0 0 16 12" fill="none" stroke="currentColor" stroke-width="1.55" stroke-linecap="round" aria-hidden="true"><path d="M1.3 4.4a10 10 0 0 1 13.4 0"/><path d="M3.5 6.9a6.6 6.6 0 0 1 9 0"/><path d="M5.8 9.2a3.1 3.1 0 0 1 4.4 0"/><circle cx="8" cy="10.4" r="0.8" fill="currentColor" stroke="none"/></svg>';
}
function batterySvg() {
  return '<svg width="25" height="12" viewBox="0 0 25 12" aria-hidden="true"><rect x="0.7" y="0.7" width="21" height="10.6" rx="3.2" fill="none" stroke="currentColor" stroke-width="1.3" opacity="0.62"/><rect x="2.8" y="2.8" width="15.6" height="6.4" rx="1.6" fill="currentColor" opacity="0.9"/><rect x="22.6" y="4" width="1.8" height="4" rx="0.9" fill="currentColor" opacity="0.6"/></svg>';
}
function statusbar() {
  return `<div class="statusbar"><span class="sb-time">17:21</span><span class="punch"></span><span class="sb-right">${signalSvg()}${wifiSvg()}${batterySvg()}</span></div>`;
}
function gesture() { return '<div class="gesture"></div>'; }
function backButton() { return `<div class="back-btn">${icon('arrow-left', 22)}</div>`; }

/* ---------------- Home ---------------- */
function homeTop(showSettings = true) {
  return `<div class="topbar home-top">
    <div class="brandmark"><img src="${LOGO_SRC}" alt="帮我点手机 Logo"></div>
    <div class="home-brand">帮我点手机</div>
    ${showSettings ? `<div class="home-settings">${icon('sliders', 15)}<span>家人设置</span></div>` : ''}
  </div>`;
}
function homeSparkles() {
  return '<span class="spark s1"></span><span class="spark s2"></span><span class="spark s3"></span>';
}
function homeReady() {
  return `<div class="screen home-screen">
    ${statusbar()}
    ${homeTop(true)}
    <div class="home-body">
      <div class="hero"><div class="ring ring2"></div><div class="ring ring1"></div><div class="hero-dot"><img src="${LOGO_SRC}" alt="小白点：帮我点手机 Logo"></div>${homeSparkles()}</div>
      <h2 class="home-title">小白点准备好啦</h2>
      <p class="home-sub">点一下，我来帮你打车或打视频。</p>
      <button class="btn btn-home" type="button">点我，帮我做<span class="cta-arrow">${icon('arrow-right', 20)}</span></button>
      <div class="trust-line">${icon('shield-check', 15)}<span>只做你确认的事，不会乱点东西</span></div>
    </div>
    ${gesture()}
  </div>`;
}
function homeNotReady() {
  return `<div class="screen home-screen">
    ${statusbar()}
    ${homeTop(false)}
    <div class="home-body">
      <div class="hero small"><div class="ring ring2"></div><div class="ring ring1"></div><div class="hero-dot soft"><img src="${LOGO_SRC}" alt="小白点：帮我点手机 Logo"></div>${homeSparkles()}</div>
      <h2 class="home-title" style="font-size:28px">还差一点就能用了</h2>
      <p class="home-sub">请家人帮忙准备 2 项设置，马上就好。</p>
      <div class="progress-pill"><span class="p-dots"><i class="on"></i><i class="on"></i><i></i><i></i></span><span>准备进度 2 / 4</span></div>
      <button class="btn btn-home compact" type="button">开始准备<span class="cta-arrow">${icon('arrow-right', 19)}</span></button>
      <div class="trust-line">${icon('lock', 14)}<span>现在还不能替你操作手机，避免点错。</span></div>
    </div>
    ${gesture()}
  </div>`;
}
function homeBusy() {
  return `<div class="screen home-screen">
    ${statusbar()}
    ${homeTop(true)}
    <div class="home-body">
      <div class="hero busy"><div class="orbit"></div><div class="ring ring2"></div><div class="hero-dot"><img src="${LOGO_SRC}" alt="小白点：帮我点手机 Logo"></div>${homeSparkles()}</div>
      <h2 class="home-title">正在帮你办事…</h2>
      <p class="home-sub">请稍等，别着急；做完了我会告诉你。</p>
      <button class="btn btn-danger btn-stop-large" type="button">${icon('stop', 22)}停 下</button>
      <div class="busy-note">点「停下」只会结束正在办的这件事，小白点还在。</div>
      <div class="home-hide-link">先隐藏小白点</div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Settings hub ---------------- */
function checkRow(ic, bg, fg, title, sub, status, done) {
  return `<div class="check-row">
    <div class="check-ico" style="background:${bg};color:${fg}">${icon(ic, 19)}</div>
    <div class="check-main"><div class="check-title">${title}</div><div class="check-sub">${sub}</div></div>
    <div class="check-tail"><span class="check-status ${done ? 'ok' : 'todo'}">${done ? icon('check', 14) : ''}${status}</span><span class="chev">${icon('chevron-right', 17)}</span></div>
  </div>`;
}
function settingsScreen(complete = false) {
  const rows = [
    checkRow('eye', '#FFF1E4', '#E68136', '悬浮窗权限', '让小白点显示在其他应用上', complete ? '已开启' : '已开启', true),
    checkRow('shield-check', '#E4F7F1', '#0F9D8A', '无障碍服务', '让小白点能替你点按屏幕', complete ? '已开启' : '已开启', true),
    checkRow('bolt', '#ECECFF', '#5B5BD6', '大模型', '看懂屏幕，决定下一步', complete ? '已配置' : '去配置', complete),
    checkRow('user', '#E9F3FF', '#2E7CD6', '常用联系人', '视频时只会看到这里的人', complete ? '已添加 2 位' : '还没有', complete)
  ].join('');
  const foot = complete
    ? `<div class="status-banner">${icon('shield-check', 18)}<div><b>都准备好了</b>可以交给长辈用了，有问题再回来这里。</div></div>
       <div class="settings-cta"><button class="btn btn-primary" type="button">开始使用${icon('arrow-right', 19)}</button></div>`
    : `<div class="subtle-foot">还差 2 项，准备好后这里会出现「开始使用」。</div>`;
  return `<div class="screen settings-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>家人设置</h1></div>
    <div class="body">
      <div class="intro"><div class="eyebrow">给帮长辈准备手机的人</div><p style="margin-top:5px">按清单检查一遍，准备好了就能交给长辈用。</p></div>
      <div class="section-head"><h2>准备情况</h2><span class="count-pill ${complete ? 'done' : 'partial'}">${complete ? '4 / 4' : '2 / 4'}</span></div>
      <div class="progress-track ${complete ? 'done' : ''}"><i style="width:${complete ? '100' : '50'}%"></i></div>
      <div class="card checklist">${rows}</div>
      ${complete ? '' : `<div class="hint-line">${icon('info', 14)}<span>重装或清理后，前两项可能要重新开启；回来这里会自动刷新。</span></div>`}
      <div class="section-head more"><h2>更多</h2></div>
      <div class="card more-card">
        <div class="about-row">
          <div class="dot-entry-thumb"><img src="${LOGO_SRC}" alt=""></div>
          <div class="check-main"><div class="check-title" style="font-size:14.5px">小白点外观</div><div class="check-sub">默认 Logo，也可以换成自己的图片</div></div>
          <div class="check-tail"><span class="chev">${icon('chevron-right', 18)}</span></div>
        </div>
        <div class="about-row">
          <div class="check-ico" style="background:#F0ECFF;color:#7B5CE5">${icon('info', 19)}</div>
          <div class="check-main"><div class="check-title" style="font-size:14.5px">关于与当前能力</div><div class="check-sub">版本 0.1.0 · 能做什么、还没做什么</div></div>
          <div class="check-tail"><span class="chev">${icon('chevron-right', 18)}</span></div>
        </div>
      </div>
      ${foot}
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Dot appearance (v0.3) ---------------- */
function appearanceScreen(state = 'default') {
  const uploaded = state === 'uploaded';
  const isError = state === 'error';
  const dotImg = uploaded ? SAMPLE_PHOTO : LOGO_SRC;
  const radio1 = uploaded ? '<div class="source-radio"></div>' : `<div class="source-radio">${icon('check', 13)}</div>`;
  const radio2 = uploaded ? `<div class="source-radio">${icon('check', 13)}</div>` : '<div class="source-radio"></div>';
  const thumb2 = uploaded
    ? `<div class="source-thumb"><img src="${SAMPLE_PHOTO}" alt="我的图片：风景示例图"></div>`
    : `<div class="source-thumb" style="display:flex;align-items:center;justify-content:center;color:#7C93A8;background:#EEF4F9">${icon('image', 22)}</div>`;
  const errBox = isError
    ? `<div class="field-hint error" style="margin:0 2px 9px">${icon('info', 14)}<span>这张图片打不开，请换一张 JPG、PNG 或 WebP 图片（不超过 10 MB）。</span></div>`
    : '';
  const bottom = uploaded
    ? `<div class="appearance-success">${icon('check', 16)}<span>已换成你的图片，屏幕上的小白点已更新</span></div>
       <button class="btn btn-primary" type="button">完成</button>
       <div class="restore-link">恢复默认 Logo</div>`
    : `<button class="btn btn-primary" type="button">完成</button>`;
  return `<div class="screen appearance-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>小白点外观</h1></div>
    <div class="body">
      <p class="page-lead">换一张喜欢的图片，屏幕上的小白点就会变成这个样子。只保存在这台手机。</p>
      <div class="dot-stage">
        <div class="stage-tag">屏幕预览</div>
        <div class="stage-grid"><i></i><i></i><i></i><i></i><i></i><i></i></div>
        <div class="stage-dot${uploaded ? ' circle' : ''}"><img src="${dotImg}" alt="${uploaded ? '你的图片：风景示例图' : '默认 Logo'}"></div>
      </div>
      <div class="stage-caption"><span>屏幕上会显示成这样</span><span>${uploaded ? '圆形 · 大小适中' : '品牌图标 · 大小适中'}</span></div>
      <div class="dot-section-label"><span>选一个样子</span><span>选好就生效</span></div>
      <div class="source-grid">
        <div class="source-card ${uploaded ? '' : 'selected'}">
          <div class="source-top"><div class="source-thumb"><img src="${LOGO_SRC}" alt="默认 Logo"></div>${radio1}</div>
          <div class="source-title">默认 Logo</div>
          <div class="source-sub">帮我点手机品牌图标</div>
        </div>
        <div class="source-card ${uploaded ? 'selected' : ''}">
          <div class="source-top">${thumb2}${radio2}</div>
          <div class="source-title">我的图片</div>
          <div class="source-sub">${uploaded ? '已选：风景示例图' : '从相册选一张'}</div>
        </div>
      </div>
      <div class="upload-row">
        <div class="upload-ico">${icon('upload', 19)}</div>
        <div class="upload-main">
          <div class="upload-title">${uploaded ? '重新选择图片' : '从相册选择图片'}</div>
          <div class="upload-sub">${uploaded ? '已选：风景示例图.jpg · 点一下可以换' : '支持 JPG、PNG、WebP，不超过 10 MB'}</div>
        </div>
        <div class="upload-tail">${icon('chevron-right', 18)}</div>
      </div>
      ${errBox}
      <div class="appearance-tip">${icon('shield-check', 14)}<span>图片只保存在这台手机，不会上传，也不会发给大模型。</span></div>
      <div class="bottom-cta">${bottom}</div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Crop uploaded image (v0.3) ---------------- */
function cropScreen() {
  return `<div class="screen crop-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>调整图片</h1></div>
    <div class="body">
      <p class="page-lead">拖动图片换位置，用下面的滑杆缩放，把想露出来的部分放进圆圈里。</p>
      <div class="crop-card">
        <div class="crop-canvas">
          <img class="crop-img" src="${SAMPLE_PHOTO}" alt="风景示例图">
          <div class="crop-ring"></div>
        </div>
      </div>
      <div class="crop-hint">圆框里面就是小白点显示的样子</div>
      <div class="zoom-card">
        <div class="zoom-head"><b>图片大小</b><span>1.2 倍</span></div>
        <div class="zoom-row">
          <div class="zoom-btn">${icon('minus', 17)}</div>
          <div class="zoom-track"><i style="width:54%"></i><b></b></div>
          <div class="zoom-btn">${icon('plus', 17)}</div>
        </div>
      </div>
      <div class="crop-tip">${icon('info', 14)}<span>小白点显示为圆形，圆框外的部分不会显示。</span></div>
      <div class="bottom-cta">
        <button class="btn btn-primary" type="button">${icon('check', 19)} 用这张图片</button>
        <button class="btn btn-ghost" type="button">重新选择</button>
      </div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Model settings ---------------- */
function modelScreen(state = 'initial') {
  const saved = state === 'saved' || state === 'error';
  const isError = state === 'error';
  const keyBoxClass = isError ? 'field-box invalid placeholder' : 'field-box placeholder';
  const keyLead = saved ? icon('lock', 16, 'lead-ico') : icon('key', 16, 'lead-ico');
  const keyText = saved ? '已保存（留空则不改）' : '粘贴 DeepSeek 的 API Key';
  const lock = saved ? `<span class="field-lock" style="${isError ? 'color:#D34841' : ''}">${icon(isError ? 'close' : 'shield-check', 15)}</span>` : '';
  const keyHint = isError
    ? `<div class="field-hint error">${icon('info', 14)}<span>API Key 无效，请检查是否复制完整后重新粘贴。</span></div>`
    : saved
      ? `<div class="field-hint ok">${icon('shield-check', 14)}<span>Key 已在本机加密保存，不会回显。</span></div>`
      : `<div class="field-hint">${icon('lock', 14)}<span>只加密保存在这台手机，保存后不会回显。</span></div>`;
  let status = `<div class="status-note"><span class="status-dot"></span><span>填好 API Key 后，点上面的按钮。</span></div>`;
  if (state === 'saved') {
    status = `<div class="status-box success">${icon('check', 18)}<div><strong>连接正常，配置已保存</strong><em>模型回复：收到 · 用时 1.4 秒</em></div></div>`;
  } else if (state === 'error') {
    status = `<div class="status-box error">${icon('info', 18)}<div><strong>没连上：API Key 无效</strong><em>请检查 Key 是否复制完整，或服务商是否已开通该模型。</em></div></div>`;
  }
  return `<div class="screen model-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>大模型设置</h1></div>
    <div class="body">
      <div class="intro"><p>小白点靠它看懂屏幕、决定下一步。截图只发给选中的服务商，用于当次决策；Key 只加密存在这台手机。</p></div>
      <div class="mini-label"><span>模型服务商</span><span class="tiny-hint">切换后各自记住 Key 和模型</span></div>
      <div class="provider-card">
        <div class="brand-badge" style="background:linear-gradient(135deg,#6680FF,#4057F5)">D</div>
        <div class="p-info"><div class="p-name">DeepSeek 官方 <span class="tag tag-blue">推荐</span></div><div class="p-meta">deepseek.com · 官方接口</div></div>
        <div class="switch-btn">更换${icon('chevron-down', 14)}</div>
      </div>
      <div class="card form-card" style="margin-top:16px">
        <div class="f-label">API Key</div>
        <div class="${keyBoxClass}">${keyLead}<span>${keyText}</span>${lock}</div>
        ${keyHint}
      </div>
      <div class="card form-card">
        <div class="f-label">模型</div>
        <div class="field-box"><span class="field-value">deepseek-flash</span><span class="field-chev">${icon('chevrons-up-down', 16)}</span></div>
        <div class="field-hint">${icon('info', 14)}<span>点一下可以换常用模型，也可以直接输入模型名。</span></div>
      </div>
      <div class="model-actions"><button class="btn btn-primary" type="button">${icon('bolt', 19)} ${isError ? '重新保存并测试' : '保存并测试'}</button></div>
      ${status}
      <div class="model-note">${icon('info', 13)}<span>每家服务商分别保存；以后切换回来，不用重新填写。</span></div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Provider sheet ---------------- */
const PROVIDERS = [
  { id: 'deepseek', name: 'DeepSeek 官方', sub: 'deepseek-flash', badge: 'D', bg: 'linear-gradient(135deg,#6A84FF,#4057F5)', tag: '推荐', tagClass: 'rec' },
  { id: 'ark', name: '火山方舟 Agent Plan', sub: 'glm-5.3-flash', badge: '火', bg: 'linear-gradient(135deg,#3A7BFF,#14B4F8)', tag: '已实测', tagClass: 'tested' },
  { id: 'qwen', name: '通义千问', sub: 'qwen3-vl-plus · 阿里云百炼', badge: '通', bg: 'linear-gradient(135deg,#7F68FF,#5B48E8)' },
  { id: 'zhipu', name: '智谱 BigModel', sub: 'glm-4.6v-flash', badge: '智', bg: 'linear-gradient(135deg,#4D8BFF,#2463EB)' },
  { id: 'kimi', name: 'Kimi 月之暗面', sub: 'kimi-k3', badge: 'K', bg: 'linear-gradient(135deg,#30343B,#0F172A)' },
  { id: 'siliconflow', name: '硅基流动', sub: 'zai-org/GLM-5.3-Flash', badge: 'S', bg: 'linear-gradient(135deg,#A074FF,#6D3FE8)' },
  { id: 'openai', name: 'OpenAI', sub: 'gpt-6.3-astra', badge: 'O', bg: 'linear-gradient(135deg,#252F3D,#0B1220)' },
  { id: 'gemini', name: 'Google Gemini', sub: 'gemini-3.8-flash', badge: 'G', bg: 'linear-gradient(135deg,#5B8CFF,#9B6BFF)' },
  { id: 'custom', name: '自定义接口', sub: '自己的 OpenAI 兼容地址', badge: '＋', bg: '', custom: true }
];
function providerRows() {
  return PROVIDERS.map((p, i) => {
    const selected = i === 0;
    const tag = p.tag ? `<span class="p-tag ${p.tagClass}">${p.tag}</span>` : '';
    const badge = p.custom ? `<div class="p-badge custom">${icon('plus', 17)}</div>` : `<div class="p-badge" style="background:${p.bg}">${p.badge}</div>`;
    return `<div class="p-row ${selected ? 'selected' : ''}">
      ${badge}
      <div class="p-text"><div class="p-name">${p.name}${tag}</div><div class="p-sub">${p.sub}</div></div>
      ${selected ? `<div class="p-check">${icon('check', 14)}</div>` : '<div class="p-empty"></div>'}
    </div>`;
  }).join('');
}
function providersSheet() {
  return `<div class="screen provider-screen">
    ${statusbar()}
    <div class="behind">
      <div class="topbar">${backButton()}<h1>大模型设置</h1></div>
      <div class="body">
        <div class="intro"><p>小白点靠它看懂屏幕、决定下一步。截图只发给选中的服务商，用于当次决策；Key 只加密存在这台手机。</p></div>
        <div class="mini-label"><span>模型服务商</span><span class="tiny-hint">切换后各自记住 Key 和模型</span></div>
        <div class="provider-card">
          <div class="brand-badge" style="background:linear-gradient(135deg,#6680FF,#4057F5)">D</div>
          <div class="p-info"><div class="p-name">DeepSeek 官方</div><div class="p-meta">deepseek.com · 官方接口</div></div>
          <div class="switch-btn">更换${icon('chevron-down', 14)}</div>
        </div>
      </div>
    </div>
    <div class="scrim"></div>
    <div class="sheet">
      <div class="sheet-handle"></div>
      <div class="sheet-head"><h2>选择模型服务商</h2><p>切换后，每家各自记住 API Key 和模型，互不覆盖。预设的模型名可以手改。</p></div>
      <div class="sheet-list">${providerRows()}</div>
      <div class="sheet-foot">找不到？选「自定义接口」，填上自己的兼容地址即可。</div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Contacts ---------------- */
function contactCard(initial, avatarClass, name, wechat) {
  return `<div class="card contact-card">
    <div class="avatar ${avatarClass}">${initial}</div>
    <div class="contact-main"><div class="contact-name">${name}</div><div class="contact-wx">微信：${wechat}</div></div>
    <div class="chev">${icon('chevron-right', 21)}</div>
  </div>`;
}
function contactsScreen(state = 'list') {
  if (state === 'empty') {
    return `<div class="screen contacts-screen">
      ${statusbar()}
      <div class="topbar">${backButton()}<h1>常用联系人</h1></div>
      <div class="body">
        <p class="page-lead">长辈点「视频」后，会从这里选人。<br>最多添加 <b>8 位</b>。</p>
        <div class="empty-state">
          <div class="empty-ico">${icon('person-add', 31)}</div>
          <div class="empty-title">还没有常用联系人</div>
          <div class="empty-sub">先在微信里加好家人；然后回到这里，把 TA 的名字添进来。</div>
        </div>
        <div class="bottom-cta"><button class="btn btn-primary" type="button">${icon('person-add', 19)} 添加联系人</button></div>
      </div>
      ${gesture()}
    </div>`;
  }
  return `<div class="screen contacts-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>常用联系人</h1></div>
    <div class="body">
      <p class="page-lead">长辈点「视频」后，会从这里选人。<br>最多添加 <b>8 位</b>。</p>
      <div class="count-row"><span>已添加 2 位，还可以添加 6 位</span><span class="count-pill soft">2 / 8</span></div>
      ${contactCard('妈', 'orange', '妈妈', '妈妈')}
      ${contactCard('姐', 'teal', '姐姐', '姐姐')}
      <div class="contact-note">${icon('info', 14)}<span>点一位联系人可以修改；要删人，进入 TA 的资料页。</span></div>
      <div class="bottom-cta"><button class="btn btn-primary" type="button">${icon('person-add', 19)} 添加联系人</button></div>
    </div>
    ${gesture()}
  </div>`;
}
function contactEditScreen(state = 'add') {
  const bad = state === 'validation';
  const secondValue = bad ? '妈咪' : '';
  const secondBox = bad ? 'field-box invalid' : 'field-box placeholder';
  return `<div class="screen edit-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>${bad ? '修改联系人' : '添加联系人'}</h1></div>
    <div class="body">
      <p class="page-lead edit-lead">只有这里配置的家人，才会出现在长辈的视频菜单里。</p>
      <div class="card edit-card">
        <div class="f-label">长辈怎么称呼 TA？</div>
        <div class="${bad ? 'field-box' : 'field-box placeholder'}">${bad ? '妈妈' : '例如：妈妈'}</div>
        <div class="field-hint plain">这个称呼会显示在菜单里，也会被念出来。</div>
      </div>
      <div class="card edit-card">
        <div class="f-label">微信里显示的准确名字或备注</div>
        <div class="${secondBox}">${secondValue || '例如：妈妈'}</div>
        ${bad
          ? `<div class="field-hint error">${icon('info', 14)}<span>微信里没有找到「妈咪」，请填一字不差的显示名或备注。</span></div>`
          : `<div class="field-hint plain">必须和微信里显示的一字不差。为防重名，建议在微信里给 TA 设一个家人知道的备注。</div>`}
      </div>
      <div class="tip-card">${icon('info', 16)}<div><b>小提示</b>点开微信里 TA 的资料页，名字那一行是什么，这里就填什么。</div></div>
      <div class="bottom-cta"><button class="btn btn-primary" type="button">${icon('check', 19)} 保存联系人</button></div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- About ---------------- */
function aboutLine(ic, colorClass, text) {
  return `<div class="about-line">${icon(ic, 16, colorClass)}<span>${text}</span></div>`;
}
function aboutScreen() {
  return `<div class="screen about-screen">
    ${statusbar()}
    <div class="topbar">${backButton()}<h1>关于与当前能力</h1></div>
    <div class="body">
      <div class="brand-row">
        <div class="brandmark large"><img src="${LOGO_SRC}" alt="帮我点手机 Logo"></div>
        <div><div class="about-name">帮我点手机</div><div class="about-meta">TapForMe · 版本 0.1.0 · 原型</div></div>
        <div class="mit-chip">MIT</div>
      </div>
      <div class="about-label">现在能做什么</div>
      <div class="card about-card">
        ${aboutLine('check', 'ic-green', '小白点在屏幕上，拖动贴边；点开只有打车 / 视频')}
        ${aboutLine('video', 'ic-blue', '微信视频已演练到「视频通话」前，默认停下不会真拨')}
        ${aboutLine('message', 'ic-green', '常用联系人和语音播报；设置只保存在这台手机')}
      </div>
      <div class="about-label">还没做好</div>
      <div class="card about-card warn-card">
        ${aboutLine('info', 'ic-amber', '滴滴叫车仍是占位：不会叫车、下单或支付')}
        ${aboutLine('shield-check', 'ic-amber', '真实拨出默认关闭，还没有做真人验收')}
      </div>
      <div class="about-label">隐私与数据</div>
      <div class="card about-card">
        ${aboutLine('lock', 'ic-green', '截图只发给你配置的模型接口；应用不另设服务器，不收集统计')}
        ${aboutLine('key', 'ic-violet', 'API Key 用系统密钥库加密保存在本机，不会回显')}
      </div>
      <div class="card license-row">
        <div class="lic-ico">${icon('link', 18)}</div>
        <div><div class="lic-title">MIT License · 开源</div><div class="lic-sub">github.com/minyang2020/tap-for-me</div></div>
        <div class="lic-arrow">${icon('external', 16)}</div>
      </div>
      <div class="about-foot">TapForMe · 0.1.0 · 2026-12-31</div>
    </div>
    ${gesture()}
  </div>`;
}

/* ---------------- Registry ---------------- */
const SCREENS = {
  'home-ready': { no: '01', title: '首页 · 就绪', desc: '一个主按钮，直接叫出小白点和任务菜单', html: homeReady() },
  'home-not-ready': { no: '02', title: '首页 · 还差一点', desc: '准备工作变成一张 2 分钟就能做完的清单', html: homeNotReady() },
  'home-busy': { no: '03', title: '首页 · 正在办事', desc: '忙碌时只留「停下」；隐藏入口降级为一行小字', html: homeBusy() },
  'settings': { no: '04', title: '家人设置', desc: '四件事一张清单，状态一眼看清', html: settingsScreen(false) },
  'appearance': { no: '05', title: '小白点外观', desc: '默认用品牌 Logo，也可以从相册换成自己的图片', html: appearanceScreen('default') },
  'appearance-uploaded': { no: '06', title: '小白点外观 · 换成我的图片', desc: '选好立刻预览并生效；不满意可恢复默认 Logo', html: appearanceScreen('uploaded') },
  'crop': { no: '07', title: '调整图片', desc: '拖动与缩放，圆形框内就是小白点显示的样子', html: cropScreen() },
  'model': { no: '08', title: '大模型设置', desc: '常用服务商预设，只填 API Key 和模型', html: modelScreen('initial') },
  'providers': { no: '09', title: '切换模型服务商', desc: '底部弹层选择；每家分别记住 Key 和模型', html: providersSheet() },
  'contacts': { no: '10', title: '常用联系人', desc: '最多 8 位，长辈的视频菜单只认这里的人', html: contactsScreen('list') },
  'contact-edit': { no: '11', title: '添加联系人', desc: '两个字段，说清楚填什么、为什么要填准', html: contactEditScreen('add') },
  'about': { no: '12', title: '关于与当前能力', desc: '能做什么、还没做什么、数据去哪了', html: aboutScreen() }
};
const MAIN_KEYS = Object.keys(SCREENS);
const STATE_SCREENS = {
  'home-busy': SCREENS['home-busy'],
  'settings-complete': { no: 'S1', title: '家人设置 · 全部就绪', desc: '清单全绿，出现主按钮「开始使用」', html: settingsScreen(true) },
  'contacts-empty': { no: 'S2', title: '常用联系人 · 空状态', desc: '不施压，不编造内容；只给清楚的下一步', html: contactsScreen('empty') },
  'contact-validation': { no: 'S3', title: '修改联系人 · 校验错误', desc: '具体指出哪个值不对、怎么改', html: contactEditScreen('validation') },
  'model-saved': { no: 'S4', title: '大模型设置 · 保存成功', desc: '一次测试同时给出结果和耗时，不展示推理过程', html: modelScreen('saved') },
  'model-error': { no: 'S5', title: '大模型设置 · 调用失败', desc: '说清是 Key 无效，而不是笼统的「网络错误」', html: modelScreen('error') },
  'appearance-error': { no: 'S6', title: '小白点外观 · 图片无法使用', desc: '上传失败说清原因与可接受格式，原来的样子保持不变', html: appearanceScreen('error') }
};

function wrap(key) {
  const s = SCREENS[key] || STATE_SCREENS[key];
  return `<div class="phone-wrap" data-screen="${key}">
    <div class="phone-label"><span class="no">${s.no}</span><div><h3>${s.title}</h3><p>${s.desc}</p></div></div>
    <div class="phone">${s.html}</div>
  </div>`;
}

function pageHead(kicker, title, desc, date) {
  return `<div class="board-head">
    <div>
      <div class="board-kicker"><span class="mini-dot"></span>${kicker}</div>
      <h1>${title}</h1>
      <p>${desc}</p>
    </div>
    <div class="head-side">
      <div class="head-date">${date}</div>
      <div class="swatches"><span class="swatch"><i style="background:#FF964D"></i>暖橙 · 关怀</span><span class="swatch"><i style="background:#0F9D8A"></i>青绿 · 行动</span><span class="swatch"><i style="background:#F4F7FB"></i>呼吸白 · 留白</span></div>
    </div>
  </div>`;
}
const pageScript = `<script>
(function () {
  var params = new URLSearchParams(location.search);
  var only = params.get('only');
  if (!only) return;
  var wrap = document.querySelector('.phone-wrap[data-screen="' + only.replace(/[^a-z0-9-]/g, '') + '"]');
  if (!wrap) return;
  document.body.className = 'only';
  document.body.innerHTML = '';
  wrap.className = 'phone-wrap solo';
  document.body.appendChild(wrap);
})();
</script>`;

function doc(title, content) {
  return `<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${title}</title>
<link rel="stylesheet" href="mockups.css">
</head>
<body>
${content}
${pageScript}
</body>
</html>`;
}

const overview = `<div class="board">
  ${pageHead('TapForMe · Design Proposal 01', '帮我点手机 <em>App 页面设计稿</em>', '把原来堆在一页里的四件事，拆给该做这件事的人。七个页面、一个服务商选择弹层、首页的三种真实状态，以及小白点外观：默认用品牌 Logo，也可以换成自己从相册选的图片。暖橙色留给关怀和长辈，青绿色只给「可以行动」的地方。', '2026.12.31 · Prototype 0.3')}
  <div class="grid">${MAIN_KEYS.map(wrap).join('')}</div>
  <div class="board-foot"><span><b>帮我点手机 · TapForMe</b> / 视觉设计提案 v0.3（含模型服务商预设 · 小白点外观）</span><span>行为规则与验收见 docs/PRD-页面拆分-v0.3.md · 示例联系人与图片为虚构 · 尚未改应用代码</span></div>
</div>`;

const stateOrder = ['home-busy', 'settings-complete', 'contacts-empty', 'contact-validation', 'model-saved', 'model-error', 'appearance-error'];
const statesPage = `<div class="board states-board">
  ${pageHead('TapForMe · Design Proposal 01 / States', '同一页面，<em>其他该有的样子</em>', '不只是最好看的一帧：全部就绪、空联系人、校验失败、模型通/不通、图片打不开，都会明确告诉长辈或家人「现在是什么情况、下一步可以做什么」。', '2026.12.31 · Prototype 0.3')}
  <div class="grid">${stateOrder.map(wrap).join('')}</div>
  <div class="board-foot"><span><b>帮我点手机 · TapForMe</b> / 状态补充板</span><span>按钮、文案与错误恢复路径均已写入页面设计说明 · 本稿为视觉方案，不含真实用户数据</span></div>
</div>`;

const outDir = __dirname;
fs.writeFileSync(path.join(outDir, 'mockups.html'), doc('TapForMe · App 页面设计稿', overview), 'utf8');
fs.writeFileSync(path.join(outDir, 'states.html'), doc('TapForMe · 页面状态补充', statesPage), 'utf8');
console.log('wrote mockups.html and states.html; main screens:', MAIN_KEYS.length, 'extra states:', stateOrder.length);
