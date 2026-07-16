package com.example.air.service;

import com.example.air.dto.AqiLevelDto;
import com.example.air.dto.DayDataDto;
import com.example.air.dto.HourDataDto;
import com.example.air.dto.StationDto;
import com.example.air.repository.AirDataRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AirDataService {

    private final AirDataRepository repository;

    public AirDataService(AirDataRepository repository) {
        this.repository = repository;
    }

    public List<StationDto> getStations() {
        return repository.findAllStations();
    }

    public List<HourDataDto> getHourData(LocalDateTime monitorTime) {
        if (monitorTime == null) {
            return repository.findLatestHourData();
        }
        return repository.findHourDataByTime(monitorTime);
    }

    public List<DayDataDto> getDayData(LocalDateTime monitorTime) {
        if (monitorTime == null) {
            return repository.findLatestDayData();
        }
        return repository.findDayDataByTime(monitorTime);
    }

    public List<HourDataDto> getRecentHourData(int hours) {
        return repository.findRecentHourData(hours);
    }

    /** 按日期查 24 小时数据（前端切换任意日期用）。 */
    public List<HourDataDto> getHourDataByDate(java.time.LocalDate date) {
        return repository.findHourDataByDate(date);
    }

    /** 按监测网络分类查询站点（7类）。 */
    public java.util.List<java.util.Map<String, Object>> getStationsGroupedByNetwork() {
        return repository.findStationsGroupedByNetwork();
    }

    public List<DayDataDto> getRecentDayData(int days) {
        return repository.findRecentDayData(days);
    }

    /** AQI 分级断点 + 健康提示表（排除 NO/NOX，1h 缓存）。供前端重建浓度限值结构。 */
    public List<AqiLevelDto> getAqiLevels() {
        return repository.findAqiLevels();
    }
}
