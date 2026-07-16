# 带参数 SQL 清单（可直接在 PL/SQL Developer / SQL 工具执行）

> 参数占位符 `?` 已替换为示例值，便于直接执行验证耗时。
> 列定义展开为完整 SQL，可直接复制运行。

---

## 一、空气站小时数据（t_env_airdata_hour_point_ts_gd + AIR_H_SRC）

### 列定义（HOUR_BASE_COLUMNS，所有小时查询共用）
```
A.monitortime, A.code_region AS regioncode, A.regionname, A.pointcode, A.pointname,
A.aqi, A.so2, A.no2, A.pm10, A.co, A.o3_8, A.o3, A.pm25,
A.iso2 AS so2_iaqi, A.ino2 AS no2_iaqi, A.ipm10 AS pm10_iaqi,
A.ico AS co_iaqi, A.io3_8 AS o3_8_iaqi, A.io3 AS o3_iaqi, A.ipm25 AS pm25_iaqi,
A.aqiprimpollute AS primpollute, A.status, A.updatetime,
A.longitude, A.latitude, A.no, A.nox, A.ino AS no_iaqi, A.inox AS nox_iaqi,
TO_CHAR(B.FS,'FM990.0') AS fs, B.FX AS fx, B.QW AS qw, B.SD AS sd, B.QY AS qy, B.YL AS yl, B.PM1 AS pm1
```

### JOIN（HOUR_FROM_JOIN，所有小时查询共用）
```
FROM TENV.t_env_airdata_hour_point_ts_gd A
LEFT JOIN TENV.AIR_H_SRC B
  ON A.monitortime = TO_DATE(B.monitortime, 'YYYY-MM-DD HH24:MI:SS')
     AND A.pointcode = B.pointcode
```

### 1. 按时间点查（findHourDataByTime）
**参数**：`? = TO_DATE('2026-07-13 10:00:00','YYYY-MM-DD HH24:MI:SS')`
```sql
SELECT A.monitortime, A.code_region AS regioncode, A.regionname, A.pointcode, A.pointname,
       A.aqi, A.so2, A.no2, A.pm10, A.co, A.o3_8, A.o3, A.pm25,
       A.iso2 AS so2_iaqi, A.ino2 AS no2_iaqi, A.ipm10 AS pm10_iaqi,
       A.ico AS co_iaqi, A.io3_8 AS o3_8_iaqi, A.io3 AS o3_iaqi, A.ipm25 AS pm25_iaqi,
       A.aqiprimpollute AS primpollute, A.status, A.updatetime,
       A.longitude, A.latitude, A.no, A.nox, A.ino AS no_iaqi, A.inox AS nox_iaqi,
       TO_CHAR(B.FS,'FM990.0') AS fs, B.FX AS fx, B.QW AS qw, B.SD AS sd, B.QY AS qy, B.YL AS yl, B.PM1 AS pm1
FROM TENV.t_env_airdata_hour_point_ts_gd A
LEFT JOIN TENV.AIR_H_SRC B
  ON A.monitortime = TO_DATE(B.monitortime, 'YYYY-MM-DD HH24:MI:SS')
     AND A.pointcode = B.pointcode
WHERE A.monitortime = TO_DATE('2026-07-13 10:00:00','YYYY-MM-DD HH24:MI:SS');
```

### 2. 最新小时（findLatestHourData）
**参数**：`? = SELECT MAX(monitortime) 的结果`
```sql
SELECT A.monitortime, A.code_region AS regioncode, A.regionname, A.pointcode, A.pointname,
       A.aqi, A.so2, A.no2, A.pm10, A.co, A.o3_8, A.o3, A.pm25,
       A.iso2 AS so2_iaqi, A.ino2 AS no2_iaqi, A.ipm10 AS pm10_iaqi,
       A.ico AS co_iaqi, A.io3_8 AS o3_8_iaqi, A.io3 AS o3_iaqi, A.ipm25 AS pm25_iaqi,
       A.aqiprimpollute AS primpollute, A.status, A.updatetime,
       A.longitude, A.latitude, A.no, A.nox, A.ino AS no_iaqi, A.inox AS nox_iaqi,
       TO_CHAR(B.FS,'FM990.0') AS fs, B.FX AS fx, B.QW AS qw, B.SD AS sd, B.QY AS qy, B.YL AS yl, B.PM1 AS pm1
FROM TENV.t_env_airdata_hour_point_ts_gd A
LEFT JOIN TENV.AIR_H_SRC B
  ON A.monitortime = TO_DATE(B.monitortime, 'YYYY-MM-DD HH24:MI:SS')
     AND A.pointcode = B.pointcode
WHERE A.monitortime = (SELECT MAX(monitortime) FROM TENV.t_env_airdata_hour_point_ts_gd);
```

### 3. 最近 N 小时（findRecentHourData）★ 首次 9.8s
**参数**：`?1 = MAX(monitortime) 结果（如 2026-07-13 10:00:00）, ?2 = 24`
```sql
SELECT A.monitortime, A.code_region AS regioncode, A.regionname, A.pointcode, A.pointname,
       A.aqi, A.so2, A.no2, A.pm10, A.co, A.o3_8, A.o3, A.pm25,
       A.iso2 AS so2_iaqi, A.ino2 AS no2_iaqi, A.ipm10 AS pm10_iaqi,
       A.ico AS co_iaqi, A.io3_8 AS o3_8_iaqi, A.io3 AS o3_iaqi, A.ipm25 AS pm25_iaqi,
       A.aqiprimpollute AS primpollute, A.status, A.updatetime,
       A.longitude, A.latitude, A.no, A.nox, A.ino AS no_iaqi, A.inox AS nox_iaqi,
       TO_CHAR(B.FS,'FM990.0') AS fs, B.FX AS fx, B.QW AS qw, B.SD AS sd, B.QY AS qy, B.YL AS yl, B.PM1 AS pm1
FROM TENV.t_env_airdata_hour_point_ts_gd A
LEFT JOIN TENV.AIR_H_SRC B
  ON A.monitortime = TO_DATE(B.monitortime, 'YYYY-MM-DD HH24:MI:SS')
     AND A.pointcode = B.pointcode
WHERE A.monitortime > TO_DATE('2026-07-13 10:00:00','YYYY-MM-DD HH24:MI:SS') - NUMTODSINTERVAL(24, 'HOUR')
ORDER BY A.pointcode, A.monitortime;
```

### 4. 按日期查 1~24 点（findHourDataByDate）★ 首次 4~5s
**参数**：`?1 = 2026-07-10 01:00:00, ?2 = 2026-07-11 01:00:00`
```sql
SELECT A.monitortime, A.code_region AS regioncode, A.regionname, A.pointcode, A.pointname,
       A.aqi, A.so2, A.no2, A.pm10, A.co, A.o3_8, A.o3, A.pm25,
       A.iso2 AS so2_iaqi, A.ino2 AS no2_iaqi, A.ipm10 AS pm10_iaqi,
       A.ico AS co_iaqi, A.io3_8 AS o3_8_iaqi, A.io3 AS o3_iaqi, A.ipm25 AS pm25_iaqi,
       A.aqiprimpollute AS primpollute, A.status, A.updatetime,
       A.longitude, A.latitude, A.no, A.nox, A.ino AS no_iaqi, A.inox AS nox_iaqi,
       TO_CHAR(B.FS,'FM990.0') AS fs, B.FX AS fx, B.QW AS qw, B.SD AS sd, B.QY AS qy, B.YL AS yl, B.PM1 AS pm1
FROM TENV.t_env_airdata_hour_point_ts_gd A
LEFT JOIN TENV.AIR_H_SRC B
  ON A.monitortime = TO_DATE(B.monitortime, 'YYYY-MM-DD HH24:MI:SS')
     AND A.pointcode = B.pointcode
WHERE A.monitortime >= TO_DATE('2026-07-10 01:00:00','YYYY-MM-DD HH24:MI:SS')
  AND A.monitortime <  TO_DATE('2026-07-11 01:00:00','YYYY-MM-DD HH24:MI:SS')
ORDER BY A.pointcode, A.monitortime;
```

---

## 二、空气站日数据（t_env_airdata_day_point_ts_gd）

### 列定义（DAY_BASE_COLUMNS）
```
monitortime, code_region AS regioncode, regionname, pointcode, pointname,
pm25, ipm25 AS pm25_iaqi, pm10, ipm10 AS pm10_iaqi, co, ico AS co_iaqi,
o3, io3 AS o3_iaqi, o3_8, io3_8 AS o3_8_iaqi, so2, iso2 AS so2_iaqi, no2, ino2 AS no2_iaqi,
aqi, aqiprimpollute AS primpollute, status, updatetime, longitude, latitude,
no, nox, ino AS no_iaqi, inox AS nox_iaqi
```

### 5. 按日期查（findDayDataByTime）
**参数**：`?1 = ?2 = TO_DATE('2026-07-13 00:00:00','YYYY-MM-DD HH24:MI:SS')`
```sql
SELECT monitortime, code_region AS regioncode, regionname, pointcode, pointname,
       pm25, ipm25 AS pm25_iaqi, pm10, ipm10 AS pm10_iaqi, co, ico AS co_iaqi,
       o3, io3 AS o3_iaqi, o3_8, io3_8 AS o3_8_iaqi, so2, iso2 AS so2_iaqi, no2, ino2 AS no2_iaqi,
       aqi, aqiprimpollute AS primpollute, status, updatetime, longitude, latitude,
       no, nox, ino AS no_iaqi, inox AS nox_iaqi
FROM TENV.t_env_airdata_day_point_ts_gd
WHERE monitortime >= TRUNC(TO_DATE('2026-07-13 00:00:00','YYYY-MM-DD HH24:MI:SS'))
  AND monitortime <  TRUNC(TO_DATE('2026-07-13 00:00:00','YYYY-MM-DD HH24:MI:SS')) + 1;
```

### 6. 最新日（findLatestDayData）
```sql
SELECT monitortime, code_region AS regioncode, regionname, pointcode, pointname,
       pm25, ipm25 AS pm25_iaqi, pm10, ipm10 AS pm10_iaqi, co, ico AS co_iaqi,
       o3, io3 AS o3_iaqi, o3_8, io3_8 AS o3_8_iaqi, so2, iso2 AS so2_iaqi, no2, ino2 AS no2_iaqi,
       aqi, aqiprimpollute AS primpollute, status, updatetime, longitude, latitude,
       no, nox, ino AS no_iaqi, inox AS nox_iaqi
FROM TENV.t_env_airdata_day_point_ts_gd
WHERE monitortime = (SELECT MAX(monitortime) FROM TENV.t_env_airdata_day_point_ts_gd);
```

### 7. 最近 N 天（findRecentDayData）★ 首次 5.8s
**参数**：`?1 = MAX(monitortime)（如 2026-07-13）, ?2 = 30`
```sql
SELECT monitortime, code_region AS regioncode, regionname, pointcode, pointname,
       pm25, ipm25 AS pm25_iaqi, pm10, ipm10 AS pm10_iaqi, co, ico AS co_iaqi,
       o3, io3 AS o3_iaqi, o3_8, io3_8 AS o3_8_iaqi, so2, iso2 AS so2_iaqi, no2, ino2 AS no2_iaqi,
       aqi, aqiprimpollute AS primpollute, status, updatetime, longitude, latitude,
       no, nox, ino AS no_iaqi, inox AS nox_iaqi
FROM TENV.t_env_airdata_day_point_ts_gd
WHERE monitortime > TO_DATE('2026-07-13 00:00:00','YYYY-MM-DD HH24:MI:SS') - NUMTODSINTERVAL(30, 'DAY')
ORDER BY pointcode, monitortime;
```

---

## 三、气象站（T_FS_QXZL_SYSCODE + T_FS_QXZL_HOUR）

### 列定义（COLS）
```
S.OBTID, S.OBTNAME, S.LON, S.LAT, S.REGIONNAME, S.TYPE, H.DDATETIME, H.WD10DF, H.WD10DD
```

### 8. 最新小时气象站（findLatestWeatherStations）
**参数**：`? = MAX(DDATETIME) 的结果（如 '2026-07-13 10:00'，VARCHAR2）`
```sql
SELECT S.OBTID, S.OBTNAME, S.LON, S.LAT, S.REGIONNAME, S.TYPE, H.DDATETIME, H.WD10DF, H.WD10DD
FROM THS_FORECAST.T_FS_QXZL_SYSCODE S
INNER JOIN THS_FORECAST.T_FS_QXZL_HOUR H ON H.OBTID = S.OBTID
WHERE H.DDATETIME = '2026-07-13 10:00'
  AND S.LON IS NOT NULL AND S.LAT IS NOT NULL;
```

### 9. 最近 N 小时气象站（findRecentWeatherStations）★ 首次 38.8s（已前端移除）
**参数**：`? = MAX(DDATETIME) - N小时（如 '2026-07-12 10:00'，VARCHAR2）`
```sql
SELECT S.OBTID, S.OBTNAME, S.LON, S.LAT, S.REGIONNAME, S.TYPE, H.DDATETIME, H.WD10DF, H.WD10DD
FROM THS_FORECAST.T_FS_QXZL_SYSCODE S
INNER JOIN THS_FORECAST.T_FS_QXZL_HOUR H ON H.OBTID = S.OBTID
WHERE H.DDATETIME > '2026-07-12 10:00'
  AND S.LON IS NOT NULL AND S.LAT IS NOT NULL;
```

### 10. 按日期查气象站 1~24 点（findWeatherStationsByDate）★ 首次 15~24s
**参数**：`?1 = '2026-07-10 01:00', ?2 = '2026-07-11 00:00'（VARCHAR2）`
```sql
SELECT S.OBTID, S.OBTNAME, S.LON, S.LAT, S.REGIONNAME, S.TYPE, H.DDATETIME, H.WD10DF, H.WD10DD
FROM THS_FORECAST.T_FS_QXZL_SYSCODE S
INNER JOIN THS_FORECAST.T_FS_QXZL_HOUR H ON H.OBTID = S.OBTID
WHERE H.DDATETIME >= '2026-07-10 01:00' AND H.DDATETIME <= '2026-07-11 00:00'
  AND S.LON IS NOT NULL AND S.LAT IS NOT NULL;
```

---

## 四、聚合查询（无参数）

```sql
SELECT MAX(monitortime) FROM TENV.t_env_airdata_hour_point_ts_gd;
SELECT MAX(monitortime) FROM TENV.t_env_airdata_day_point_ts_gd;
SELECT MAX(DDATETIME) FROM THS_FORECAST.T_FS_QXZL_HOUR;
```

---

## 五、站点列表（无参数，EXISTS 子查询）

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

---

## 排查建议

重点查这几条的执行计划（`EXPLAIN PLAN FOR ...` 或 F5）：
1. **#3 最近24小时**（9.8s）—— 看 LEFT JOIN AIR_H_SRC 是否走 `TO_DATE(monitortime)` 函数索引
2. **#10 气象站按日期**（24s）—— 看 DDATETIME 范围是否走索引、OBTID JOIN 是否走索引
3. **#7 最近30天**（5.8s）—— 看 monitortime 范围是否走索引

如果执行计划里有 `TABLE ACCESS FULL`，就是索引没生效，需 `DBMS_STATS.GATHER_TABLE_STATS` 收集统计信息。
