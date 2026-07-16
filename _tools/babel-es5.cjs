// 把 prototype.html 内联 <script> 用 Babel 转 ES5，并注入 polyfill，
// 适配国产自主内核浏览器(UOS/麒麟/龙井/奇安信信测，老 WebKit/Blink)。
// 输出 prototype.html（原地替换内联脚本），vendor 库不动。
const fs = require('fs');
const path = require('path');
const Babel = require('@babel/standalone');

const HTML = path.join(__dirname, '..', 'server', 'src', 'main', 'resources', 'static', 'prototype.html');
const COREJS = path.join(__dirname, 'node_modules', 'core-js-bundle', 'minified.js');

let html = fs.readFileSync(HTML, 'utf8');

// 1) 提取内联 <script>（无 src 的）
const scriptRe = /<script>([\s\S]*?)<\/script>/g;
let m, inline = null, inlineSpan = null;
while ((m = scriptRe.exec(html))) {
  inline = m[1];
  inlineSpan = [m.index, m.index + m[0].length];
  break;  // 只取第一个内联 script
}
if (!inline) { console.error('未找到内联 script'); process.exit(1); }
console.log('内联脚本字符数:', inline.length);

// 2) Babel 转译。目标 chrome 70（贴合统信 UOS 浏览器内核）：
//    只转新语法(?. ?? 等)，保留箭头函数/let/const(UOS 已支持)，避免过度转译。
let es5;
try {
  const out = Babel.transform(inline, {
    presets: [['env', { targets: { chrome: 70 }, modules: false, loose: true }]],
  });
  es5 = out.code;
} catch (e) {
  console.error('Babel 转换失败:', e.message);
  process.exit(1);
}
console.log('ES5 转换后字符数:', es5.length);

// 3) 构造替换块：core-js polyfill + fetch polyfill + 转译后 ES5
const corejsCode = fs.readFileSync(COREJS, 'utf8');

// 轻量 fetch polyfill（老内核无 fetch 时用 XHR 兜底）
const fetchPolyfill = `
if (typeof window.fetch !== 'function') {
  window.fetch = function(url, opts) {
    opts = opts || {};
    return new Promise(function(resolve, reject) {
      var xhr = new XMLHttpRequest();
      xhr.open(opts.method || 'GET', url);
      if (opts.headers) { for (var k in opts.headers) xhr.setRequestHeader(k, opts.headers[k]); }
      xhr.onload = function() {
        var ok = xhr.status >= 200 && xhr.status < 300;
        resolve({ ok: ok, status: xhr.status, statusText: xhr.statusText,
          json: function() { return Promise.resolve(JSON.parse(xhr.responseText)); },
          text: function() { return Promise.resolve(xhr.responseText); } });
      };
      xhr.onerror = function() { reject(new TypeError('Network request failed')); };
      xhr.send(opts.body || null);
    });
  };
}
`;

const newBlock = '<script>\n/* core-js polyfill (国产老内核兼容) */\n' + corejsCode + '\n' +
  '/* fetch polyfill */\n' + fetchPolyfill + '\n' +
  '/* app code (Babel ES5) */\n' + es5 + '\n</script>';

// 4) 替换第一个内联 script
html = html.slice(0, inlineSpan[0]) + newBlock + html.slice(inlineSpan[1]);

fs.writeFileSync(HTML, html, 'utf8');
console.log('写出:', HTML);
console.log('完成。新文件大小: %d KB', Math.round(Buffer.byteLength(html) / 1024));
