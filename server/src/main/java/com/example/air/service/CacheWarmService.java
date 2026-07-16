package com.example.air.service;

import com.example.air.config.WindFieldOutputDir;
import com.example.air.dto.DayDataDto;
import com.example.air.dto.HourDataDto;
import com.example.air.dto.StationDto;
import com.example.air.dto.WeatherStationDto;
import com.example.air.repository.AirDataRepository;
import com.example.air.repository.WeatherStationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 内存缓存预热服务。
 *
 * 后端各查询接口用 DCL 双检锁做应用级缓存，但缓存是懒加载——首个真实请求才查库，
 * 冷启时较慢。本服务主动把缓存填好：
 *   - warmLatest()         ：重建 maxTime-keyed 缓存（站点/最新小时/最近24h/最新日/最近30天）。
 *                            这些缓存本身按 maxTime 自失效，maxTime 不变时调用即命中（cheap）。
 *   - warmByDate(days)     ：预热最近 N 天的 byDate 缓存（小时+气象），LRU 最多 32 天。
 *   - warm(days)           ：warmLatest + warmByDate，后台线程异步执行，running 标志防并发。
 *   - checkAndWarmIfChanged()：探测最新小时时间是否变化，变化才重建（调度任务每 5 分钟调用）。
 *
 * 预计算 JSON 文件（风场/air-hour）由 WindFieldPrecomputeTask 负责，不在本服务范围。
 */
@Service
public class CacheWarmService {

    private static final Logger log = LoggerFactory.getLogger(CacheWarmService.class);

    private final AirDataRepository airRepo;
    private final WeatherStationRepository weatherRepo;
    private final WindFieldOutputDir outputDirBean;

    /** 手动预热进行中标志（防并发重复触发占满连接池） */
    private final AtomicBoolean running = new AtomicBoolean(false);
    /** byDate 预热进度（已完成天数） */
    private final AtomicInteger done = new AtomicInteger(0);
    private volatile int total = 0;
    private volatile long lastWarmAt = 0L;
    private volatile String lastResult = null;
    /** 最近一次观察到的最新小时 monitortime，用于检测数据是否更新 */
    private volatile Timestamp lastSeenMaxHourTime = null;

    public CacheWarmService(AirDataRepository airRepo, WeatherStationRepository weatherRepo,
                            WindFieldOutputDir outputDirBean) {
        this.airRepo = airRepo;
        this.weatherRepo = weatherRepo;
        this.outputDirBean = outputDirBean;
    }

    /**
     * 重建 maxTime-keyed 缓存：站点/最新小时/最近24h/最新日/最近30天。
     * 同步执行。每个调用本身就是 "miss→查库→填缓存"，maxTime 不变时为命中（cheap）。
     * 返回各行数摘要。
     */
    public Map<String, Object> warmLatest() {
        Map<String, Object> result = new LinkedHashMap<>();
        long t0 = System.currentTimeMillis();
        try {
            List<StationDto> st = airRepo.findAllStations();
            result.put("stations", st == null ? 0 : st.size());

            List<HourDataDto> lh = airRepo.findLatestHourData();
            result.put("latestHour", lh == null ? 0 : lh.size());

            List<HourDataDto> rh = airRepo.findRecentHourData(24);
            result.put("recentHour24", rh == null ? 0 : rh.size());

            List<DayDataDto> ld = airRepo.findLatestDayData();
            result.put("latestDay", ld == null ? 0 : ld.size());

            List<DayDataDto> rd = airRepo.findRecentDayData(30);
            result.put("recentDay30", rd == null ? 0 : rd.size());
        } catch (Exception e) {
            result.put("error", e.getMessage());
            log.warn("[CacheWarm] warmLatest 部分失败: {}", e.getMessage());
        }
        result.put("elapsedMs", System.currentTimeMillis() - t0);

        // 记录观察到的最新小时时间
        try {
            Timestamp cur = airRepo.getLatestHourTime();
            if (cur != null) lastSeenMaxHourTime = cur;
            result.put("maxHourTime", cur == null ? null : cur.toString());
        } catch (Exception ignored) {
            // getLatestHourTime 失败不影响整体预热结果
        }
        return result;
    }

    /**
     * 预热最近 N 天的 byDate 缓存（小时 + 气象）。同步执行，逐日更新进度。
     */
    public Map<String, Object> warmByDate(int days) {
        Map<String, Object> result = new LinkedHashMap<>();
        int ok = 0, fail = 0;
        long t0 = System.currentTimeMillis();
        for (int i = 0; i < days; i++) {
            LocalDate date = LocalDate.now().minusDays(i);
            try {
                List<HourDataDto> h = airRepo.findHourDataByDate(date);
                List<WeatherStationDto> w = weatherRepo.findWeatherStationsByDate(date);
                ok++;
                log.debug("[CacheWarm] byDate {} -> 小时{} 气象{}", date,
                        h == null ? 0 : h.size(), w == null ? 0 : w.size());
            } catch (Exception e) {
                fail++;
                log.warn("[CacheWarm] byDate {} 失败: {}", date, e.getMessage());
            }
            done.incrementAndGet();
        }
        result.put("days", days);
        result.put("ok", ok);
        result.put("fail", fail);
        result.put("elapsedMs", System.currentTimeMillis() - t0);
        return result;
    }

    /**
     * 完整预热 = warmLatest + warmByDate(days)，后台线程异步执行，立即返回。
     * 已在执行中则返回 already-running（不并发跑第二份）。
     */
    public Map<String, Object> warm(int days) {
        Map<String, Object> resp = new LinkedHashMap<>();
        if (!running.compareAndSet(false, true)) {
            resp.put("status", "already-running");
            resp.put("progress", done.get() + "/" + total);
            return resp;
        }
        // byDate 天数作为进度分母（warmLatest 为前置快步，不计入 done）
        total = days;
        done.set(0);

        Thread th = new Thread(() -> {
            try {
                Map<String, Object> latest = warmLatest();
                Map<String, Object> bydate = warmByDate(days);
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("latest", latest);
                r.put("byDate", bydate);
                lastResult = r.toString();
                lastWarmAt = System.currentTimeMillis();
                log.info("[CacheWarm] 预热完成: {}", lastResult);
            } catch (Exception e) {
                lastResult = "error: " + e.getMessage();
                log.warn("[CacheWarm] 预热异常", e);
            } finally {
                running.set(false);
            }
        }, "cache-warm");
        th.setDaemon(true);
        th.start();

        resp.put("status", "started");
        resp.put("days", days);
        resp.put("message", "后台预热中，GET /api/cache/status 查看进度");
        return resp;
    }

    /**
     * 调度任务调用：探测最新小时时间是否变化，变化才重建 maxTime-keyed 缓存。
     * 多数调用为无变化（getLatestHourTime 走 5min TTL 缓存，cheap）。
     * 手动预热进行中则跳过（手动预热已覆盖 latest）。
     *
     * @return true 表示检测到新数据并重建了缓存。
     */
    public boolean checkAndWarmIfChanged() {
        if (running.get()) return false; // 手动预热进行中，跳过
        Timestamp cur;
        try {
            cur = airRepo.getLatestHourTime();
        } catch (Exception e) {
            log.debug("[CacheWarm] 探测最大时间失败: {}", e.getMessage());
            return false;
        }
        if (cur == null) return false;
        if (cur.equals(lastSeenMaxHourTime)) return false;

        boolean first = lastSeenMaxHourTime == null;
        lastSeenMaxHourTime = cur;
        log.info("[CacheWarm] 检测到{}最大时间 {}，重建最新缓存", first ? "首次" : "新", cur);
        try {
            Map<String, Object> r = warmLatest();
            lastResult = r.toString();
            lastWarmAt = System.currentTimeMillis();
        } catch (Exception e) {
            log.warn("[CacheWarm] 重建失败: {}", e.getMessage());
        }
        return true;
    }

    /**
     * 同步预热最新缓存（启动事件用）。直接调 warmLatest 并记录结果。
     */
    public Map<String, Object> warmLatestSync() {
        Map<String, Object> r = warmLatest();
        lastResult = r.toString();
        lastWarmAt = System.currentTimeMillis();
        return r;
    }

    /** 预热状态：是否运行中、进度、上次预热时间、当前缓存最大时间、上次结果。 */
    public Map<String, Object> status() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("running", running.get());
        s.put("progress", done.get() + "/" + total);
        s.put("lastWarmAt", lastWarmAt == 0 ? null : new java.util.Date(lastWarmAt).toString());
        s.put("lastSeenMaxHourTime", lastSeenMaxHourTime == null ? null : lastSeenMaxHourTime.toString());
        s.put("lastResult", lastResult);
        return s;
    }

    /**
     * 扫描预计算输出目录，列出已生成 air-hour-YYYY-MM-DD.json 文件的日期清单。
     * 供前端日期选择器展示"缓存已覆盖 min ~ max（共N天）"并约束可选下限。
     * 以 air-hour 文件为准（空气站小时数据是切日期时主加载对象；风场文件同步生成，日期一致）。
     */
    public Map<String, Object> listPrecomputeDates() {
        Map<String, Object> r = new LinkedHashMap<>();
        java.io.File dir = outputDirBean.getDir();
        java.util.List<String> dates = new java.util.ArrayList<>();
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("air-hour-(\\d{4}-\\d{2}-\\d{2})\\.json");
        java.io.File[] files = dir.listFiles();
        if (files != null) {
            for (java.io.File f : files) {
                if (!f.isFile()) continue;
                java.util.regex.Matcher m = p.matcher(f.getName());
                if (m.matches()) dates.add(m.group(1));
            }
        }
        java.util.Collections.sort(dates);
        r.put("count", dates.size());
        r.put("min", dates.isEmpty() ? null : dates.get(0));
        r.put("max", dates.isEmpty() ? null : dates.get(dates.size() - 1));
        r.put("dates", dates);
        r.put("dir", dir.getAbsolutePath());
        return r;
    }
}
