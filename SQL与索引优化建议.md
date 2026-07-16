# 风场/空气站查询 SQL 与索引优化建议

## 一、所有 SQL 语句（完整版）

### 1. 站点列表（在线过滤）— findAllStations
```sql
SELECT POINT_CODE, POINT_NAME, REGION_CODE, REGION_NAME, POINT_TYPE,
       LONGITUDE, LATITUDE, REGIONTYPE, OLDNAME, POINT_TYPE1, IS_ENABLE
FROM TENV.T_CODE_STATION S
WHERE S.IS_ENABLE = '1'
  AND EXISTS (
    SELECT 1 FROM TENV.t_env_airdata_hour_point_ts_gd H
    WHERE H.pointcode = S.POINT_CODE
      AND H.monitortime = (SELECT MAX(monitortime) FROM TENV.t_env_airdata_hour_point_ts_gd)
      AND (H.pm25 IS NOT NULL OR H.pm10 IS NOT NULL OR H.so2 IS NOT NULL
           OR H.no2 IS NOT NULL OR H.co IS NOT NULL OR H.o3 IS NOT NULL)
  );
```

### 2. 小时数据 — 按时间点 findHourDataByTime / findLatestHourData / findRecentHourData
```sql
-- 共用列 + JOIN：
--   HOUR_BASE_COLUMNS =
--     A.monitortime, A.code_region AS regioncode, A.regionname, A.pointcode, A.pointname,
--     A.aqi, A.so2, A.no2, A.pm10, A.co, A.o3_8, A.o3, A.pm25,
--     A.iso2 AS so2_iaqi, A.ino2 AS no2_iaqi, A.ipm10 AS pm10_iaqi,
--     A.ico AS co_iaqi, A.io3_8 AS o3_8_iaqi, A.io3 AS o3_iaqi, A.ipm25 AS pm25_iaqi,
--     A.aqiprimpollute AS primpollute, A.status, A.updatetime,
--     A.longitude, A.latitude, A.no, A.nox, A.ino AS no_iaqi, A.inox AS nox_iaqi,
--     TO_CHAR(B.FS,'FM990.0') AS fs, B.FX AS fx, B.QW AS qw, B.SD AS sd, B.QY AS qy, B.YL AS yl, B.PM1 AS pm1
--   HOUR_FROM_JOIN =
--     FROM TENV.t_env_airdata_hour_point_ts_gd A
--     LEFT JOIN TENV.AIR_H_SRC B
--       ON A.monitortime = TO_DATE(B.monitortime, 'YYYY-MM-DD HH24:MI:SS')
--          AND A.pointcode = B.pointcode

-- (a) 指定时间点
SELECT <HOUR_BASE_COLUMNS> <HOUR_FROM_JOIN>
WHERE A.monitortime = ?;

-- (b) 最新小时
SELECT <HOUR_BASE_COLUMNS> <HOUR_FROM_JOIN>
WHERE A.monitortime = ?;   -- ? = SELECT MAX(monitortime) FROM TENV.t_env_airdata_hour_point_ts_gd

-- (c) 最近 N 小时
SELECT <HOUR_BASE_COLUMNS> <HOUR_FROM_JOIN>
WHERE A.monitortime > ? - NUMTODSINTERVAL(?, 'HOUR')
ORDER BY A.pointcode, A.monitortime;

-- (d) 按日期（1~24点）★ 较慢 5s
SELECT <HOUR_BASE_COLUMNS> <HOUR_FROM_JOIN>
WHERE A.monitortime >= ? AND A.monitortime < ?
ORDER BY A.pointcode, A.monitortime;
```

### 3. 最新时间查询
```sql
SELECT MAX(monitortime) FROM TENV.t_env_airdata_hour_point_ts_gd;
SELECT MAX(monitortime) FROM TENV.t_env_airdata_day_point_ts_gd;
```

### 4. 日数据 — findDayDataByTime / findLatestDayData / findRecentDayData
```sql
-- DAY_BASE_COLUMNS =
--   monitortime, code_region AS regioncode, regionname, pointcode, pointname,
--   pm25, ipm25 AS pm25_iaqi, pm10, ipm10 AS pm10_iaqi, co, ico AS co_iaqi,
--   o3, io3 AS o3_iaqi, o3_8, io3_8 AS o3_8_iaqi, so2, iso2 AS so2_iaqi, no2, ino2 AS no2_iaqi,
--   aqi, aqiprimpollute AS primpollute, status, updatetime, longitude, latitude,
--   no, nox, ino AS no_iaqi, inox AS nox_iaqi

-- (a) 指定日期（sargable 范围）
SELECT <DAY_BASE_COLUMNS> FROM TENV.t_env_airdata_day_point_ts_gd
WHERE monitortime >= TRUNC(?) AND monitortime < TRUNC(?) + 1;

-- (b) 最新日
SELECT <DAY_BASE_COLUMNS> FROM TENV.t_env_airdata_day_point_ts_gd WHERE monitortime = ?;

-- (c) 最近 N 天
SELECT <DAY_BASE_COLUMNS> FROM TENV.t_env_airdata_day_point_ts_gd
WHERE monitortime > ? - NUMTODSINTERVAL(?, 'DAY')
ORDER BY pointcode, monitortime;
```

### 5. 气象站 — findLatestWeatherStations / findRecentWeatherStations / findWeatherStationsByDate
```sql
-- COLS = S.OBTID, S.OBTNAME, S.LON, S.LAT, S.REGIONNAME, S.TYPE, H.DDATETIME, H.WD10DF, H.WD10DD

-- (a) 最新小时
SELECT <COLS> FROM THS_FORECAST.T_FS_QXZL_SYSCODE S
INNER JOIN THS_FORECAST.T_FS_QXZL_HOUR H ON H.OBTID = S.OBTID
WHERE H.DDATETIME = ?
  AND S.LON IS NOT NULL AND S.LAT IS NOT NULL;

-- (b) 最近 N 小时
SELECT <COLS> FROM THS_FORECAST.T_FS_QXZL_SYSCODE S
INNER JOIN THS_FORECAST.T_FS_QXZL_HOUR H ON H.OBTID = S.OBTID
WHERE H.DDATETIME > ?
  AND S.LON IS NOT NULL AND S.LAT IS NOT NULL;

-- (c) 按日期（1~24点）★ 很慢 15~24s
SELECT <COLS> FROM THS_FORECAST.T_FS_QXZL_SYSCODE S
INNER JOIN THS_FORECAST.T_FS_QXZL_HOUR H ON H.OBTID = S.OBTID
WHERE H.DDATETIME >= ? AND H.DDATETIME <= ?
  AND S.LON IS NOT NULL AND S.LAT IS NOT NULL;

-- 最新时间（DDATETIME 是 VARCHAR2）
SELECT MAX(DDATETIME) FROM THS_FORECAST.T_FS_QXZL_HOUR;
```

---

## 二、慢查询根因分析

| 查询 | 耗时 | 根因 |
|---|---|---|
| 空气站 bydate | 5~7s | LEFT JOIN AIR_H_SRC 用 `TO_DATE(B.monitortime,...)` 函数 → **JOIN 条件走不了索引**，对 B 表全表扫描 + 函数转换 |
| 气象站 bydate | 15~24s | `H.DDATETIME >= ? AND <= ?` 但 DDATETIME 是 **VARCHAR2**，范围比较需全表扫；JOIN OBTID 可能无索引 |
| recent/latest | 0.01s | 已有应用层缓存，命中即秒回 |

**核心问题**：
1. **AIR_H_SRC JOIN 用 TO_DATE 函数** → B 表 monitortime 索引失效，每次 JOIN 全表扫
2. **DDATETIME 是 VARCHAR2** → 范围查询 `>= <=` 无法用 B-Tree 索引（字符串比较虽可行但优化器可能不走索引）
3. **OBTID JOIN 可能无索引**

---

## 三、建议索引（DBA 执行）

### 空气站小时表 t_env_airdata_hour_point_ts_gd
```sql
-- monitortime 范围查询 + MAX + 等值查询（核心索引，应已有）
CREATE INDEX IDX_AIRHOUR_MTIME ON TENV.t_env_airdata_hour_point_ts_gd (monitortime);
-- pointcode + monitortime 复合（EXISTS 子查询、ORDER BY 用）
CREATE INDEX IDX_AIRHOUR_PC_MTIME ON TENV.t_env_airdata_hour_point_ts_gd (pointcode, monitortime);
```

### 气象表 AIR_H_SRC（JOIN 的右侧，TO_DATE 导致全扫）
```sql
-- 关键：让 TO_DATE(B.monitortime) JOIN 能走索引。
-- 方案A（推荐）：建函数索引
CREATE INDEX IDX_AIRHSRC_MTODATE ON TENV.AIR_H_SRC (TO_DATE(monitortime, 'YYYY-MM-DD HH24:MI:SS'));
-- 配合 pointcode
CREATE INDEX IDX_AIRHSRC_PC_MTODATE ON TENV.AIR_H_SRC (pointcode, TO_DATE(monitortime, 'YYYY-MM-DD HH24:MI:SS'));
```

### 气象站表 T_FS_QXZL_HOUR（DDATETIME 范围慢）
```sql
-- DDATETIME 范围查询索引（VARCHAR2 也能用 B-Tree 范围扫描）
CREATE INDEX IDX_QXZLHOUR_DDT ON THS_FORECAST.T_FS_QXZL_HOUR (DDATETIME);
-- OBTID JOIN 索引
CREATE INDEX IDX_QXZLHOUR_OBTID ON THS_FORECAST.T_FS_QXZL_HOUR (OBTID);
-- 复合（DDATETIME + OBTID，覆盖范围+JOIN）
CREATE INDEX IDX_QXZLHOUR_DDT_OBTID ON THS_FORECAST.T_FS_QXZL_HOUR (DDATETIME, OBTID);
```

### 气象站址表 T_FS_QXZL_SYSCODE
```sql
-- OBTID JOIN 索引
CREATE INDEX IDX_QXZLSYSCODE_OBTID ON THS_FORECAST.T_FS_QXZL_SYSCODE (OBTID);
```

### 日数据表 t_env_airdata_day_point_ts_gd
```sql
CREATE INDEX IDX_AIRDAY_MTIME ON TENV.t_env_airdata_day_point_ts_gd (monitortime);
CREATE INDEX IDX_AIRDAY_PC_MTIME ON TENV.t_env_airdata_day_point_ts_gd (pointcode, monitortime);
```

### 站点表 T_CODE_STATION
```sql
CREATE INDEX IDX_STATION_PCODE ON TENV.T_CODE_STATION (POINT_CODE);
```

---

## 四、应用层已做的优化

1. **缓存**：所有接口按 maxTime/date 缓存，重复请求秒回（latest/recent 已 0.01s）
2. **bydate 缓存**：按日期缓存，同日二次请求秒回（空气站 6.7s→0.01s 已验证）
3. **sargable 查询**：日数据用 `>= TRUNC + < TRUNC+1` 走索引
4. **预计算风场文件**：切日期直接读 JSON，不查库

---

## 五、优化优先级

| 优先级 | 措施 | 预期效果 |
|---|---|---|
| P0 | AIR_H_SRC 建 `TO_DATE(monitortime)` 函数索引 | 空气站 bydate 5s→<1s |
| P0 | T_FS_QXZL_HOUR 建 (DDATETIME, OBTID) 复合索引 | 气象站 bydate 24s→<2s |
| P1 | 收集统计信息 `DBMS_STATS.GATHER_TABLE_STATS` | 优化器选对执行计划 |
| P2 | 改 AIR_H_SRC.monitortime 为 DATE 类型（根治 TO_DATE） | 彻底解决 JOIN 全扫 |

建议先让 DBA 执行 P0 的两个索引，再测 bydate 耗时。
