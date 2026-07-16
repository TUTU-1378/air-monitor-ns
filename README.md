# 南山区大气微站监测应用

基于 Spring Boot + Leaflet 的南山区大气微站监测系统，连本地达梦数据库（schema `DW_AIR`）。
高德底图 + AQI 点位图 / IDW 态势等值面 / 风场矢量场，支持多时间尺度分析与站点详情。

> 前身是佛山（Oracle）版本，已整库切换为南山区（达梦）。坐标统一为 WGS-84（站点 + 边界 + 风场网格），
> 前端渲染时按高德瓦片（GCJ-02）做一次性 WGS84→GCJ02 转换对齐。

---

## 快速开始

### 1. 克隆

```bash
git clone https://github.com/TUTU-1378/air-monitor-ns.git
cd air-monitor-ns
```

### 2. 配置达梦数据库连接（必填）

仓库**不包含** `application.yml`（含本地库密码，已被 `.gitignore` 排除）。
复制脱敏模板并填入实际凭据：

```bash
cp server/src/main/resources/application.yml.example server/src/main/resources/application.yml
```

编辑 `server/src/main/resources/application.yml`，填入达梦连接信息：

```yaml
spring:
  datasource:
    url: jdbc:dm://localhost:5236        # 达梦库地址
    username: SYSDBA                      # 或你的库账号
    password: '你的达梦密码'              # 含特殊字符用单引号包裹
    driver-class-name: dm.jdbc.driver.DmDriver
```

> 数据库需为南山区 schema `DW_AIR`，含表：`T_BAS_STATION`（站点）、
> `T_ENV_AUTOMONI_HOUR`（空气质量小时）、`T_ENV_AUTOMONI_WEATHER_HOUR`（气象小时）、
> `T_ENV_AUTOMONI_DAY`（日数据）。表结构见下方「数据表结构」。

### 3. 构建并启动

```bash
cd server
mvn clean package -DskipTests      # 首次会拉取达梦驱动依赖
java -jar target/air-oracle-server-0.0.1-SNAPSHOT.war
```

- 需要 **JDK 8+**、**Maven 3.6+**
- 默认端口 **8088**（`application.yml` → `server.port`）
- 启动后 `WindFieldPrecomputeTask` 会自动预生成最近 40 天的风场 / 小时数据缓存文件

### 4. 打开页面

浏览器访问 **http://localhost:8088/prototype.html**

> 高德底图瓦片需要联网。首次加载建议 **Ctrl+Shift+R 硬刷新**，避免浏览器缓存旧版页面。

---

## 目录结构

```
air-monitor-ns/
├── server/                                  # Spring Boot 后端（同时托管前端静态资源）
│   ├── pom.xml                              # 依赖：Spring Boot 2.7 + 达梦 DmJdbcDriver18
│   └── src/main/
│       ├── java/com/example/air/
│       │   ├── AirApplication.java          # 启动类
│       │   ├── controller/                  # REST 接口（前缀 /monitor）
│       │   ├── service/                     # 业务层
│       │   ├── repository/                  # SQL（查 DW_AIR 三表 + 站点 JOIN）
│       │   ├── task/                        # WindFieldPrecomputeTask 风场预计算定时任务
│       │   ├── config/                      # 静态资源 / 输出目录配置
│       │   └── dto/                         # 数据传输对象
│       └── resources/
│           ├── application.yml.example      # 脱敏配置模板（application.yml 已 gitignore）
│           └── static/                      # 前端唯一来源
│               ├── prototype.html           # 单页应用
│               └── vendor/
│                   ├── leaflet.js / leaflet.css
│                   ├── echarts.min.js
│                   └── data/
│                       └── zhenjie.geojson  # 南山区街道界（WGS-84，由 convert-shp.cjs 生成）
├── _tools/                                  # 构建/转换工具脚本
│   ├── convert-shp.cjs                      # 440305.shp → zhenjie.geojson
│   └── precompute-wind.cjs                  # 风场预计算（离线）
├── station/                                 # NCL 绘图脚本（站点风场/污染物）
└── README.md
```

**未纳入版本控制**（见 `.gitignore`，均为生成物或本地配置）：
- `server/target/` — Maven 构建产物
- `server/src/main/resources/static/vendor/data/air-hour-*.json`、`wind-field-*.json` — 启动时自动重生成
- `server/src/main/resources/application.yml` — 含密码，用 `application.yml.example` 替代
- `server/run-local.bat` — 本机启动脚本
- 压缩包、Tomcat 目录、shapefile 二进制（`*.shp/*.shx/*.dbf` 等）

---

## 后端 API 接口

所有接口前缀 `/monitor`（控制器 `@RequestMapping("/monitor")`）：

| 接口 | 说明 |
|------|------|
| `GET /monitor/stations` | 全部启用站点列表 |
| `GET /monitor/stations/grouped` | 按监测网络分组的站点 |
| `GET /monitor/airdata/hour?monitorTime=YYYY-MM-DDTHH:MM:SS` | 指定小时空气质量数据 |
| `GET /monitor/airdata/hour/latest` | 每站点最新一小时数据 |
| `GET /monitor/airdata/hour/recent?hours=24` | 最近 N 小时数据 |
| `GET /monitor/airdata/hour/bydate?date=YYYY-MM-DD` | 指定日期全天小时数据 |
| `GET /monitor/airdata/day?monitorTime=YYYY-MM-DD` | 指定日数据 |
| `GET /monitor/airdata/day/latest` | 每站点最新一天数据 |
| `GET /monitor/airdata/day/recent?days=30` | 最近 N 天数据 |
| `GET /monitor/weather/stations` | 最新气象站数据（风场用） |
| `GET /monitor/weather/stations/recent` | 最近气象站数据 |
| `GET /monitor/weather/stations/bydate?date=YYYY-MM-DD` | 指定日期气象站 |
| `GET /monitor/cache/warm` | 手动触发风场缓存预热 |
| `GET /monitor/aqi/levels` | AQI 国标静态断点 |
| `GET /monitor/cache/dates` | 缓存覆盖的日期范围 |

> 小时/日数据均 `LEFT JOIN T_BAS_STATION` 取站点经纬度；小时数据再 `LEFT JOIN T_ENV_AUTOMONI_WEATHER_HOUR`
> 取气象要素（风速/风向/温度/湿度/气压/降水）。按 `MAX(MONITORTIME)` 做缓存，相同 maxTime 期间不重复查库。

---

## 数据表结构（达梦 DW_AIR）

### T_BAS_STATION（站点信息 / 坐标）
`POINT_CODE`(PK), `POINT_NAME`, `REGION_CODE`, `REGION_NAME`, `POINT_TYPE`, `POINT_TYPE_NAME`,
`DISTRICT_CODE`, `STREET_CODE`, `STREET_NAME`, `LONGITUDE`, `LATITUDE`, `IS_ENABLE`

### T_ENV_AUTOMONI_HOUR（空气质量小时）
`MONITORTIME`(PK), `POINT_CODE`(PK), `REGION_CODE/NAME`, `POINT_NAME/TYPE`,
`PM25/PM25_IAQI`, `PM10/PM10_IAQI`, `SO2/SO2_IAQI`, `NO2/NO2_IAQI`, `CO/CO_IAQI`, `O3/O3_IAQI`, `O3_8/O3_8_IAQI`,
`AQI`, `AQILEVEL`, `AQILEVELINDEX`, `AQILEVELSTATE`, `PRIMPOLLUTE`, `CHECK_STATUS`, `NO`, `TVOC`, `PM1`, `CO2`, `SYS_UPDATE_TIME`
（无经纬度，须 JOIN 站点表）

### T_ENV_AUTOMONI_WEATHER_HOUR（气象小时）
`MONITORTIME`(PK), `POINT_CODE`(PK), `REGION_CODE/NAME`, `POINT_NAME/TYPE`,
`WINDDIR`(风向), `WINDSPEED`(风速/蒲福等级), `TEMPERATURE`, `RELATIVE_HUMIDITY`, `PRESSURE`, `PRECIPITATION` 等
（无经纬度，须 JOIN 站点表）

### T_ENV_AUTOMONI_DAY（日数据）
列同小时表结构（PM25/PM10/.../AQI/PRIMPOLLUTE/CHECK_STATUS/SYS_UPDATE_TIME + JOIN 站点经纬度 + NO）

> 区域码：南山区 `DISTRICT_CODE='440305'`（深圳 `440300`）。
> 风列映射：`WINDSPEED←风速`、`WINDDIR←风向`。

---

## 功能模块

### ① 大气微站态势图
- 高德底图（电子地图 / 卫星影像）+ 监测点位（带实时 AQI 数值）
- **渲染模式**：点位图 / IDW 态势等值面（反距离加权插值）/ 风场矢量场
- 因子切换：O₃ / PM2.5 / PM10 / NO₂ / SO₂ / CO / AQI
- 左侧站点列表按 AQI 等级着色，右下角图例显示浓度范围

### ② 多时间尺度分析
- 实时监测面板：六边形 AQI 仪表 + 6 项污染物
- 多时间尺度 Tab：分钟 / 小时 / 日 / 月 / 年
- 6 种污染物 + AQI 趋势线同步联动

### 共享：站点详情侧边抽屉
- 基础信息、24 小时 AQI sparkline、6 因子快读
- 「变化特征」Tab：污染物浓度与气象要素趋势图

---

## 坐标系说明（重要）

| 数据 | 坐标系 | 处理 |
|------|--------|------|
| 站点坐标（DB `T_BAS_STATION`） | WGS-84 | 前端 `wgs84ToGcj02()` 转一次 |
| 街道边界（`zhenjie.geojson`） | WGS-84 | 加载时 `shiftGeojsonToGcj02()` 转一次 |
| 风场网格（预计算 JSON） | WGS-84 | 渲染时转一次 |
| 高德瓦片底图 | GCJ-02 | —— |

所有 overlay 统一在**渲染时转一次** GCJ-02 对齐高德瓦片。注意 `shiftGeojsonToGcj02`
对同一 geo 对象只能调一次（边界与街道界共用同一对象，调两次会造成双转换偏移）。

---

## 技术栈

| 组件 | 库 | 说明 |
|------|-----|------|
| 后端 | Spring Boot 2.7.18 | Maven，JDK 8+ |
| 数据库 | 达梦 DM8 | `com.dameng:DmJdbcDriver18`，兼容 Oracle 语法 |
| 地图 | Leaflet 1.9.4 | 本地 vendor/，高德瓦片 |
| 图表 | ECharts 5.5.0 | 本地 vendor/ |

## 已知限制
- 后端需要 JDK 8+ 运行
- 高德瓦片需要联网
- 浏览器要求支持 ES2017+（Chrome 60+ / Edge 79+ / Firefox 60+）
- 切到预计算范围外（>40 天前）的历史日期会回退实时查库，加载较慢
