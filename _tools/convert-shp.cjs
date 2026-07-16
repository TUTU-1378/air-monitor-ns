// One-off: 440305.shp (南山区街道界，已是 WGS84 经纬度) → WGS84 GeoJSON for the 南山区 prototype.
//   .shp 坐标即 lng/lat，无需重投影（FROM=TO=WGS84，proj4 恒等）；页面加载时再 WGS84→GCJ02。
//   源自 南山区边界_440305_Shapefile_(poi86.com).zip，解压至 _tools/nanshan_shp/。
const fs = require("fs");
const path = require("path");
const shapefile = require("shapefile");
const proj4 = require("proj4");

const SRC = "C:/Users/HONOR/ZCodeProject_nanshan/_tools/nanshan_shp/440305.shp";
const OUT = "C:/Users/HONOR/ZCodeProject_nanshan/server/src/main/resources/static/vendor/data/zhenjie.geojson";

// 南山区街道界 .shp 已是 WGS84 地理坐标（zip 内无 .prj；实测坐标在 lng113.78~114.02 / lat22.40~22.66），
// FROM=TO=WGS84 即 proj4 恒等，不重投影。
const FROM = "+proj=longlat +datum=WGS84 +no_defs";
const TO = "+proj=longlat +datum=WGS84 +no_defs";

function reprojectRing(ring) {
  const out = new Array(ring.length);
  for (let i = 0; i < ring.length; i++) {
    const [lng, lat] = proj4(FROM, TO, [ring[i][0], ring[i][1]]);
    out[i] = [+lng.toFixed(7), +lat.toFixed(7)];
  }
  return out;
}
function reprojectGeom(g) {
  if (g.type === "Polygon") {
    return { type: "Polygon", coordinates: g.coordinates.map(reprojectRing) };
  }
  if (g.type === "MultiPolygon") {
    return { type: "MultiPolygon", coordinates: g.coordinates.map(poly => poly.map(reprojectRing)) };
  }
  return g;
}

(async () => {
  const col = await shapefile.read(SRC, SRC.replace(/\.shp$/, ".dbf"), { encoding: "gbk" });
  console.log("原始 features:", col.features.length);
  // Inspect attribute keys from the first feature to find the town-name field.
  if (col.features[0]) console.log("属性字段:", JSON.stringify(Object.keys(col.features[0].properties)));

  const features = col.features.map(f => {
    const props = f.properties || {};
    // Keep likely name fields; collapse to a single `name`.
    const name = props.NAME || props.Name || props.name || props.镇名 || props.NAME_1 || Object.values(props).find(v => typeof v === "string" && v.trim()) || "";
    return {
      type: "Feature",
      properties: { name: String(name).trim() },
      geometry: reprojectGeom(f.geometry)
    };
  });

  const out = { type: "FeatureCollection", features };
  fs.writeFileSync(OUT, JSON.stringify(out));
  // quick bbox sanity
  let minLng = 180, maxLng = -180, minLat = 90, maxLat = -90;
  const walk = (c) => { for (const p of c) { minLng = Math.min(minLng, p[0]); maxLng = Math.max(maxLng, p[0]); minLat = Math.min(minLat, p[1]); maxLat = Math.max(maxLat, p[1]); } };
  for (const f of features) {
    const g = f.geometry;
    if (g.type === "Polygon") g.coordinates.forEach(walk);
    else g.coordinates.forEach(poly => poly.forEach(walk));
  }
  console.log("写出:", OUT);
  console.log("features:", features.length, "| 类型:", features[0] && features[0].geometry.type);
  console.log("WGS84 bbox: lng %.4f~%.4f  lat %.4f~%.4f", minLng, maxLng, minLat, maxLat);
  console.log("名称样例:", features.slice(0, 8).map(f => f.properties.name).join(" / "));
  console.log("文件大小(KB):", Math.round(fs.statSync(OUT).size / 1024));
})().catch(e => { console.error("转换失败:", e); process.exit(1); });
