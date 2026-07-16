// 离线预生成风场矢量网格：参考 station/station/pltuv_int.ncl 的 NCL vector 画法。
// 对每帧气象站 u/v 用客观分析插值(多重扫描半径 0.3/0.2/0.1°)插到 0.01° 网格，
// 市域掩膜(只留南山区市内)，输出每帧矢量网格 {lon,lat,u,v,ws}。
// 前端按 vcMinDistanceF(0.03°) 抽稀画 CurlyVector 箭头。
const fs = require('fs');
const path = require('path');

const API = 'http://localhost:8088/monitor';
const OUT_DIR = path.join(__dirname, '..', 'server', 'src', 'main', 'resources', 'static', 'vendor', 'data');
const OUT_DEFAULT = path.join(OUT_DIR, 'wind-field.json');  // 最近24h（默认加载）

// 南山区多边形（zhenjie.geojson → [lat,lng] 环）
const GEO = JSON.parse(fs.readFileSync(
  path.join(__dirname, '..', 'server', 'src', 'main', 'resources', 'static', 'vendor', 'data', 'zhenjie.geojson'), 'utf8'));
const RINGS = GEO.features.map(f => f.geometry.type === 'Polygon' ? f.geometry.coordinates[0] : f.geometry.coordinates[0][0]).filter(r => r.length);
const NANSHAN_RINGS = RINGS.map(r => r.map(c => [c[1], c[0]]));

let lon0 = 180, lat0 = 90, lon1 = -180, lat1 = -90;
for (const ring of NANSHAN_RINGS) for (const c of ring) {
  if (c[1] < lon0) lon0 = c[1]; if (c[1] > lon1) lon1 = c[1];
  if (c[0] < lat0) lat0 = c[0]; if (c[0] > lat1) lat1 = c[0];
}
console.log('南山区 bbox: lon[%s,%s] lat[%s,%s]', lon0.toFixed(3), lon1.toFixed(3), lat0.toFixed(3), lat1.toFixed(3));

// 射线法点-in-多边形（经纬度，含孔洞）
function inNanshan(lng, lat) {
  let inside = false;
  for (const ring of NANSHAN_RINGS) {
    let cnt = 0;
    for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
      const yi = ring[i][0], xi = ring[i][1], yj = ring[j][0], xj = ring[j][1];
      if ((yi > lat) !== (yj > lat)) {
        const xint = (xj - xi) * (lat - yi) / (yj - yi) + xi;
        if (lng < xint) cnt++;
      }
    }
    if (cnt & 1) inside = !inside;
  }
  return inside;
}

// 客观分析插值（近似 NCL obj_anal_ic_deprecated，多重扫描半径）。
// 对目标点，依次用半径 rscan 搜索站点，找到则用反距离加权，跳到下一点。
function objAnal(sArr, lng, lat, rscan) {
  for (const r of rscan) {
    let sumU = 0, sumV = 0, sumW = 0;
    let found = false;
    for (const s of sArr) {
      const dx = (lng - s.lng) * Math.cos(lat * Math.PI / 180);  // 经度修正
      const dy = lat - s.lat;
      const d = Math.hypot(dx, dy);
      if (d > r) continue;
      found = true;
      const w = 1 / (d * d + 1e-6);
      sumU += s.u * w; sumV += s.v * w; sumW += w;
    }
    if (found && sumW > 0) return { u: sumU / sumW, v: sumV / sumW };
  }
  return null;
}

function computeFrame(stations) {
  const sArr = stations.map(w => {
    const rad = w.dir * Math.PI / 180;
    return { lng: w.lng, lat: w.lat, u: -Math.sin(rad) * w.ws, v: -Math.cos(rad) * w.ws, ws: w.ws };
  }).filter(s => s.ws != null && !Number.isNaN(s.ws) && s.ws > 0.1 && Number.isFinite(s.u) && Number.isFinite(s.v));
  if (!sArr.length) return { grid: [], count: 0 };

  const rscan = [0.3, 0.2, 0.1];  // 多重扫描半径(度)，参考 NCL mscan
  const GSTEP = 0.015;
  const grid = [];
  for (let lat = lat0; lat <= lat1; lat += GSTEP) {
    for (let lng = lon0; lng <= lon1; lng += GSTEP) {
      if (!inNanshan(lng, lat)) continue;   // 市域掩膜
      const r = objAnal(sArr, lng, lat, rscan);
      if (!r) continue;
      const ws = Math.hypot(r.u, r.v);
      if (ws < 0.1) continue;
      grid.push([+lng.toFixed(4), +lat.toFixed(4), +r.u.toFixed(3), +r.v.toFixed(3), +ws.toFixed(2)]);
    }
  }
  return { grid, count: grid.length };
}

// 生成指定日期的风场文件 wind-field-YYYY-MM-DD.json，返回帧数。
async function generateByDate(dateStr) {
  const outFile = path.join(OUT_DIR, 'wind-field-' + dateStr + '.json');
  const res = await fetch(API + '/weather/stations/bydate?date=' + dateStr);
  if (!res.ok) { console.warn('  ' + dateStr + ' 接口失败: ' + res.status); return 0; }
  const records = await res.json();
  if (!records || !records.length) { console.warn('  ' + dateStr + ' 无数据'); return 0; }

  const byTime = {};
  for (const w of records) {
    if (!w.DDATETIME || w.LON == null || w.LAT == null || w.WD10DF == null || w.WD10DD == null) continue;
    (byTime[w.DDATETIME] = byTime[w.DDATETIME] || []).push({ lat: w.LAT, lng: w.LON, ws: w.WD10DF, dir: w.WD10DD });
  }
  const times = Object.keys(byTime).sort();
  if (!times.length) { console.warn('  ' + dateStr + ' 无有效帧'); return 0; }

  const frames = [];
  for (let i = 0; i < times.length; i++) {
    const { grid } = computeFrame(byTime[times[i]]);
    frames.push({ time: times[i], grid });
  }
  const out = { type: 'vector', date: dateStr, refMagnitude: 10, refLength: 0.038, minDistance: 0.03, frames };
  fs.writeFileSync(outFile, JSON.stringify(out));
  console.log('  %s: %d 帧, %d KB', dateStr, frames.length, Math.round(fs.statSync(outFile).size / 1024));
  return frames.length;
}

// 日期工具：格式化 YYYY-MM-DD
function fmtDate(d) {
  const y = d.getFullYear(), m = String(d.getMonth() + 1).padStart(2, '0'), day = String(d.getDate()).padStart(2, '0');
  return y + '-' + m + '-' + day;
}

(async () => {
  // 默认预生成最近 30 天（含今天）。命令行参数: node precompute-wind.cjs [天数] 或 node precompute-wind.cjs 2026-07-13
  const arg = process.argv[2];
  if (arg && /^\d{4}-\d{2}-\d{2}$/.test(arg)) {
    // 单日期
    console.log('生成单日期:', arg);
    await generateByDate(arg);
  } else {
    const days = arg ? parseInt(arg, 10) : 30;
    console.log('预生成最近 %d 天风场...', days);
    const today = new Date();
    let total = 0;
    for (let i = 0; i < days; i++) {
      const d = new Date(today);
      d.setDate(d.getDate() - i);
      const ds = fmtDate(d);
      const n = await generateByDate(ds);
      total += n;
    }
    console.log('完成。%d 天, 共 %d 帧', days, total);

    // 同时生成默认 wind-field.json（最近24h，供初始加载）
    console.log('生成默认 wind-field.json (最近24h)...');
    const res = await fetch(API + '/weather/stations/recent?hours=24');
    if (res.ok) {
      const records = await res.json();
      const byTime = {};
      for (const w of records) {
        if (!w.DDATETIME || w.LON == null || w.LAT == null || w.WD10DF == null || w.WD10DD == null) continue;
        (byTime[w.DDATETIME] = byTime[w.DDATETIME] || []).push({ lat: w.LAT, lng: w.LON, ws: w.WD10DF, dir: w.WD10DD });
      }
      const times = Object.keys(byTime).sort();
      const frames = [];
      for (const t of times) { const { grid } = computeFrame(byTime[t]); frames.push({ time: t, grid }); }
      fs.writeFileSync(OUT_DEFAULT, JSON.stringify({ type: 'vector', generated: new Date().toISOString(), refMagnitude: 10, refLength: 0.038, minDistance: 0.03, frames }));
      console.log('wind-field.json: %d 帧, %d KB', frames.length, Math.round(fs.statSync(OUT_DEFAULT).size / 1024));
    }
  }
})().catch(e => { console.error('失败:', e.message); process.exit(1); });
