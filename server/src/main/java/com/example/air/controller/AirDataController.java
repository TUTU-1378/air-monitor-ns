package com.example.air.controller;

import com.example.air.dto.AqiLevelDto;
import com.example.air.dto.DayDataDto;
import com.example.air.dto.HourDataDto;
import com.example.air.dto.StationDto;
import com.example.air.dto.WeatherStationDto;
import com.example.air.service.AirDataService;
import com.example.air.service.CacheWarmService;
import com.example.air.repository.WeatherStationRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/monitor")
@CrossOrigin(origins = "*")
public class AirDataController {

    private final AirDataService service;
    private final WeatherStationRepository weatherStationRepository;
    private final CacheWarmService cacheWarmService;

    public AirDataController(AirDataService service,
                             WeatherStationRepository weatherStationRepository,
                             CacheWarmService cacheWarmService) {
        this.service = service;
        this.weatherStationRepository = weatherStationRepository;
        this.cacheWarmService = cacheWarmService;
    }

    @GetMapping("/stations")
    public List<StationDto> stations() {
        return service.getStations();
    }

    /** 站点按监测网络分类（7类：国控网/省控网/粤港点/路边站/港口站/城市网/对比站点）。 */
    @GetMapping("/stations/grouped")
    public java.util.List<java.util.Map<String, Object>> stationsGrouped() {
        return service.getStationsGroupedByNetwork();
    }

    @GetMapping("/airdata/hour")
    public List<HourDataDto> hourData(
            @RequestParam(name = "monitorTime", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime monitorTime) {
        return service.getHourData(monitorTime);
    }

    @GetMapping("/airdata/hour/latest")
    public List<HourDataDto> latestHourData() {
        return service.getHourData(null);
    }

    @GetMapping("/airdata/hour/recent")
    public List<HourDataDto> recentHourData(@RequestParam(name = "hours", defaultValue = "24") int hours) {
        return service.getRecentHourData(Math.max(1, Math.min(hours, 168)));
    }

    /** 按日期查 1~24 点的小时数据（前端切换任意日期用）。date=YYYY-MM-DD */
    @GetMapping("/airdata/hour/bydate")
    public List<HourDataDto> hourDataByDate(
            @RequestParam(name = "date") @DateTimeFormat(pattern = "yyyy-MM-dd") java.time.LocalDate date) {
        return service.getHourDataByDate(date);
    }

    @GetMapping("/airdata/day")
    public List<DayDataDto> dayData(
            @RequestParam(name = "monitorTime", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime monitorTime) {
        return service.getDayData(monitorTime);
    }

    @GetMapping("/airdata/day/latest")
    public List<DayDataDto> latestDayData() {
        return service.getDayData(null);
    }

    @GetMapping("/airdata/day/recent")
    public List<DayDataDto> recentDayData(@RequestParam(name = "days", defaultValue = "30") int days) {
        return service.getRecentDayData(Math.max(1, Math.min(days, 365)));
    }

    /** 南山区气象站 + 最新小时风向/风速（风场叠加专用）。 */
    @GetMapping("/weather/stations")
    public List<WeatherStationDto> weatherStations() {
        return weatherStationRepository.findLatestWeatherStations();
    }

    /** 南山区气象站 + 最近 N 小时风向/风速（风场随时间变动用，含 DDATETIME）。 */
    @GetMapping("/weather/stations/recent")
    public List<WeatherStationDto> recentWeatherStations(@RequestParam(name = "hours", defaultValue = "24") int hours) {
        return weatherStationRepository.findRecentWeatherStations(Math.max(1, Math.min(hours, 168)));
    }

    /** 南山区气象站 + 指定日期 1~24 点风向/风速（按日期生成风场用）。date=YYYY-MM-DD */
    @GetMapping("/weather/stations/bydate")
    public List<WeatherStationDto> weatherStationsByDate(
            @RequestParam(name = "date") @DateTimeFormat(pattern = "yyyy-MM-dd") java.time.LocalDate date) {
        return weatherStationRepository.findWeatherStationsByDate(date);
    }

    // ===== 缓存预热 =====

    /**
     * 手动预热内存缓存：最新缓存（站点/最新小时/最近24h/最新日/最近30天）+ 最近 N 天 byDate。
     * 后台异步执行，立即返回。调度任务已自动维持最新缓存，此接口主要用于按需预热历史日期。
     * ?days=7（上限 60）。GET /api/cache/status 查看进度。
     */
    @GetMapping("/cache/warm")
    public Map<String, Object> warmCache(@RequestParam(name = "days", defaultValue = "7") int days) {
        return cacheWarmService.warm(Math.max(1, Math.min(days, 60)));
    }

    /** 预热状态：是否运行中、进度、上次预热时间、当前缓存最大时间、上次结果。 */
    @GetMapping("/cache/status")
    public Map<String, Object> cacheStatus() {
        return cacheWarmService.status();
    }

    /**
     * 预计算文件已覆盖的日期清单（扫描 air-hour-YYYY-MM-DD.json）。
     * 前端日期选择器据此展示"缓存覆盖 min~max（共N天）"并约束可选下限。
     */
    @GetMapping("/cache/dates")
    public Map<String, Object> cacheDates() {
        return cacheWarmService.listPrecomputeDates();
    }

    // ===== AQI 等级断点表 =====

    /**
     * AQI 分级断点（国标 GB 3095-2012 静态表，1h 缓存）。
     * 前端启动时拉取，据此重建浓度限值/断点结构、等级名与健康提示（替换硬编码）。
     */
    @GetMapping("/aqi/levels")
    public List<AqiLevelDto> aqiLevels() {
        return service.getAqiLevels();
    }
}
