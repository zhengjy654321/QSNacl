/* QSNACL 总部 App：注入社区网页的样式与小修正（可重复执行，只生效一次）
 * 1. 隐藏平台自动插入的右下角「AI 生成」角标
 * 2. 主题色换成棕黄系（只改颜色变量，网页结构不动）
 * 3. 底部导航改成圆角悬浮样式
 * 4. 学科标签重新配色，保证对比度（白字/白底文字均 ≥ 4.5:1）
 * 5. 图片预览里加「保存」按钮：在页面内取图（与页面加载图片的请求完全一致），交给 App 写入相册
 * 网页结构对不上时，选择器自然不生效，页面保持原样。
 */
(function () {
  if (window.__qsApply) { window.__qsApply(); return; }

  var CSS = [
    /* ---- 1. 平台角标 ---- */
    '[data-custom-element$="-watermark"],[data-custom-element$="-watermark-mobile"]{display:none!important;visibility:hidden!important;pointer-events:none!important}',

    /* ---- 2. 主题变量 ---- */
    ':root{',
    '--background:#F7F3EC;--foreground:#2A2118;--card-foreground:#2A2118;--popover-foreground:#2A2118;',
    '--primary:#8A6534;--primary-foreground:#FFFFFF;--ring:#8A6534;--chart-1:#8A6534;',
    '--accent:#C9A46C;--accent-foreground:#2A1F14;--chart-2:#C9A46C;',
    '--secondary:#F2ECE2;--secondary-foreground:#4E4234;--muted:#F2ECE2;--muted-foreground:#7A6C5A;',
    '--border:#EAE1D3;--input:#E6DCCC;',
    '--sidebar-primary:#8A6534;--sidebar-accent:#F2E6D2;--sidebar-accent-foreground:#6E4F26;--sidebar-ring:#8A6534;',
    '--shadow-color:#3A2A18;',
    /* 状态色加深：原「置顶」「提问」「日常」文字对比度不足 3:1 */
    '--warning:#9A4A0C;--status-question:#1D6A9E;--status-daily:#8A6534;',
    '--shadow-sm:0 2px 8px #3a2a180d,0 1px 2px #3a2a1808;--shadow:0 4px 16px #3a2a1810,0 1px 3px #3a2a1808;',
    '--shadow-card:0 2px 14px #3a2a180c,0 1px 3px #3a2a1808;',
    '}',
    /* 作为文字使用的强调色要深一些，保证在浅底上看得清 */
    '.text-accent{color:#8B5E26!important}',
    /* 等级徽章（原为橙色渐变底） */
    'span[style*="rgb(254, 244, 235)"]{background:linear-gradient(135deg,#FBF4E8,#F6ECDA)!important;box-shadow:inset 0 0 0 1px #E2CBA4!important}',
    /* 等级图标底、经验进度条（原为橙色 / 紫色写死在行内） */
    'div[style*="rgb(254, 233, 215)"]{background:linear-gradient(135deg,#F6EAD6,#EEDCBD)!important}',
    'div[style*="rgb(254, 233, 215)"] svg{color:#8B5E26!important}',
    /* 「待解答」：原为浅橙底白字，改为深色底浅金字，避免与学科色混淆 */
    '[style*="rgb(250, 147, 56)"]{background:#2A1F14!important;color:#EBD3A6!important}',
    'div[style*="rgb(105, 82, 224)"]{background:linear-gradient(90deg,#D3B27C,#8A6534)!important}',
    /* 页面底色：原来的淡紫光晕换成暖色 */
    '.app-bg{background:radial-gradient(80% 50% at 50% -20%,#EBDCC380,#0000),radial-gradient(60% 40% at 100% 10%,#F2E7D366,#0000),#F7F3EC!important}',

    /* ---- 3. 悬浮底栏 ---- */
    'nav.qs-tabbar,nav:has(>.fab-center){',
    'width:calc(100% - 28px)!important;max-width:560px!important;height:64px!important;',
    'bottom:calc(12px + env(safe-area-inset-bottom,0px))!important;',
    'border:1px solid rgba(255,255,255,.75)!important;border-radius:26px!important;',
    'background:rgba(255,253,249,.82)!important;',
    '-webkit-backdrop-filter:blur(18px) saturate(1.5);backdrop-filter:blur(18px) saturate(1.5);',
    'box-shadow:0 14px 34px -10px rgba(58,42,24,.30),0 3px 10px rgba(58,42,24,.07)!important}',
    'nav.qs-tabbar>div,nav:has(>.fab-center)>div{align-items:stretch!important;padding:0 6px!important}',
    'nav.qs-tabbar a,nav:has(>.fab-center) a{position:relative;isolation:isolate}',
    /* 选中项：浅棕黄圆角底，替代原来顶部的细线 */
    'nav .bottom-tab-active:before{top:8px!important;bottom:8px!important;left:10%!important;right:10%!important;width:auto!important;height:auto!important;',
    'transform:none!important;border-radius:16px!important;background:rgba(201,164,108,.20)!important;z-index:-1}',
    /* 中间加号：浅棕黄渐变 + 深色图标，带一圈白边 */
    '.fab-center{background:linear-gradient(135deg,#E2C691,#C9A46C 55%,#B08850)!important;color:#2A1F14!important;',
    'width:54px!important;height:54px!important;',
    'box-shadow:0 0 0 5px rgba(255,253,249,.95),0 10px 22px -4px rgba(138,101,52,.55)!important}',
    '.fab-center:hover{box-shadow:0 0 0 5px rgba(255,253,249,.95),0 14px 28px -6px rgba(138,101,52,.6)!important}',
    /* 页面底部留出悬浮底栏的位置 */
    'main.pb-16{padding-bottom:calc(92px + env(safe-area-inset-bottom,0px))!important}',

    /* ---- 4. 学科标签 ---- */
    '.subject-tag-outline{background:#FFFFFF;font-weight:600!important}',

    /* ---- 5. 图片预览：保存按钮 ---- */
    '.qs-save{position:absolute;top:8px;right:56px;z-index:20;height:40px;padding:0 16px 0 12px;display:flex;align-items:center;gap:6px;',
    'border:0;border-radius:999px;background:rgba(0,0,0,.6);color:#fff;font-size:14px;font-weight:600;letter-spacing:.04em;',
    '-webkit-backdrop-filter:blur(8px);backdrop-filter:blur(8px);-webkit-tap-highlight-color:transparent}',
    '.qs-save:active{background:rgba(0,0,0,.8)}',
    '.qs-save[disabled]{opacity:.7}',
    '.qs-save svg{width:18px;height:18px}',
    /* App 截取屏幕上的图片时，暂时隐藏预览上的按钮和页码 */
    'html.qs-capturing [role="dialog"] button,html.qs-capturing [role="dialog"] .rounded-full.bg-black\\/60{visibility:hidden!important}'
  ].join('');

  var SAVE_ICON = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">'
    + '<path d="M12 4v11M7 10l5 5 5-5M5 19h14"/></svg>';

  function hasNative() { return !!(window.QSNative && window.QSNative.saveImageData); }

  /** 预览弹窗：找到「关闭」按钮所在的容器，在旁边加「保存」按钮 */
  function addSaveButtons() {
    if (!hasNative()) return;
    var closes = document.querySelectorAll('[role="dialog"] button[aria-label="关闭"]');
    for (var i = 0; i < closes.length; i++) {
      var box = closes[i].parentNode;
      if (!box || box.querySelector('.qs-save') || !box.querySelector('img')) continue;
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'qs-save';
      btn.setAttribute('aria-label', '保存图片');
      btn.innerHTML = SAVE_ICON + '<span>保存</span>';
      btn.addEventListener('click', onSaveClick);
      box.appendChild(btn);
    }
  }

  function onSaveClick(e) {
    e.preventDefault(); e.stopPropagation();
    var btn = this;
    var img = btn.parentNode.querySelector('img');
    if (!img || btn.disabled) return;
    var label = btn.querySelector('span');
    btn.disabled = true; label.textContent = '保存中…';
    var done = function () { btn.disabled = false; label.textContent = '保存'; };
    saveImg(img).then(done, done);
  }

  /** 服务器上存的那一版（去掉显示用的缩放压缩参数） */
  function storedUrl(src) {
    try { var u = new URL(src, location.href); u.searchParams.delete('x-tos-process'); return u.toString(); }
    catch (e) { return src; }
  }

  function blobToDataUrl(b) {
    return new Promise(function (ok, bad) {
      var r = new FileReader();
      r.onload = function () { ok(r.result); };
      r.onerror = bad;
      r.readAsDataURL(b);
    });
  }

  /** 在页面里取图：带上登录信息，和网页自己加载图片的请求一样。必须真的是图片才算成功 */
  function fetchImage(url) {
    return fetch(url, { credentials: 'include' }).then(function (res) {
      var type = (res.headers.get('content-type') || '').toLowerCase();
      if (!res.ok || type.indexOf('image/') !== 0) throw new Error('not image: ' + res.status + ' ' + type);
      return res.blob();
    }).then(function (b) {
      if (!b || b.size < 100) throw new Error('empty');
      return blobToDataUrl(b);
    });
  }

  /** 兜底：把屏幕上已经显示出来的这张画到画布上导出 */
  function canvasImage(img) {
    return new Promise(function (ok, bad) {
      try {
        var w = img.naturalWidth, h = img.naturalHeight;
        if (!w || !h) return bad(new Error('not loaded'));
        var c = document.createElement('canvas');
        c.width = w; c.height = h;
        c.getContext('2d').drawImage(img, 0, 0);
        ok(c.toDataURL('image/jpeg', 0.95));
      } catch (e) { bad(e); }
    });
  }

  /** 图片在屏幕上实际显示的区域（去掉 object-contain 留出的空边），单位：网页像素 */
  function shownRect(img) {
    var r = img.getBoundingClientRect();
    var nw = img.naturalWidth, nh = img.naturalHeight;
    var x = r.left, y = r.top, w = r.width, h = r.height;
    if (nw && nh && w && h) {
      var s = Math.min(w / nw, h / nh);
      var cw = nw * s, ch = nh * s;
      x += (w - cw) / 2; y += (h - ch) / 2; w = cw; h = ch;
    }
    return [x, y, w, h].map(function (v) { return Math.round(v * 100) / 100; }).join(',');
  }

  function saveImg(img) {
    var shown = img.currentSrc || img.src;
    var stored = storedUrl(shown);
    var errs = [];
    var step = function (name, fn) {
      return function () {
        return fn().then(function (d) { return { data: d, how: name }; },
          function (e) { errs.push(name + '：' + String(e && e.message || e)); throw e; });
      };
    };
    var tryStored = step('网页取服务器版', function () { return fetchImage(stored); });
    var tryShown = step('网页取预览版', function () { return stored === shown ? Promise.reject('同上') : fetchImage(shown); });
    var tryCanvas = step('网页导出画面', function () { return canvasImage(img); });
    return tryStored().catch(tryShown).catch(tryCanvas).then(function (r) {
      window.QSNative.saveImageData(r.data, r.how, errs.join('\n'));
    }, function () {
      // 网页里都拿不到：交给 App 自己下载，再不行就截取屏幕上显示的这张
      window.QSNative.saveImageNative(stored, shown, errs.join('\n'), shownRect(img), String(window.devicePixelRatio || 1));
    });
  }

  var SUBJECT = {
    '语文': '#B83B3B', '数学': '#2F5DA8', '英语': '#0E7490', '物理': '#4F46A5', '化学': '#7E3FA0',
    '生物': '#3F7F3A', '政治': '#A8326A', '历史': '#B4531A', '地理': '#0F766E', '综合': '#5C5346'
  };

  function ensureStyle() {
    if (document.getElementById('qs-theme')) return;
    var s = document.createElement('style');
    s.id = 'qs-theme';
    s.textContent = CSS;
    (document.head || document.documentElement).appendChild(s);
  }

  function recolor(el, outline) {
    var c = SUBJECT[(el.textContent || '').trim()];
    if (!c) return;
    if (outline) {
      if (el.style.color !== hexToRgb(c)) {
        el.style.setProperty('color', c);
        el.style.setProperty('border-color', c + '55');
      }
    } else if (el.style.backgroundColor !== hexToRgb(c)) {
      el.style.setProperty('background-color', c);
    }
  }

  var rgbCache = {};
  function hexToRgb(h) {
    if (rgbCache[h]) return rgbCache[h];
    var n = parseInt(h.slice(1), 16);
    return (rgbCache[h] = 'rgb(' + (n >> 16) + ', ' + ((n >> 8) & 255) + ', ' + (n & 255) + ')');
  }

  function apply() {
    try {
      ensureStyle();
      var fabs = document.querySelectorAll('nav > .fab-center');
      for (var i = 0; i < fabs.length; i++) fabs[i].parentNode.classList.add('qs-tabbar');
      var a = document.querySelectorAll('.subject-tag');
      for (var j = 0; j < a.length; j++) recolor(a[j], false);
      var b = document.querySelectorAll('.subject-tag-outline');
      for (var k = 0; k < b.length; k++) recolor(b[k], true);
      addSaveButtons();
    } catch (e) {}
  }

  window.__qsApply = apply;
  apply();

  var pending = false;
  function schedule() {
    if (pending) return;
    pending = true;
    (window.requestAnimationFrame || setTimeout)(function () { pending = false; apply(); });
  }
  try {
    new MutationObserver(schedule).observe(document.documentElement, {
      childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class']
    });
  } catch (e) {}
})();
