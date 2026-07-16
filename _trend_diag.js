const fs = require('fs');
const html = fs.readFileSync('server/src/main/resources/static/prototype.html', 'utf8');
const script = [...html.matchAll(/<script(?![^>]*src=)[^>]*>([\s\S]*?)<\/script>/g)][0][1];

// stub Leaflet
const stubLayer = { addTo(){return this;}, remove(){return this;}, on(){return this;}, fire(){return this;}, setOptions(){return this;}, setStyle(){return this;}, bindTooltip(){return this;}, openTooltip(){return this;}, closeTooltip(){return this;}, setUrl(){return this;}, setZIndex(){return this;}, bringToFront(){return this;}, getBounds(){return {getCenter:()=>({lat:23,lng:113})};}, getCenter(){return {lat:23,lng:113};}, getSize(){return {x:1000,y:600};}, invalidateSize(){return this;}, removeLayer(){return this;}, addLayer(){return this;}, hasLayer(){return false;}, removeControl(){return this;}, addControl(){return this;} };
globalThis.L = { map:()=>Object.assign({},stubLayer,{setView(){return this;},fitBounds(){return this;}}), tileLayer:()=>stubLayer, control:{zoom:()=>stubLayer}, geoJSON:()=>stubLayer, divIcon:()=>({}), marker:()=>stubLayer, Icon:()=>({}), Layer:{extend:(d)=>function(){return Object.assign({},stubLayer,d);}} };

// 加载真实 echarts
const echartsSrc = fs.readFileSync('server/src/main/resources/static/vendor/echarts.min.js','utf8');
globalThis.window = globalThis; // echarts 5 顶层环境检测
// echarts UMD 会检测 module.exports 或 window
const Module = { exports: {} };
const m = { exports: {} };
// 提供 canvas stub
globalThis.document = { createElement: () => ({ getContext: () => ({}, {measureText:()=>({width:10}), fillRect(){},fillText(){},clearRect(){},beginPath(){},arc(){},fill(){},stroke(){},moveTo(){},lineTo(){},save(){},restore(){},translate(){},rotate(){},scale(){}}), style:{}, setAttribute(){}, getBoundingClientRect(){return {width:380,height:380,left:0,top:0};}, appendChild(){}, width:380, height:380 }) };
const stubEl = { style:{}, classList:{add(){},remove(){},toggle(){},contains(){return false;}}, addEventListener(){}, removeEventListener(){}, dataset:{}, getAttribute(){}, setAttribute(){}, querySelector:()=>stubEl, querySelectorAll:()=>[], innerHTML:'', textContent:'', value:'0', checked:false, appendChild(){}, prepend(){}, getElementsByTagName:()=>[], getContext:()=>({}), set:()=>stubEl, getBounds:()=>({getCenter:()=>({lat:0,lng:0})}), fire(){}, invalidateSize(){}, removeLayer(){}, addLayer(){}, hasLayer:()=>false, getSize:()=>({x:1000,y:600}), firstChild:{nodeValue:''}, getBoundingClientRect:()=>({width:380,height:380,left:0,top:0}) };
globalThis.document.querySelector = ()=>stubEl;
globalThis.document.getElementById = ()=>stubEl;
globalThis.document.createElement = ()=>stubEl;
globalThis.document.addEventListener = ()=>{};
globalThis.document.documentElement = {};
globalThis.document.createDocumentFragment = ()=>({appendChild(){}});

const win = { addEventListener(){}, setInterval:()=>0, setTimeout:(f,t)=>{ try{typeof f==='function'&&f();}catch(e){console.log('TIMER ERR:',e.message)} return 0; }, clearTimeout(){}, clearInterval(){}, location:{search:''}, __pageErrors:[], requestAnimationFrame:(f)=>{ try{f();}catch(e){console.log('RAF ERR:',e.message)} return 0; }, cancelAnimationFrame:()=>{}, innerWidth:1000, innerHeight:600, devicePixelRatio:1 };

try {
  // run echarts in this context
  (new Function('window','module','exports','document', echartsSrc))(win, m, m.exports, globalThis.document);
  globalThis.echarts = m.exports || win.echarts;
  console.log('echarts loaded:', typeof globalThis.echarts, globalThis.echarts?'init:'+typeof globalThis.echarts.init:'');
} catch(e) { console.log('ECHARTS LOAD ERR:', e.message); }

// 去掉 boot 的 window load 监听（避免立即执行），但保留函数定义
let stripped = script.replace(/window\.addEventListener\('load'[\s\S]*$/, '');
stripped = stripped.replace(/setInterval\(updateClock[\s\S]*?updateClock\(\);/, '');
try {
  const f = new Function('window','document','console', stripped);
  f(win, globalThis.document, console);
  console.log('--- 脚本顶层执行 OK ---');
  // 模拟：有数据时 openDrawer(0) 再 switchDrawerTab('trend')
  if (typeof openDrawer === 'undefined') { console.log('openDrawer 未定义(顶层未暴露)'); }
} catch(e) { console.log('SCRIPT ERR:', e.message); console.log(e.stack.split('\n').slice(0,5).join('\n')); }
