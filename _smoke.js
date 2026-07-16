const fs = require('fs');
const html = fs.readFileSync('server/src/main/resources/static/prototype.html', 'utf8');
const script = [...html.matchAll(/<script(?![^>]*src=)[^>]*>([\s\S]*?)<\/script>/g)][0][1];
const stubLayer = {
  addTo() { return this; }, remove() { return this; }, on() { return this; },
  fire() { return this; }, setOptions() { return this; }, setStyle() { return this; },
  bindTooltip() { return this; }, openTooltip() { return this; },
  closeTooltip() { return this; }, setUrl() { return this; },
  setZIndex() { return this; }, bringToFront() { return this; }
};
function makeStubMap() {
  return Object.assign({}, stubLayer, {
    setView() { return this; }, fitBounds() { return this; },
    getCenter: () => ({ lat: 22.5, lng: 113.9 }),
    getBounds: () => ({ getCenter: () => ({ lat: 22.5, lng: 113.9 }) }),
    getSize: () => ({ x: 100, y: 100 }),
    invalidateSize() { return this; },
    removeLayer() { return this; }, addLayer() { return this; },
    hasLayer: () => false,
    removeControl() { return this; }, addControl() { return this; }
  });
}
globalThis.L = {
  map: () => makeStubMap(), tileLayer: () => stubLayer,
  control: { zoom: () => stubLayer }, geoJSON: () => stubLayer,
  divIcon: () => ({}), marker: () => stubLayer, Icon: () => ({}),
  Layer: { extend: (def) => function() { return Object.assign({}, stubLayer, def); } }
};
globalThis.echarts = { init: () => ({ setOption() {}, resize() {}, set: () => ({}) }) };
globalThis.NANSHAN_GEOJSON = { features: [] };
globalThis.NANSHAN_STREETS_GEOJSON = { features: [] };
const win = { addEventListener() {}, setInterval: () => 0, setTimeout: () => 0, clearInterval() {}, clearTimeout() {}, location: { search: '' }, __pageErrors: [], requestAnimationFrame: () => 0, cancelAnimationFrame: () => {} };
const stubEl = {
  style: { setProperty() {} },
  classList: { add() {}, remove() {}, toggle() {}, contains: () => false },
  addEventListener() {}, removeEventListener() {},
  dataset: {}, getAttribute() {}, setAttribute() {},
  querySelector: () => stubEl, querySelectorAll: () => [],
  innerHTML: '', textContent: '', value: '0', checked: false,
  appendChild() {}, prepend() {},
  getElementsByTagName: () => [], getContext: () => ({}),
  set: () => stubEl, getBounds: () => ({ getCenter: () => ({ lat: 0, lng: 0 }) }),
  fire() {}, invalidateSize() {},
  removeLayer() {}, addLayer() {},
  hasLayer: () => false, getSize: () => ({ x: 100, y: 100 }),
  getStats: () => ({ min: 0, max: 100, aqiMin: 0, aqiMax: 100 }),
  firstChild: { nodeValue: '' }
};
const doc = { querySelector: () => stubEl, querySelectorAll: () => [], getElementById: () => stubEl, addEventListener() {}, documentElement: {}, createDocumentFragment: () => ({}), createElement: () => stubEl };
try {
  const stripped = script.replace(/window\.addEventListener\('load'[\s\S]*$/, '');
  const f = new Function('window', 'document', 'console', stripped);
  f(win, doc, console);
  console.log('OK — top-level script ran without throwing.');
} catch (e) { console.log('RUNTIME:', e.message); console.log(e.stack); }
