# 大气微站功能优化 · HTML 高保真原型

基于《大气微站功能优化简介.docx》需求文档设计的交互式原型，覆盖三大功能模块。

## 版本说明

- **prototype.html** — 佛山版本，从 Oracle 数据库实时加载数据（由 Spring Boot 静态资源在 `http://localhost:8088/prototype.html` 提供）

> 原型阶段的 Mock 数据与南山备份页面已在重构中移除，前端不再有任何回退假数据；Oracle 不可用时会在页面上显式报错。

## 快速启动

### 配置并启动

1. **配置 Oracle 连接（必填）**

   `application.yml` 不再内置任何主机 / 账号 / 密码默认值，必须通过环境变量提供，否则启动即失败：

   ```bash
   set ORACLE_HOST=your_host
   set ORACLE_PORT=1521
   set ORACLE_SERVICE=your_service
   set ORACLE_USER=your_user
   set ORACLE_PASSWORD=your_password
   ```

2. **启动后端服务**

   ```bash
   cd server
   mvn spring-boot:run
   ```

   首次运行会自动下载依赖（需要 JDK 8+）。

3. **打开前端页面**

   浏览器访问 `http://localhost:8088/prototype.html`（前端与后端同源，`/api` 相对路径直连后端）。

## 文件清单

```
ZCodeProject/
├── server/                     # Spring Boot 后端（同时托管前端静态资源）
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/example/air/
│       │   ├── AirApplication.java
│       │   ├── controller/AirDataController.java
│       │   ├── service/AirDataService.java
│       │   ├── repository/AirDataRepository.java
│       │   └── dto/
│       │       ├── AirDataDto.java
│       │       ├── StationDto.java
│       │       ├── HourDataDto.java
│       │       └── DayDataDto.java
│       └── resources/
│           ├── application.yml
│           └── static/                  # 前端唯一来源
│               ├── prototype.html
│               └── vendor/
│                   ├── leaflet.js
│                   ├── leaflet.css
│                   ├── echarts.min.js
│                   └── data/
│                       └── foshan.json   # 佛山市边界 GeoJSON
├── _smoke.js                   # 前端内联脚本冒烟测试
├── jdk-switch.bat / .ps1       # JDK 切换辅助脚本
└── README.md
```

## 后端 API 接口

| 接口 | 说明 | 数据来源（基表，绕过视图） |
|------|------|------------------|
| `GET /api/stations` | 全部启用站点列表（10 分钟缓存） | `T_CODE_STATION` |
| `GET /api/airdata/hour?monitorTime=YYYY-MM-DDTHH:MM:SS` | 指定小时数据 | `t_env_airdata_hour_point_ts_gd` + `AIR_H_SRC`（气象） |
| `GET /api/airdata/hour/latest` | 每个站点最新一条小时数据（按 maxTime 缓存） | 同上 |
| `GET /api/airdata/hour/recent?hours=24` | 最近 N 小时数据（按 maxTime+hours 缓存） | 同上 |
| `GET /api/airdata/day?monitorTime=YYYY-MM-DD` | 指定日期数据（sargable 范围查询） | `t_env_airdata_day_point_ts_gd` |
| `GET /api/airdata/day/latest` | 每个站点最新一条日数据（按 maxTime 缓存） | 同上 |
| `GET /api/airdata/day/recent?days=30` | 最近 N 天数据（按 maxTime+days 缓存） | 同上 |

> 直接查基表而非视图，绕过视图的函数计算开销；小时数据 `LEFT JOIN AIR_H_SRC` 取气象要素（FS/FX/QW/SD/QY/YL/PM1）。`MAX(monitortime)` 与对应结果集均有 5 分钟级缓存，相同 maxTime 期间不重复查库。

## 数据表结构

### t_env_airdata_hour_point_ts_gd（小时数据）

包含字段：`monitortime`, `code_region`, `regionname`, `pointcode`, `pointname`, `aqi`, `so2`, `no2`, `pm10`, `co`, `o3_8`, `o3`, `pm25`, 及对应的 `i*`（IAQI）字段，`no`, `nox`, `aqiprimpollute`, `status`, `updatetime`, `longitude`, `latitude`。气象要素 `FS/FX/QW/SD/QY/YL/PM1` 来自 `AIR_H_SRC`。AQI 等级（`AQILEVEL/AQILEVELINDEX/AQILEVELSTATE`）基表无此字段，由后端按 AQI 计算。

### t_env_airdata_day_point_ts_gd（日数据）

包含字段：`monitortime`, `code_region`, `regionname`, `pointcode`, `pointname`, `pm25`, `pm10`, `co`, `o3`, `o3_8`, `so2`, `no2`, `aqi`, 及对应 `i*`（IAQI）字段，`no`, `nox`, `aqiprimpollute`, `status`, `updatetime`, `longitude`, `latitude`。

### T_CODE_STATION（站点信息）

包含字段：`POINT_CODE`, `POINT_NAME`, `REGION_CODE`, `REGION_NAME`, `POINT_TYPE`, `LONGITUDE`, `LATITUDE`, `IS_ENABLE` 等。

## 功能模块

### ① 大气微站态势图（对应需求功能 1）

- 高德底图（电子地图 / 卫星影像）+ 监测点位（带实时 AQI 数值）
- **三种渲染模式可切换**：
  - **点位图**：圆形彩色标记，悬停放大，点击展开侧边详情
  - **热力图**：基于 AQI 强度的平滑核密度渲染
  - **态势等值面**：IDW（反距离加权）插值算法
- 因子切换：O₃ / PM2.5 / PM10 / NO₂ / SO₂ / CO / AQI
- 左侧站点列表支持按 AQI 等级着色
- 右下角图例动态显示当前浓度范围

### ② 多时间尺度分析（对应需求功能 3）

- **实时监测面板**：中央六边形 AQI 仪表 + 6 项污染物数据
- **多时间尺度 Tab**：分钟 / 小时 / 日 / 月 / 年
- **同步联动**：6 种污染物 + AQI 趋势线在同一图上

### 共享：站点详情侧边抽屉

- 基础信息、24 小时 AQI sparkline、6 因子快读
- 「变化特征」Tab：污染物浓度与气象要素趋势图

## 视觉规范

| 名称 | 颜色 | 用途 |
|------|------|------|
| 背景深色 | `#06101c → #0d2137` | 主背景渐变 |
| 主色调 | `#00e5ff`（青）| 描边、激活态、数值 |
| 健康 | `#00d4a0` | 优级 AQI |
| 良好 | `#ffd000` | 良级 AQI |
| 轻度 | `#ff7e00` | 轻度污染 |
| 中度 | `#ff3a3a` | 中度污染 |
| 重度 | `#8f3f97` | 重度污染 |
| 严重 | `#7e0023` | 严重污染 |

## 技术栈

| 组件 | 库 | 加载方式 |
|------|-----|----------|
| 地图 | Leaflet 1.9.4 | 本地 vendor/ |
| 图表 | ECharts 5.5.0 | 本地 vendor/ |
| 后端 | Spring Boot 2.7.18 | Maven |
| 数据库 | Oracle | JDBC |

## 已知限制

- 后端需要 JDK 8+ 运行
- 高德瓦片需要联网
- 浏览器要求支持 ES2017+（Chrome 60+ / Edge 79+ / Firefox 60+）
