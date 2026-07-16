package com.example.air.task;

import com.example.air.dto.HourDataDto;
import com.example.air.dto.WeatherStationDto;
import com.example.air.repository.AirDataRepository;
import com.example.air.repository.WeatherStationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.File;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 风场预计算定时任务：每天 03:00 自动预生成最近 N 天的风场矢量网格文件，
 * 供前端按日期加载（避免前端实时计算的卡顿）。
 *
 * 算法与 _tools/precompute-wind.cjs 一致：
 *   气象站 u/v → 客观分析 IDW(多重扫描半径 0.3/0.2/0.1°) → 0.015° 网格 → 市域掩膜 → 矢量网格 JSON
 *
 * 集成在项目内，后端启动才生效，不依赖外部 Node/系统任务计划。
 */
@Component
public class WindFieldPrecomputeTask {

    private static final Logger log = LoggerFactory.getLogger(WindFieldPrecomputeTask.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    static {
        // 注册 Java 8 date/time 模块，支持序列化 LocalDateTime（HourDataDto.MONITORTIME 等）。
        MAPPER.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        MAPPER.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Autowired
    private WeatherStationRepository weatherStationRepository;

    @Autowired
    private AirDataRepository airDataRepository;

    // 静态资源目录（wind-field*.json 输出位置）—— 部署无关，由 WindFieldOutputDir 解析
    // （dev 用 src 资源目录；war/外部 Tomcat 回退到 ${user.home}/.air-monitor/vendor-data）。
    @Autowired
    private com.example.air.config.WindFieldOutputDir outputDirBean;

    private File outDir() {
        return outputDirBean.getDir();
    }

    // 预生成最近天数
    @Value("${windfield.days:7}")
    private int days;

    // 每小时定时刷新最近 N 天（含今天）：重生成风场/air-hour 文件 + 清 byDate 缓存让其重查库，
    // 保证历史数据修正/补录后最多 1 小时自动生效。默认 3 天（够覆盖近期频繁修正）。
    @Value("${windfield.refresh-days:3}")
    private int refreshDays;

    // 南山区多边形经纬度环 [[lat,lng],...]，启动时从 zhenjie.geojson 读取
    private List<double[][]> nanshanRings = new ArrayList<>();
    private double lon0, lat0, lon1, lat1;

    @PostConstruct
    public void init() {
        loadNanshanPolygon();
    }

    /** 每天 03:00 执行（cron: 秒 分 时 日 月 周）。 */
    @Scheduled(cron = "0 0 3 * * ?")
    public void precomputeDaily() {
        doPrecompute();
    }

    /**
     * 每小时 :15 刷新最近 refreshDays 天：重生成风场 + 空气站文件 + 默认 wind-field.json，
     * 并清这些天的 byDate 内存缓存（强制下次请求重查库取最新数据）。
     *
     * "今天"数据持续入库需要刷新；"历史日期"数据可能被修正/补录——本任务让最近 N 天的
     * 缓存与文件最多 1 小时自动更新，无需重启或手动预热。
     * （findHourDataByDate/findWeatherStationsByDate 对"今天"不缓存，故今天总取最新入库数据。）
     */
    @Scheduled(cron = "0 15 * * * ?")
    public void refreshRecent() {
        int n = Math.max(1, refreshDays);
        int total = 0;
        for (int i = 0; i < n; i++) {
            LocalDate date = LocalDate.now().minusDays(i);
            try {
                total += generateByDate(date);
                // 清该天 byDate 缓存：历史日期被修正/补录后，下次请求重查库取最新
                airDataRepository.invalidateHourByDate(date);
                weatherStationRepository.invalidateWeatherByDate(date);
            } catch (Exception e) {
                log.warn("[WindField] 小时刷新 {} 失败: {}", date, e.getMessage());
            }
        }
        try { generateDefault(); } catch (Exception e) {
            log.warn("[WindField] 默认文件刷新失败: {}", e.getMessage());
        }
        log.info("[WindField] 小时刷新最近 {} 天完成, 共 {} 帧", n, total);
    }

    /**
     * 启动后延迟 20s 执行一次预生成（便于首次启动即有数据 + 验证）。
     * fixedDelay 从启动完成算起，仅执行一次（靠 initialDelay + 不重复因为单次足够，
     * 这里用 fixedDelay 会周期执行，故改用启动事件延迟触发）。
     */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void onStartup() {
        // 启动后 20s 异步执行一次（不阻塞启动）
        new Thread(() -> {
            try { Thread.sleep(20000); } catch (InterruptedException ignored) {}
            doPrecompute();
        }, "windfield-startup").start();
    }

    private void doPrecompute() {
        log.info("[WindField] 开始预生成最近 {} 天风场...", days);
        int total = 0;
        for (int i = 0; i < days; i++) {
            LocalDate date = LocalDate.now().minusDays(i);
            try {
                int n = generateByDate(date);
                total += n;
            } catch (Exception e) {
                log.warn("[WindField] {} 生成失败: {}", date, e.getMessage());
            }
        }
        // 同时生成默认 wind-field.json（最近24h，供初始加载）
        try { generateDefault(); } catch (Exception e) {
            log.warn("[WindField] 默认文件生成失败: {}", e.getMessage());
        }
        log.info("[WindField] 完成，共 {} 帧", total);
    }

    /** 生成指定日期的风场文件 wind-field-YYYY-MM-DD.json + 空气站小时数据 air-hour-YYYY-MM-DD.json，返回帧数。 */
    private int generateByDate(LocalDate date) throws Exception {
        // 1) 风场
        List<WeatherStationDto> records = weatherStationRepository.findWeatherStationsByDate(date);
        int wfFrames = 0;
        if (records != null && !records.isEmpty()) {
            List<Map<String, Object>> frames = buildFrames(records);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("type", "vector");
            out.put("date", date.toString());
            out.put("refMagnitude", 5);
            out.put("refLength", 0.024);
            out.put("minDistance", 0.03);
            out.put("frames", frames);
            File f = new File(outDir(), "wind-field-" + date.toString() + ".json");
            MAPPER.writeValue(f, out);
            wfFrames = frames.size();
            log.info("[WindField] {} -> {} 帧, {}", date, wfFrames, f.getName());
        } else {
            log.info("[WindField] {} 无气象数据，跳过风场", date);
        }
        // 2) 空气站小时数据（切日期时直接读文件，避免慢查库）。
        //    用带气象 JOIN 的查询，让缓存文件带 fs/fx/qw/sd/qy/yl，前端切历史日期时抽屉能展示气象。
        try {
            List<HourDataDto> hours = airDataRepository.findHourDataByDateWithWeather(date);
            if (hours != null && !hours.isEmpty()) {
                File af = new File(outDir(), "air-hour-" + date.toString() + ".json");
                MAPPER.writeValue(af, hours);
                log.info("[AirHour] {} -> {} 行, {}", date, hours.size(), af.getName());
            }
        } catch (Exception e) {
            log.warn("[AirHour] {} 生成失败: {}", date, e.getMessage());
        }
        return wfFrames;
    }

    /** 生成默认 wind-field.json（最近24h）。 */
    private void generateDefault() throws Exception {
        List<WeatherStationDto> records = weatherStationRepository.findRecentWeatherStations(24);
        if (records == null || records.isEmpty()) return;
        List<Map<String, Object>> frames = buildFrames(records);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "vector");
        out.put("generated", LocalDateTime.now().toString());
        out.put("refMagnitude", 5);
        out.put("refLength", 0.024);
        out.put("minDistance", 0.03);
        out.put("frames", frames);
        File f = new File(outDir(), "wind-field.json");
        MAPPER.writeValue(f, out);
        log.info("[WindField] 默认文件 -> {} 帧, {}", frames.size(), f.getName());
    }

    /** 按 DDATETIME 分帧，每帧算矢量网格。 */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> buildFrames(List<WeatherStationDto> records) {
        // 按 DDATETIME 分组
        Map<String, List<WeatherStationDto>> byTime = new TreeMap<>();
        for (WeatherStationDto w : records) {
            if (w.getDdatetime() == null) continue;
            byTime.computeIfAbsent(w.getDdatetime(), k -> new ArrayList<>()).add(w);
        }
        List<Map<String, Object>> frames = new ArrayList<>();
        double[] rscan = {0.3, 0.2, 0.1};
        double gstep = 0.007;  // 网格步长°：0.015→0.007 加密约5倍（南山区范围小，0.007°≈0.7km 网格）
        for (Map.Entry<String, List<WeatherStationDto>> e : byTime.entrySet()) {
            // 站点 u/v
            List<double[]> sArr = new ArrayList<>();  // {lng, lat, u, v, ws}
            for (WeatherStationDto w : e.getValue()) {
                if (w.getLon() == null || w.getLat() == null || w.getWd10df() == null || w.getWd10dd() == null) continue;
                // ws=风力等级(0~7 蒲福), dir=风向(度,来向)。南山区 WINDSPEED 字段为等级而非 m/s。
                double ws = w.getWd10df(), dir = w.getWd10dd();
                if (ws < 0.5) continue;        // 等级0=无风，跳过
                if (ws > 12) continue;         // 蒲福风级≤12，>12 为脏值(如16/149)跳过
                double rad = Math.toRadians(dir);
                double u = -Math.sin(rad) * ws, v = -Math.cos(rad) * ws;  // 等级作为矢量量级
                sArr.add(new double[]{w.getLon(), w.getLat(), u, v, ws});
            }
            if (sArr.isEmpty()) continue;
            // 网格
            List<double[]> grid = new ArrayList<>();
            for (double lat = lat0; lat <= lat1; lat += gstep) {
                for (double lng = lon0; lng <= lon1; lng += gstep) {
                    if (!inNanshan(lng, lat)) continue;
                    double[] uv = objAnal(sArr, lng, lat, rscan);
                    if (uv == null) continue;
                    double ws = Math.hypot(uv[0], uv[1]);
                    if (ws < 0.1) continue;
                    grid.add(new double[]{round(lng, 4), round(lat, 4), round(uv[0], 3), round(uv[1], 3), round(ws, 2)});
                }
            }
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("time", e.getKey());
            frame.put("grid", grid);
            frames.add(frame);
        }
        return frames;
    }

    /** 多重扫描半径客观分析 IDW。返回 {u, v} 或 null。 */
    private double[] objAnal(List<double[]> sArr, double lng, double lat, double[] rscan) {
        for (double r : rscan) {
            double sumU = 0, sumV = 0, sumW = 0;
            boolean found = false;
            for (double[] s : sArr) {
                double dx = (lng - s[0]) * Math.cos(Math.toRadians(lat));
                double dy = lat - s[1];
                double d = Math.hypot(dx, dy);
                if (d > r) continue;
                found = true;
                double w = 1.0 / (d * d + 1e-6);
                sumU += s[2] * w; sumV += s[3] * w; sumW += w;
            }
            if (found && sumW > 0) return new double[]{sumU / sumW, sumV / sumW};
        }
        return null;
    }

    /** 射线法点在南山区多边形内（含孔洞）。 */
    private boolean inNanshan(double lng, double lat) {
        if (lng < lon0 || lng > lon1 || lat < lat0 || lat > lat1) return false;
        boolean inside = false;
        for (double[][] ring : nanshanRings) {
            int cnt = 0;
            for (int i = 0, j = ring.length - 1; i < ring.length; j = i++) {
                double yi = ring[i][0], xi = ring[i][1], yj = ring[j][0], xj = ring[j][1];
                if ((yi > lat) != (yj > lat)) {
                    double xint = (xj - xi) * (lat - yi) / (yj - yi) + xi;
                    if (lng < xint) cnt++;
                }
            }
            if ((cnt & 1) == 1) inside = !inside;
        }
        return inside;
    }

    /**
     * 读 zhenjie.geojson：优先输出目录下的文件（dev），否则 classpath（war/jar 内嵌）。
     * 返回 null 表示文件与 classpath 均无（风场网格将为空，但不阻断启动）。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> readZhenjieGeojson() {
        File geoFile = new File(outDir(), "zhenjie.geojson");
        try {
            if (geoFile.exists()) {
                log.info("[WindField] 从文件读取 zhenjie.geojson: {}", geoFile.getAbsolutePath());
                return MAPPER.readValue(geoFile, Map.class);
            }
            org.springframework.core.io.ClassPathResource cpr =
                    new org.springframework.core.io.ClassPathResource("static/vendor/data/zhenjie.geojson");
            if (cpr.exists()) {
                log.info("[WindField] 从 classpath 读取 zhenjie.geojson");
                try (java.io.InputStream is = cpr.getInputStream()) {
                    return MAPPER.readValue(is, Map.class);
                }
            }
            log.warn("[WindField] 找不到 zhenjie.geojson（文件 {} 与 classpath 均无）", geoFile.getAbsolutePath());
        } catch (Exception e) {
            log.error("[WindField] 加载 zhenjie.geojson 失败", e);
        }
        return null;
    }

    /** 启动时读 zhenjie.geojson 建南山区多边形 + bbox。 */
    @SuppressWarnings("unchecked")
    private void loadNanshanPolygon() {
        try {
            Map<String, Object> geo = readZhenjieGeojson();
            if (geo == null) return;
            List<Map<String, Object>> features = (List<Map<String, Object>>) geo.get("features");
            lon0 = 180; lat0 = 90; lon1 = -180; lat1 = -90;
            for (Map<String, Object> feat : features) {
                Map<String, Object> g = (Map<String, Object>) feat.get("geometry");
                if (g == null) continue;
                String type = (String) g.get("type");
                List<?> coords = (List<?>) g.get("coordinates");
                if ("Polygon".equals(type)) {
                    List<?> outer = (List<?>) coords.get(0);
                    List<double[]> ring = new ArrayList<>();
                    for (Object p : outer) {
                        List<?> pt = (List<?>) p;
                        double lng = ((Number) pt.get(0)).doubleValue();
                        double lat = ((Number) pt.get(1)).doubleValue();
                        ring.add(new double[]{lat, lng});  // [lat,lng]
                        if (lng < lon0) lon0 = lng; if (lng > lon1) lon1 = lng;
                        if (lat < lat0) lat0 = lat; if (lat > lat1) lat1 = lat;
                    }
                    if (!ring.isEmpty()) nanshanRings.add(ring.toArray(new double[0][]));
                } else if ("MultiPolygon".equals(type)) {
                    // 遍历所有 polygon（街道界可能多部件/飞地），每个取外环 poly.get(0) 建一个 ring。
                    for (Object polyObj : coords) {
                        List<?> poly = (List<?>) polyObj;
                        if (poly.isEmpty()) continue;
                        List<?> outer = (List<?>) poly.get(0);
                        List<double[]> ring = new ArrayList<>();
                        for (Object p : outer) {
                            List<?> pt = (List<?>) p;
                            double lng = ((Number) pt.get(0)).doubleValue();
                            double lat = ((Number) pt.get(1)).doubleValue();
                            ring.add(new double[]{lat, lng});
                            if (lng < lon0) lon0 = lng; if (lng > lon1) lon1 = lng;
                            if (lat < lat0) lat0 = lat; if (lat > lat1) lat1 = lat;
                        }
                        if (!ring.isEmpty()) nanshanRings.add(ring.toArray(new double[0][]));
                    }
                }
            }
            log.info("[WindField] 加载南山区多边形: {} 环, bbox lon[{},{}] lat[{},{}]",
                    nanshanRings.size(), lon0, lon1, lat0, lat1);
        } catch (Exception e) {
            log.error("[WindField] 解析 zhenjie.geojson 失败", e);
        }
    }

    private static double round(double v, int scale) {
        double p = Math.pow(10, scale);
        return Math.round(v * p) / p;
    }
}
