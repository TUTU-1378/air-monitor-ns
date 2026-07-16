package com.example.air.repository;

import com.example.air.dto.AirDataDto;
import com.example.air.dto.AqiLevelDto;
import com.example.air.dto.DayDataDto;
import com.example.air.dto.HourDataDto;
import com.example.air.dto.StationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class AirDataRepository {

    private static final Logger log = LoggerFactory.getLogger(AirDataRepository.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** TTL for the "latest monitor time" cache (refresh of MAX(monitortime)). */
    private static final long MAX_TIME_TTL_MS = 300_000;        // 5 min

    /** TTL for the AQI level breakpoint table cache (reference table, rarely changes). */
    private static final long LEVEL_TTL_MS = 3_600_000;         // 1 hour

    private final NamedParameterJdbcTemplate jdbc;

    public AirDataRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---- column projections (base tables, bypassing view function overhead) ----

    // ---- column projections (DW_AIR: T_BAS_STATION / T_ENV_AUTOMONI_HOUR / _WEATHER_HOUR / _DAY) ----
    // 南山区库无单表视图，直接 JOIN 三表。站点自带经纬度(DISTRICT_CODE=440305000000)；
    // 小时/日表无经纬度须 JOIN T_BAS_STATION S；气象来自 T_ENV_AUTOMONI_WEATHER_HOUR B。

    private static final String STATION_COLUMNS =
            "POINT_CODE, POINT_NAME, REGION_CODE, REGION_NAME, POINT_TYPE, " +
            "LONGITUDE, LATITUDE, DISTRICT_CODE AS REGIONTYPE, NULL AS OLDNAME, POINT_TYPE_NAME AS POINT_TYPE1, IS_ENABLE";

    private static final String HOUR_BASE_COLUMNS =
            "A.MONITORTIME AS monitortime, A.REGION_CODE AS regioncode, A.REGION_NAME AS regionname, " +
            "A.POINT_CODE AS pointcode, A.POINT_NAME AS pointname, " +
            "A.AQI, A.SO2, A.NO2, A.PM10, A.CO, A.O3_8, A.O3, A.PM25, " +
            "A.SO2_IAQI AS so2_iaqi, A.NO2_IAQI AS no2_iaqi, A.PM10_IAQI AS pm10_iaqi, " +
            "A.CO_IAQI AS co_iaqi, A.O3_8_IAQI AS o3_8_iaqi, A.O3_IAQI AS o3_iaqi, A.PM25_IAQI AS pm25_iaqi, " +
            "A.PRIMPOLLUTE AS primpollute, A.CHECK_STATUS AS status, A.SYS_UPDATE_TIME AS updatetime, " +
            "S.LONGITUDE AS longitude, S.LATITUDE AS latitude, A.NO, NULL AS nox, NULL AS no_iaqi, NULL AS nox_iaqi, " +
            // 气象来自 T_ENV_AUTOMONI_WEATHER_HOUR B（风速/风向/温/湿/压/雨量），按 POINT_CODE+MONITORTIME 关联。
            // 南山区小时表无 NOX/NO_IAQI/NOX_IAQI，用 NULL 占位；有 PM1。
            "B.WINDSPEED AS fs, B.WINDDIR AS fx, B.TEMPERATURE AS qw, B.RELATIVE_HUMIDITY AS sd, B.PRESSURE AS qy, B.PRECIPITATION AS yl, A.PM1 AS pm1";

    /** 不含气象 B 字段的列（bydate 用，去掉慢 JOIN），但保留站点 S 供经纬度。气象要素由气象站接口/预计算风场提供。 */
    private static final String HOUR_BASE_COLUMNS_NO_WX =
            "A.MONITORTIME AS monitortime, A.REGION_CODE AS regioncode, A.REGION_NAME AS regionname, " +
            "A.POINT_CODE AS pointcode, A.POINT_NAME AS pointname, " +
            "A.AQI, A.SO2, A.NO2, A.PM10, A.CO, A.O3_8, A.O3, A.PM25, " +
            "A.SO2_IAQI AS so2_iaqi, A.NO2_IAQI AS no2_iaqi, A.PM10_IAQI AS pm10_iaqi, " +
            "A.CO_IAQI AS co_iaqi, A.O3_8_IAQI AS o3_8_iaqi, A.O3_IAQI AS o3_iaqi, A.PM25_IAQI AS pm25_iaqi, " +
            "A.PRIMPOLLUTE AS primpollute, A.CHECK_STATUS AS status, A.SYS_UPDATE_TIME AS updatetime, " +
            "S.LONGITUDE AS longitude, S.LATITUDE AS latitude, A.NO, NULL AS nox, NULL AS no_iaqi, NULL AS nox_iaqi";

    /** 日表 T_ENV_AUTOMONI_DAY（列结构同小时表 + NO/PM1，无气象列），经纬度 JOIN 站点 S。 */
    private static final String DAY_BASE_COLUMNS =
            "A.MONITORTIME AS monitortime, A.REGION_CODE AS regioncode, A.REGION_NAME AS regionname, " +
            "A.POINT_CODE AS pointcode, A.POINT_NAME AS pointname, " +
            "A.PM25, A.PM25_IAQI AS pm25_iaqi, A.PM10, A.PM10_IAQI AS pm10_iaqi, A.CO, A.CO_IAQI AS co_iaqi, " +
            "A.O3, A.O3_IAQI AS o3_iaqi, A.O3_8, A.O3_8_IAQI AS o3_8_iaqi, A.SO2, A.SO2_IAQI AS so2_iaqi, A.NO2, A.NO2_IAQI AS no2_iaqi, " +
            "A.AQI, A.PRIMPOLLUTE AS primpollute, A.CHECK_STATUS AS status, A.SYS_UPDATE_TIME AS updatetime, " +
            "S.LONGITUDE AS longitude, S.LATITUDE AS latitude, " +
            "A.NO, NULL AS nox, NULL AS no_iaqi, NULL AS nox_iaqi";

    /** Shared FROM + station/weather JOIN clause for hour queries (DW_AIR). */
    private static final String HOUR_FROM_JOIN =
            " FROM DW_AIR.T_ENV_AUTOMONI_HOUR A " +
            "LEFT JOIN DW_AIR.T_BAS_STATION S ON A.POINT_CODE = S.POINT_CODE " +
            "LEFT JOIN DW_AIR.T_ENV_AUTOMONI_WEATHER_HOUR B ON A.POINT_CODE = B.POINT_CODE AND A.MONITORTIME = B.MONITORTIME ";

    // =========================================================
    // Stations — cached, keyed on the latest hour time so the online
    // set refreshes when new hourly data arrives (stations change rarely,
    // but their online/offline status follows the data cadence).
    // =========================================================
    private volatile List<StationDto> cachedStations;
    private volatile Timestamp cachedStationsKey;

    public List<StationDto> findAllStations() {
        Timestamp maxTime = getLatestHourTime();
        if (maxTime == null) return Collections.emptyList();
        List<StationDto> cached = cachedStations;
        if (cached != null && maxTime.equals(cachedStationsKey)) {
            return cached;
        }
        synchronized (this) {
            if (cachedStations != null && maxTime.equals(cachedStationsKey)) {
                return cachedStations;
            }
            // Online stations only: enabled(IS_ENABLE 为 NUMBER,=1) + 在最新小时有记录 +
            // 六项污染物(PM25/PM10/SO2/NO2/CO/O3)不全为空。南山区 T_BAS_STATION。
            String sql = "SELECT " + STATION_COLUMNS + " FROM DW_AIR.T_BAS_STATION S " +
                    "WHERE S.IS_ENABLE = 1 AND EXISTS (" +
                    "SELECT 1 FROM DW_AIR.T_ENV_AUTOMONI_HOUR H " +
                    "WHERE H.POINT_CODE = S.POINT_CODE " +
                    "AND H.MONITORTIME = (SELECT MAX(MONITORTIME) FROM DW_AIR.T_ENV_AUTOMONI_HOUR) " +
                    "AND (H.PM25 IS NOT NULL OR H.PM10 IS NOT NULL OR H.SO2 IS NOT NULL " +
                    "OR H.NO2 IS NOT NULL OR H.CO IS NOT NULL OR H.O3 IS NOT NULL))";
            cachedStations = jdbc.query(sql, new StationRowMapper());
            cachedStationsKey = maxTime;
            log.debug("Loaded {} online stations for time {}", cachedStations.size(), maxTime);
            return cachedStations;
        }
    }

    // =========================================================
    // AQI 分级断点（国标 GB 3095-2012 / HJ 633-2012 IAQI 断点）。
    // 南山区库无断点表，直接返回国标静态断点（7 因子 × 6 级 = 42 行），
    // 与前端硬编码种子 AQI_LEVEL_DATA.bp 一致；站点 AQI/IAQI 实际取自小时表 AQILEVEL/AQILEVELINDEX。
    // =========================================================
    private volatile List<AqiLevelDto> cachedLevels;
    private volatile long levelCacheTime;

    public List<AqiLevelDto> findAqiLevels() {
        List<AqiLevelDto> cached = cachedLevels;
        if (cached != null && (System.currentTimeMillis() - levelCacheTime) < LEVEL_TTL_MS) {
            return cached;
        }
        synchronized (this) {
            if (cachedLevels != null && (System.currentTimeMillis() - levelCacheTime) < LEVEL_TTL_MS) {
                return cachedLevels;
            }
            cachedLevels = staticGbAqiLevels();
            levelCacheTime = System.currentTimeMillis();
            log.debug("Loaded {} AQI level rows (GB 3095 static)", cachedLevels.size());
            return cachedLevels;
        }
    }

    /** 国标 GB 3095-2012 IAQI 断点静态表：7 污染物 × 6 级。每行 [MIN,MAX,AQIMIN,AQIMAX]。 */
    private static List<AqiLevelDto> staticGbAqiLevels() {
        String[] levelChinese = {"优", "良", "轻度污染", "中度污染", "重度污染", "严重污染"};
        String[] levelTag = {"I", "II", "III", "IV", "V", "VI"};
        String[] health = {
            "空气质量令人满意，基本无空气污染。",
            "空气质量可接受，某些污染物可能对极少数异常敏感人群有较弱影响。",
            "易感人群症状有轻度加剧，健康人群出现刺激症状。",
            "进一步加剧易感人群症状，可能对健康人群心脏、呼吸系统有影响。",
            "心脏病和肺病患者症状显著加剧，运动耐受力降低，健康人群普遍出现症状。",
            "健康人群运动耐受力降低，有明显强烈症状，提前出现某些疾病。"
        };
        String[] measure = {
            "各类人群可正常活动。",
            "极少数异常敏感人群应减少户外活动。",
            "儿童、老年人及心脏病、呼吸系统疾病患者应减少长时间高强度户外锻炼。",
            "儿童、老年人及心脏病、呼吸系统疾病患者避免长时间高强度户外锻炼，一般人群适量减少户外运动。",
            "儿童、老年人和心脏病、肺病患者应停留室内，停止户外运动；一般人群减少户外运动。",
            "儿童、老年人和病人应停留室内，避免体力消耗；一般人群避免户外活动。"
        };
        // 每污染物 6 级断点 [MIN,MAX,AQIMIN,AQIMAX]（与前端种子 AQI_LEVEL_DATA.bp 一致）
        String[] pollutes = {"O3", "O3_8", "PM25", "PM10", "NO2", "SO2", "CO"};
        double[][][] bp = {
            {{0,100,0,50},{100,160,50,100},{160,215,100,150},{215,265,150,200},{265,800,200,300},{800,1200,300,500}},      // O3(1h)
            {{0,100,0,50},{100,160,50,100},{160,215,100,150},{215,265,150,200},{265,800,200,300},{800,1200,300,500}},      // O3_8
            {{0,35,0,50},{35,75,50,100},{75,115,100,150},{115,150,150,200},{150,250,200,300},{250,500,300,500}},            // PM25
            {{0,50,0,50},{50,150,50,100},{150,250,100,150},{250,350,150,200},{350,420,200,300},{420,600,300,500}},          // PM10
            {{0,100,0,50},{100,200,50,100},{200,700,100,150},{700,1200,150,200},{1200,2340,200,300},{2340,3840,300,500}},   // NO2
            {{0,150,0,50},{150,500,50,100},{500,650,100,150},{650,800,150,200},{800,1600,200,300},{1600,2400,300,500}},     // SO2
            {{0,5,0,50},{5,10,50,100},{10,35,100,150},{35,60,150,200},{60,90,200,300},{90,150,300,500}}                     // CO
        };
        List<AqiLevelDto> rows = new java.util.ArrayList<>(42);
        for (int p = 0; p < pollutes.length; p++) {
            for (int lv = 0; lv < 6; lv++) {
                AqiLevelDto d = new AqiLevelDto();
                d.setPollute(pollutes[p]);
                d.setMin(bp[p][lv][0]);
                d.setMax(bp[p][lv][1]);
                d.setAqimin(bp[p][lv][2]);
                d.setAqimax(bp[p][lv][3]);
                d.setIndexnum(lv + 1);
                d.setLeveltag(levelTag[lv]);
                d.setLevelchinese(levelChinese[lv]);
                d.setHealth(health[lv]);
                d.setMeasure(measure[lv]);
                rows.add(d);
            }
        }
        return rows;
    }

    // =========================================================
    // Hour data
    // =========================================================
    public List<HourDataDto> findHourDataByTime(LocalDateTime monitorTime) {
        String sql = "SELECT " + HOUR_BASE_COLUMNS + HOUR_FROM_JOIN + "WHERE A.monitortime = TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')";
        return jdbc.getJdbcOperations().query(sql, new Object[]{monitorTime.format(FMT)}, new HourDataRowMapper());
    }

    /**
     * 按日期查 24 小时数据（该日 01:00 ~ 24:00，24 点即次日 00:00），供前端切换任意日期用。
     * sargable 范围查询，走 monitortime 索引。按日期缓存（有界 LRU，最多 48 天，覆盖 windfield.days=40 的预生成范围）。
     * 不带 气象表(T_ENV_AUTOMONI_WEATHER_HOUR) JOIN（去掉慢 JOIN），气象要素由气象站接口/预计算风场提供。
     */
    private static final int HOUR_BYDATE_CACHE_MAX = 48;
    private final Map<java.time.LocalDate, List<HourDataDto>> hourByDateCache =
            Collections.synchronizedMap(new LinkedHashMap<java.time.LocalDate, List<HourDataDto>>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<java.time.LocalDate, List<HourDataDto>> eldest) {
                    return size() > HOUR_BYDATE_CACHE_MAX;
                }
            });
    public List<HourDataDto> findHourDataByDate(java.time.LocalDate date) {
        // 今天的数据持续入库，不缓存（避免部分数据被锁定致陈旧）；历史日期完整不变，走 LRU 缓存。
        if (date.equals(java.time.LocalDate.now())) {
            return queryHourDataByDate(date);
        }
        List<HourDataDto> hit = hourByDateCache.get(date);
        if (hit != null) {
            return hit;
        }
        synchronized (hourByDateCache) {
            hit = hourByDateCache.get(date);
            if (hit != null) {
                return hit;
            }
            List<HourDataDto> rows = queryHourDataByDate(date);
            hourByDateCache.put(date, rows);
            return rows;
        }
    }

    /** 按日期查 24 小时数据（该日 01:00 ~ 24:00）的实际查库逻辑，供 findHourDataByDate 复用。 */
    private List<HourDataDto> queryHourDataByDate(java.time.LocalDate date) {
        // 1点~24点：当日01:00 起，到次日01:00 前（含当日24:00=次日00:00）。
        // 用不带 气象表(T_ENV_AUTOMONI_WEATHER_HOUR) JOIN 的列（去掉慢 JOIN），气象要素由气象站接口/预计算风场提供。
        // 范围查询首次较慢（索引未覆盖范围），靠定时任务预生成 JSON 文件让用户切日期读文件零查库。
        String start = date.atTime(1, 0).format(FMT);
        String end = date.plusDays(1).atTime(1, 0).format(FMT);
        String sql = "SELECT " + HOUR_BASE_COLUMNS_NO_WX + " FROM DW_AIR.T_ENV_AUTOMONI_HOUR A " +
                "LEFT JOIN DW_AIR.T_BAS_STATION S ON A.POINT_CODE = S.POINT_CODE " +
                "WHERE A.MONITORTIME >= TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS') AND A.MONITORTIME < TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')";
        List<HourDataDto> rows = jdbc.getJdbcOperations().query(sql, new Object[]{start, end}, new HourDataRowMapper());
        log.debug("Loaded {} hour rows by date {}", rows.size(), date);
        return rows;
    }

    /**
     * 按日期查 24 小时数据（含 气象表(T_ENV_AUTOMONI_WEATHER_HOUR) 气象 JOIN）：fs/fx/qw/sd/qy/yl/pm1 一并返回。
     * 供预计算任务生成 air-hour-YYYY-MM-DD.json——让缓存文件带气象字段，
     * 前端切换历史日期时抽屉可展示温度/湿度/气压/风速/风向/雨量（修复"缓存时段无气象数据"）。
     * 不走 byDateCache：预计算低频，且含气象行体积更大，不与无气象缓存混存；
     * byDate LRU（无气象）仍服务 /airdata/hour/bydate 兜底接口（保持快）。
     */
    public List<HourDataDto> findHourDataByDateWithWeather(java.time.LocalDate date) {
        String start = date.atTime(1, 0).format(FMT);
        String end = date.plusDays(1).atTime(1, 0).format(FMT);
        String sql = "SELECT " + HOUR_BASE_COLUMNS + HOUR_FROM_JOIN +
                "WHERE A.monitortime >= TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS') AND A.monitortime < TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')";
        List<HourDataDto> rows = jdbc.getJdbcOperations().query(sql, new Object[]{start, end}, new HourDataRowMapper());
        log.debug("Loaded {} hour rows (with weather) by date {}", rows.size(), date);
        return rows;
    }

    /** 清除指定日期的 byDate 缓存（强制下次重查库取最新数据）。null=清全部。 */
    public void invalidateHourByDate(java.time.LocalDate date) {
        if (date == null) hourByDateCache.clear();
        else hourByDateCache.remove(date);
    }

    /** 最新一小时的空气站数据（带结果缓存：底层最大 monitortime 不变即复用）。 */
    public List<HourDataDto> findLatestHourData() {
        Timestamp maxTime = getLatestHourTime();
        if (maxTime == null) return Collections.emptyList();
        // Result cache: reuse the list while the underlying max time is unchanged.
        List<HourDataDto> cached = cachedLatestHour;
        if (cached != null && maxTime.equals(cachedLatestHourKey)) {
            return cached;
        }
        synchronized (this) {
            if (cachedLatestHour != null && maxTime.equals(cachedLatestHourKey)) {
                return cachedLatestHour;
            }
            String sql = "SELECT " + HOUR_BASE_COLUMNS + HOUR_FROM_JOIN + "WHERE A.monitortime = TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')";
            cachedLatestHour = jdbc.getJdbcOperations().query(sql, new Object[]{maxTime.toLocalDateTime().format(FMT)}, new HourDataRowMapper());
            cachedLatestHourKey = maxTime;
            log.debug("Loaded {} latest hour rows for time {}", cachedLatestHour.size(), maxTime);
            return cachedLatestHour;
        }
    }

    public List<HourDataDto> findRecentHourData(int hours) {
        Timestamp maxTime = getLatestHourTime();
        if (maxTime == null) return Collections.emptyList();
        String key = hours + "|" + maxTime;
        List<HourDataDto> cached = cachedRecentHour;
        if (cached != null && key.equals(cachedRecentHourKey)) {
            return cached;
        }
        synchronized (this) {
            if (cachedRecentHour != null && key.equals(cachedRecentHourKey)) {
                return cachedRecentHour;
            }
            String sql = "SELECT " + HOUR_BASE_COLUMNS + HOUR_FROM_JOIN +
                         "WHERE A.MONITORTIME > TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS') - NUMTODSINTERVAL(?, 'HOUR') " +
                         "ORDER BY A.POINT_CODE, A.MONITORTIME";
            cachedRecentHour = jdbc.getJdbcOperations().query(sql, new Object[]{maxTime.toLocalDateTime().format(FMT), hours}, new HourDataRowMapper());
            cachedRecentHourKey = key;
            log.debug("Loaded {} recent hour rows ({}h) for time {}", cachedRecentHour.size(), hours, maxTime);
            return cachedRecentHour;
        }
    }

    // ---- latest hour time cache (double-checked locking) ----
    private volatile Timestamp cachedMaxHourTime;
    private volatile long hourCacheTime;
    // Result caches, keyed by the max time they were built for. When the max
    // time advances, the key no longer matches and the cache is rebuilt.
    private volatile List<HourDataDto> cachedLatestHour;
    private volatile Timestamp cachedLatestHourKey;
    private volatile List<HourDataDto> cachedRecentHour;
    private volatile String cachedRecentHourKey;

    /** 最新小时数据的最大 monitortime（带 5 分钟 TTL 缓存）。供 CacheWarmService 探测数据是否更新。 */
    public Timestamp getLatestHourTime() {
        Timestamp cached = cachedMaxHourTime;
        if (cached != null && (System.currentTimeMillis() - hourCacheTime) < MAX_TIME_TTL_MS) {
            return cached;
        }
        synchronized (this) {
            if (cachedMaxHourTime != null && (System.currentTimeMillis() - hourCacheTime) < MAX_TIME_TTL_MS) {
                return cachedMaxHourTime;
            }
            cachedMaxHourTime = jdbc.getJdbcOperations().queryForObject(
                "SELECT MAX(MONITORTIME) FROM DW_AIR.T_ENV_AUTOMONI_HOUR", Timestamp.class);
            hourCacheTime = System.currentTimeMillis();
            log.debug("Latest hour time: {}", cachedMaxHourTime);
            return cachedMaxHourTime;
        }
    }

    // =========================================================
    // Day data
    // =========================================================
    public List<DayDataDto> findDayDataByTime(LocalDateTime monitorTime) {
        // Sargable 范围查询 so the monitortime index can be used (avoids
        // TRUNC(monitortime)=TRUNC(?) which disables index usage).
        String day = monitorTime.format(FMT);
        String sql = "SELECT " + DAY_BASE_COLUMNS + " FROM DW_AIR.T_ENV_AUTOMONI_DAY A " +
                     "LEFT JOIN DW_AIR.T_BAS_STATION S ON A.POINT_CODE = S.POINT_CODE " +
                     "WHERE A.MONITORTIME >= TRUNC(TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')) AND A.MONITORTIME < TRUNC(TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')) + 1";
        return jdbc.getJdbcOperations().query(sql, new Object[]{day, day}, new DayDataRowMapper());
    }

    public List<DayDataDto> findLatestDayData() {
        Timestamp maxTime = getLatestDayTime();
        if (maxTime == null) return Collections.emptyList();
        List<DayDataDto> cached = cachedLatestDay;
        if (cached != null && maxTime.equals(cachedLatestDayKey)) {
            return cached;
        }
        synchronized (this) {
            if (cachedLatestDay != null && maxTime.equals(cachedLatestDayKey)) {
                return cachedLatestDay;
            }
            String sql = "SELECT " + DAY_BASE_COLUMNS + " FROM DW_AIR.T_ENV_AUTOMONI_DAY A LEFT JOIN DW_AIR.T_BAS_STATION S ON A.POINT_CODE = S.POINT_CODE WHERE A.MONITORTIME = TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS')";
            cachedLatestDay = jdbc.getJdbcOperations().query(sql, new Object[]{maxTime.toLocalDateTime().format(FMT)}, new DayDataRowMapper());
            cachedLatestDayKey = maxTime;
            log.debug("Loaded {} latest day rows for time {}", cachedLatestDay.size(), maxTime);
            return cachedLatestDay;
        }
    }

    public List<DayDataDto> findRecentDayData(int days) {
        Timestamp maxTime = getLatestDayTime();
        if (maxTime == null) return Collections.emptyList();
        String key = days + "|" + maxTime;
        List<DayDataDto> cached = cachedRecentDay;
        if (cached != null && key.equals(cachedRecentDayKey)) {
            return cached;
        }
        synchronized (this) {
            if (cachedRecentDay != null && key.equals(cachedRecentDayKey)) {
                return cachedRecentDay;
            }
            String sql = "SELECT " + DAY_BASE_COLUMNS + " FROM DW_AIR.T_ENV_AUTOMONI_DAY A " +
                         "LEFT JOIN DW_AIR.T_BAS_STATION S ON A.POINT_CODE = S.POINT_CODE " +
                         "WHERE A.MONITORTIME > TO_DATE(?, 'YYYY-MM-DD HH24:MI:SS') - NUMTODSINTERVAL(?, 'DAY') " +
                         "ORDER BY A.POINT_CODE, A.MONITORTIME";
            cachedRecentDay = jdbc.getJdbcOperations().query(sql, new Object[]{maxTime.toLocalDateTime().format(FMT), days}, new DayDataRowMapper());
            cachedRecentDayKey = key;
            log.debug("Loaded {} recent day rows ({}d) for time {}", cachedRecentDay.size(), days, maxTime);
            return cachedRecentDay;
        }
    }

    // ---- latest day time cache (double-checked locking) ----
    private volatile Timestamp cachedMaxDayTime;
    private volatile long dayCacheTime;
    private volatile List<DayDataDto> cachedLatestDay;
    private volatile Timestamp cachedLatestDayKey;
    private volatile List<DayDataDto> cachedRecentDay;
    private volatile String cachedRecentDayKey;

    private Timestamp getLatestDayTime() {
        Timestamp cached = cachedMaxDayTime;
        if (cached != null && (System.currentTimeMillis() - dayCacheTime) < MAX_TIME_TTL_MS) {
            return cached;
        }
        synchronized (this) {
            if (cachedMaxDayTime != null && (System.currentTimeMillis() - dayCacheTime) < MAX_TIME_TTL_MS) {
                return cachedMaxDayTime;
            }
            cachedMaxDayTime = jdbc.getJdbcOperations().queryForObject(
                "SELECT MAX(MONITORTIME) FROM DW_AIR.T_ENV_AUTOMONI_DAY", Timestamp.class);
            dayCacheTime = System.currentTimeMillis();
            log.debug("Latest day time: {}", cachedMaxDayTime);
            return cachedMaxDayTime;
        }
    }

    // =========================================================
    // Row mappers
    // =========================================================
    private static class StationRowMapper implements RowMapper<StationDto> {
        @Override
        public StationDto mapRow(ResultSet rs, int rowNum) throws SQLException {
            StationDto s = new StationDto();
            s.setPointCode(rs.getString("POINT_CODE"));
            s.setPointName(rs.getString("POINT_NAME"));
            s.setRegionCode(rs.getString("REGION_CODE"));
            s.setRegionName(rs.getString("REGION_NAME"));
            s.setPointType(rs.getString("POINT_TYPE"));
            s.setLongitude(getDouble(rs, "LONGITUDE"));
            s.setLatitude(getDouble(rs, "LATITUDE"));
            s.setRegionType(rs.getString("REGIONTYPE"));
            s.setOldName(rs.getString("OLDNAME"));
            s.setPointType1(rs.getString("POINT_TYPE1"));
            s.setIsEnable(rs.getString("IS_ENABLE"));
            return s;
        }
    }

    private static class HourDataRowMapper implements RowMapper<HourDataDto> {
        @Override
        public HourDataDto mapRow(ResultSet rs, int rowNum) throws SQLException {
            HourDataDto dto = new HourDataDto();
            mapAirData(rs, dto);
            dto.setStatus(rs.getString("status"));
            // 气象字段来自 气象表(T_ENV_AUTOMONI_WEATHER_HOUR) JOIN；bydate 查询不带 JOIN 时这些列不存在，用容错读取返回 null。
            dto.setFs(getOptionalDouble(rs, "fs"));
            dto.setFx(getOptionalDouble(rs, "fx"));
            dto.setQw(getOptionalDouble(rs, "qw"));
            dto.setSd(getOptionalDouble(rs, "sd"));
            dto.setQy(getOptionalDouble(rs, "qy"));
            dto.setYl(getOptionalDouble(rs, "yl"));
            dto.setPm1(getOptionalDouble(rs, "pm1"));
            return dto;
        }
    }

    private static class DayDataRowMapper implements RowMapper<DayDataDto> {
        @Override
        public DayDataDto mapRow(ResultSet rs, int rowNum) throws SQLException {
            DayDataDto dto = new DayDataDto();
            mapAirData(rs, dto);
            // POINTTYPE is not present on the base day table.
            dto.setPointType(null);
            return dto;
        }
    }

    private static void mapAirData(ResultSet rs, AirDataDto dto) throws SQLException {
        dto.setMonitorTime(toLocalDateTime(rs.getTimestamp("monitortime")));
        dto.setRegionCode(rs.getString("regioncode"));
        dto.setRegionName(rs.getString("regionname"));
        dto.setPointCode(rs.getString("pointcode"));
        dto.setPointName(rs.getString("pointname"));
        dto.setAqi(getDouble(rs, "aqi"));
        dto.setSo2(getDouble(rs, "so2"));
        dto.setSo2_IAQI(getDouble(rs, "so2_iaqi"));
        dto.setNo2(getDouble(rs, "no2"));
        dto.setNo2_IAQI(getDouble(rs, "no2_iaqi"));
        dto.setPm10(getDouble(rs, "pm10"));
        dto.setPm10_IAQI(getDouble(rs, "pm10_iaqi"));
        dto.setCo(getDouble(rs, "co"));
        dto.setCo_IAQI(getDouble(rs, "co_iaqi"));
        dto.setO3_8(getDouble(rs, "o3_8"));
        dto.setO3_8_IAQI(getDouble(rs, "o3_8_iaqi"));
        dto.setO3(getDouble(rs, "o3"));
        dto.setO3_IAQI(getDouble(rs, "o3_iaqi"));
        dto.setPm25(getDouble(rs, "pm25"));
        dto.setPm25_IAQI(getDouble(rs, "pm25_iaqi"));
        dto.setPrimpollute(rs.getString("primpollute"));
        dto.setUpdateTime(toLocalDateTime(rs.getTimestamp("updatetime")));
        dto.setLongitude(getDouble(rs, "longitude"));
        dto.setLatitude(getDouble(rs, "latitude"));
        dto.setNo(getDouble(rs, "no"));
        dto.setNox(getDouble(rs, "nox"));
        dto.setNo_IAQI(getDouble(rs, "no_iaqi"));
        dto.setNox_IAQI(getDouble(rs, "nox_iaqi"));
        // AQI level is not stored on the base table — derive it from AQI.
        Double aqi = dto.getAqi();
        if (aqi != null) {
            dto.setAqilevel(calcAqiLevel(aqi));
            dto.setAqilevelIndex(calcAqiLevelIndex(aqi));
            dto.setAqilevelState(calcAqiLevel(aqi));
        }
    }

    // AQI level derivation (mirrors the Oracle getaqilevel function).
    private static String calcAqiLevel(Double aqi) {
        if (aqi == null) return null;
        if (aqi <= 50) return "优";
        if (aqi <= 100) return "良";
        if (aqi <= 150) return "轻度污染";
        if (aqi <= 200) return "中度污染";
        if (aqi <= 300) return "重度污染";
        return "严重污染";
    }

    private static String calcAqiLevelIndex(Double aqi) {
        if (aqi == null) return null;
        if (aqi <= 50) return "一级";
        if (aqi <= 100) return "二级";
        if (aqi <= 150) return "三级";
        if (aqi <= 200) return "四级";
        if (aqi <= 300) return "五级";
        return "六级";
    }

    private static Double getDouble(ResultSet rs, String column) throws SQLException {
        double v = rs.getDouble(column);
        return rs.wasNull() ? null : v;
    }

    /** 容错读数值列：列不存在（如 bydate 不带气象 JOIN）时返回 null，不抛异常。 */
    private static Double getOptionalDouble(ResultSet rs, String column) {
        try { double v = rs.getDouble(column); return rs.wasNull() ? null : v; }
        catch (SQLException e) { return null; }
    }

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    /**
     * 按监测网络分类查询站点。南山区 T_BAS_STATION，DISTRICT_CODE='440305000000' 限定南山区。
     * POINT_TYPE 映射到分类（南山区语义：0国控/1省控/2市控/3县控/4微站/5微站；实测全为 4=微站→城市网）。
     * 返回 [{categoryCode, categoryName, pointCode, pointName, pointType, lon, lat, ...}]
     */
    public List<Map<String, Object>> findStationsGroupedByNetwork() {
        // 分类定义：categoryCode → (categoryName, point_type)
        // 1国控网(type0) 2省控网(type1) 6城市网(type2/3/4/5 市控/县控/微站) 7对比站点
        String sql = "SELECT S.POINT_CODE, S.POINT_NAME, S.REGION_CODE, S.REGION_NAME, S.POINT_TYPE, " +
                "S.LONGITUDE, S.LATITUDE, S.DISTRICT_CODE AS REGIONTYPE, NULL AS OLDNAME, S.POINT_TYPE_NAME AS POINT_TYPE1, S.IS_ENABLE, " +
                "CASE S.POINT_TYPE " +
                "  WHEN 0 THEN '1' WHEN 1 THEN '2' ELSE '6' END AS CATEGORY_CODE " +
                "FROM DW_AIR.T_BAS_STATION S " +
                "WHERE S.DISTRICT_CODE = '440305000000' " +
                "AND S.LONGITUDE IS NOT NULL AND S.LATITUDE IS NOT NULL " +
                "ORDER BY CASE S.POINT_TYPE WHEN 0 THEN 1 WHEN 1 THEN 2 ELSE 6 END, S.POINT_CODE";
        return jdbc.queryForList(sql, java.util.Collections.emptyMap());
    }
}
