package com.example.air.repository;

import com.example.air.dto.WeatherStationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 南山区气象站数据访问（T_BAS_STATION 站点 + T_ENV_AUTOMONI_WEATHER_HOUR 气象）。
 * 风场叠加专用：返回在线气象站的最新小时风向/风速。
 */
@Repository
public class WeatherStationRepository {

    private static final Logger log = LoggerFactory.getLogger(WeatherStationRepository.class);
    private static final long TTL_MS = 300_000; // 5 min

    private final NamedParameterJdbcTemplate jdbc;

    public WeatherStationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String COLS =
            "S.POINT_CODE AS OBTID, S.POINT_NAME AS OBTNAME, S.LONGITUDE AS LON, S.LATITUDE AS LAT, S.REGION_NAME AS REGIONNAME, S.POINT_TYPE AS TYPE, " +
            "TO_CHAR(H.MONITORTIME, 'YYYY-MM-DD HH24:MI') AS DDATETIME, H.WINDSPEED AS WD10DF, H.WINDDIR AS WD10DD";

    /**
     * 在线气象站 + 最新小时风向/风速：
     * 取气象表 JOIN 站点表。坐标经纬度必须非空。
     * 注：DDATETIME 由 TO_CHAR(MONITORTIME,'YYYY-MM-DD HH24:MI') 生成 'yyyy-MM-dd HH:mm' 字符串，全程按字符串处理。
     * 风列映射：WD10DF←WINDSPEED(风速)、WD10DD←WINDDIR(风向 度，来向)，与 WindFieldPrecomputeTask 一致。
     */
    public List<WeatherStationDto> findLatestWeatherStations() {
        String maxTime = getLatestTime();
        if (maxTime == null) return Collections.emptyList();
        List<WeatherStationDto> snap = cached;
        if (snap != null && maxTime.equals(cachedKey)) {
            return snap;
        }
        synchronized (this) {
            if (this.cached != null && maxTime.equals(cachedKey)) {
                return this.cached;
            }
            String sql = "SELECT " + COLS + " FROM DW_AIR.T_ENV_AUTOMONI_WEATHER_HOUR H " +
                    "INNER JOIN DW_AIR.T_BAS_STATION S ON H.POINT_CODE = S.POINT_CODE " +
                    "WHERE H.MONITORTIME = TO_DATE(?, 'YYYY-MM-DD HH24:MI') AND S.LONGITUDE IS NOT NULL AND S.LATITUDE IS NOT NULL";
            this.cached = jdbc.getJdbcOperations()
                    .query(sql, new Object[]{maxTime}, new WeatherStationRowMapper());
            this.cachedKey = maxTime;
            log.debug("Loaded {} online weather stations for time {}", this.cached.size(), maxTime);
            return this.cached;
        }
    }

    /**
     * 最近 N 小时的气象站数据（含 DDATETIME，前端按帧匹配时间实现风场随时间变动）。
     * DDATETIME 为 TO_CHAR(MONITORTIME) 生成的 'yyyy-MM-dd HH:mm' 字符串，字符串比较即等价时间序。
     * 下界时间在 Java 侧计算（避免频繁函数调用），传字符串进 SQL 后用 TO_DATE 比较。
     */
    public List<WeatherStationDto> findRecentWeatherStations(int hours) {
        String maxTime = getLatestTime();
        if (maxTime == null) return Collections.emptyList();
        String key = hours + "|" + maxTime;
        List<WeatherStationDto> snap = recentCached;
        if (snap != null && key.equals(recentKey)) {
            return snap;
        }
        synchronized (this) {
            if (this.recentCached != null && key.equals(this.recentKey)) {
                return this.recentCached;
            }
            // maxTime 形如 'yyyy-MM-dd HH:mm'，Java 侧解析后减 hours 小时，格式化回同格式字符串。
            String lower;
            try {
                java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
                java.time.LocalDateTime lt = java.time.LocalDateTime.parse(maxTime.trim(), fmt).minusHours(hours);
                lower = lt.format(fmt);
            } catch (Exception e) {
                log.warn("解析 maxTime 失败，回退为 maxTime 本身: {}", maxTime, e);
                lower = maxTime;
            }
            String sql = "SELECT " + COLS + " FROM DW_AIR.T_ENV_AUTOMONI_WEATHER_HOUR H " +
                    "INNER JOIN DW_AIR.T_BAS_STATION S ON H.POINT_CODE = S.POINT_CODE " +
                    "WHERE H.MONITORTIME > TO_DATE(?, 'YYYY-MM-DD HH24:MI') AND S.LONGITUDE IS NOT NULL AND S.LATITUDE IS NOT NULL";
            this.recentCached = jdbc.getJdbcOperations()
                    .query(sql, new Object[]{lower}, new WeatherStationRowMapper());
            this.recentKey = key;
            log.debug("Loaded {} recent weather station rows ({}h, lower={}) for time {}", this.recentCached.size(), hours, lower, maxTime);
            return this.recentCached;
        }
    }

    /**
     * 按日期查气象站数据（该日 01:00 ~ 24:00，MONITORTIME 用 TO_DATE 范围比较）。
     * 供前端切换任意日期时预计算该日风场用。按日期缓存（有界 LRU，最多 48 天，覆盖 windfield.days=40 的预生成范围）。
     */
    private static final int BYDATE_CACHE_MAX = 48;
    private final Map<java.time.LocalDate, List<WeatherStationDto>> byDateCache =
            Collections.synchronizedMap(new LinkedHashMap<java.time.LocalDate, List<WeatherStationDto>>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<java.time.LocalDate, List<WeatherStationDto>> eldest) {
                    return size() > BYDATE_CACHE_MAX;
                }
            });
    public List<WeatherStationDto> findWeatherStationsByDate(java.time.LocalDate date) {
        // 今天的数据持续入库，不缓存（避免部分数据锁定致陈旧）；历史日期完整不变，走 LRU 缓存。
        if (date.equals(java.time.LocalDate.now())) {
            return queryWeatherStationsByDate(date);
        }
        List<WeatherStationDto> hit = byDateCache.get(date);
        if (hit != null) {
            return hit;
        }
        synchronized (byDateCache) {
            hit = byDateCache.get(date);
            if (hit != null) {
                return hit;
            }
            List<WeatherStationDto> rows = queryWeatherStationsByDate(date);
            byDateCache.put(date, rows);
            return rows;
        }
    }

    /** 按日期查气象站数据（该日 01:00 ~ 24:00）的实际查库逻辑，供 findWeatherStationsByDate 复用。 */
    private List<WeatherStationDto> queryWeatherStationsByDate(java.time.LocalDate date) {
        // DDATETIME 形如 'yyyy-MM-dd HH:mm'，1点~24点 = 当日01:00 ~ 次日00:00
        String start = date.atTime(1, 0).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String end = date.plusDays(1).atTime(0, 0).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String sql = "SELECT " + COLS + " FROM DW_AIR.T_ENV_AUTOMONI_WEATHER_HOUR H " +
                "INNER JOIN DW_AIR.T_BAS_STATION S ON H.POINT_CODE = S.POINT_CODE " +
                "WHERE H.MONITORTIME >= TO_DATE(?, 'YYYY-MM-DD HH24:MI') AND H.MONITORTIME <= TO_DATE(?, 'YYYY-MM-DD HH24:MI') AND S.LONGITUDE IS NOT NULL AND S.LATITUDE IS NOT NULL";
        List<WeatherStationDto> rows = jdbc.getJdbcOperations().query(sql, new Object[]{start, end}, new WeatherStationRowMapper());
        log.debug("Loaded {} weather rows by date {}", rows.size(), date);
        return rows;
    }

    /** 清除指定日期的 byDate 缓存（强制下次重查库取最新数据）。null=清全部。 */
    public void invalidateWeatherByDate(java.time.LocalDate date) {
        if (date == null) byDateCache.clear();
        else byDateCache.remove(date);
    }

    // 最新时间缓存（DCL）—— MAX(MONITORTIME) 用 TO_CHAR 转 'yyyy-MM-dd HH:mm' 字符串取。
    private volatile String cachedMaxTime;
    private volatile long timeCacheAt;

    private String getLatestTime() {
        String t = cachedMaxTime;
        if (t != null && (System.currentTimeMillis() - timeCacheAt) < TTL_MS) {
            return t;
        }
        synchronized (this) {
            if (cachedMaxTime != null && (System.currentTimeMillis() - timeCacheAt) < TTL_MS) {
                return cachedMaxTime;
            }
            cachedMaxTime = jdbc.getJdbcOperations().queryForObject(
                    "SELECT TO_CHAR(MAX(MONITORTIME), 'YYYY-MM-DD HH24:MI') FROM DW_AIR.T_ENV_AUTOMONI_WEATHER_HOUR", String.class);
            timeCacheAt = System.currentTimeMillis();
            return cachedMaxTime;
        }
    }

    // 结果缓存，按最新时间自失效
    private volatile List<WeatherStationDto> cached;
    private volatile String cachedKey;
    // 最近 N 小时结果缓存
    private volatile List<WeatherStationDto> recentCached;
    private volatile String recentKey;

    private static class WeatherStationRowMapper implements RowMapper<WeatherStationDto> {
        @Override
        public WeatherStationDto mapRow(ResultSet rs, int rowNum) throws SQLException {
            WeatherStationDto d = new WeatherStationDto();
            d.setObtId(rs.getString("OBTID"));
            d.setObtName(rs.getString("OBTNAME"));
            // 坐标/风向/风速容错读取：历史数据个别行类型异常时不致整查询失败。
            d.setLon(getNullableDouble(rs, "LON"));
            d.setLat(getNullableDouble(rs, "LAT"));
            d.setRegionName(rs.getString("REGIONNAME"));
            d.setType(rs.getString("TYPE"));
            d.setDdatetime(rs.getString("DDATETIME"));
            d.setWd10df(getNullableDouble(rs, "WD10DF"));
            d.setWd10dd(getNullableDouble(rs, "WD10DD"));
            return d;
        }

        /** 容错读取数值列：类型不匹配/为空时返回 null，而非抛异常中断整批。 */
        private static Double getNullableDouble(ResultSet rs, String col) {
            try {
                double v = rs.getDouble(col);
                return rs.wasNull() ? null : v;
            } catch (Exception e) {
                return null;
            }
        }
    }
}
