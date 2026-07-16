package com.example.air.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public class AirDataDto {

    @JsonProperty("MONITORTIME")
    private LocalDateTime monitorTime;

    @JsonProperty("REGIONCODE")
    private String regionCode;

    @JsonProperty("REGIONNAME")
    private String regionName;

    @JsonProperty("POINTCODE")
    private String pointCode;

    @JsonProperty("POINTNAME")
    private String pointName;

    @JsonProperty("AQI")
    private Double aqi;

    @JsonProperty("SO2")
    private Double so2;

    @JsonProperty("SO2_IAQI")
    private Double so2_IAQI;

    @JsonProperty("NO2")
    private Double no2;

    @JsonProperty("NO2_IAQI")
    private Double no2_IAQI;

    @JsonProperty("PM10")
    private Double pm10;

    @JsonProperty("PM10_IAQI")
    private Double pm10_IAQI;

    @JsonProperty("CO")
    private Double co;

    @JsonProperty("CO_IAQI")
    private Double co_IAQI;

    @JsonProperty("O3_8")
    private Double o3_8;

    @JsonProperty("O3_8_IAQI")
    private Double o3_8_IAQI;

    @JsonProperty("O3")
    private Double o3;

    @JsonProperty("O3_IAQI")
    private Double o3_IAQI;

    @JsonProperty("PM25")
    private Double pm25;

    @JsonProperty("PM25_IAQI")
    private Double pm25_IAQI;

    @JsonProperty("PRIMPOLLUTE")
    private String primpollute;

    @JsonProperty("AQILEVEL")
    private String aqilevel;

    @JsonProperty("AQILEVELINDEX")
    private String aqilevelIndex;

    @JsonProperty("AQILEVELSTATE")
    private String aqilevelState;

    @JsonProperty("UPDATETIME")
    private LocalDateTime updateTime;

    @JsonProperty("LONGITUDE")
    private Double longitude;

    @JsonProperty("LATITUDE")
    private Double latitude;

    @JsonProperty("NO")
    private Double no;

    @JsonProperty("NOX")
    private Double nox;

    @JsonProperty("NO_IAQI")
    private Double no_IAQI;

    @JsonProperty("NOX_IAQI")
    private Double nox_IAQI;

    // ---- getters / setters ----

    public LocalDateTime getMonitorTime() { return monitorTime; }
    public void setMonitorTime(LocalDateTime monitorTime) { this.monitorTime = monitorTime; }

    public String getRegionCode() { return regionCode; }
    public void setRegionCode(String regionCode) { this.regionCode = regionCode; }

    public String getRegionName() { return regionName; }
    public void setRegionName(String regionName) { this.regionName = regionName; }

    public String getPointCode() { return pointCode; }
    public void setPointCode(String pointCode) { this.pointCode = pointCode; }

    public String getPointName() { return pointName; }
    public void setPointName(String pointName) { this.pointName = pointName; }

    public Double getAqi() { return aqi; }
    public void setAqi(Double aqi) { this.aqi = aqi; }

    public Double getSo2() { return so2; }
    public void setSo2(Double so2) { this.so2 = so2; }

    public Double getSo2_IAQI() { return so2_IAQI; }
    public void setSo2_IAQI(Double so2_IAQI) { this.so2_IAQI = so2_IAQI; }

    public Double getNo2() { return no2; }
    public void setNo2(Double no2) { this.no2 = no2; }

    public Double getNo2_IAQI() { return no2_IAQI; }
    public void setNo2_IAQI(Double no2_IAQI) { this.no2_IAQI = no2_IAQI; }

    public Double getPm10() { return pm10; }
    public void setPm10(Double pm10) { this.pm10 = pm10; }

    public Double getPm10_IAQI() { return pm10_IAQI; }
    public void setPm10_IAQI(Double pm10_IAQI) { this.pm10_IAQI = pm10_IAQI; }

    public Double getCo() { return co; }
    public void setCo(Double co) { this.co = co; }

    public Double getCo_IAQI() { return co_IAQI; }
    public void setCo_IAQI(Double co_IAQI) { this.co_IAQI = co_IAQI; }

    public Double getO3_8() { return o3_8; }
    public void setO3_8(Double o3_8) { this.o3_8 = o3_8; }

    public Double getO3_8_IAQI() { return o3_8_IAQI; }
    public void setO3_8_IAQI(Double o3_8_IAQI) { this.o3_8_IAQI = o3_8_IAQI; }

    public Double getO3() { return o3; }
    public void setO3(Double o3) { this.o3 = o3; }

    public Double getO3_IAQI() { return o3_IAQI; }
    public void setO3_IAQI(Double o3_IAQI) { this.o3_IAQI = o3_IAQI; }

    public Double getPm25() { return pm25; }
    public void setPm25(Double pm25) { this.pm25 = pm25; }

    public Double getPm25_IAQI() { return pm25_IAQI; }
    public void setPm25_IAQI(Double pm25_IAQI) { this.pm25_IAQI = pm25_IAQI; }

    public String getPrimpollute() { return primpollute; }
    public void setPrimpollute(String primpollute) { this.primpollute = primpollute; }

    public String getAqilevel() { return aqilevel; }
    public void setAqilevel(String aqilevel) { this.aqilevel = aqilevel; }

    public String getAqilevelIndex() { return aqilevelIndex; }
    public void setAqilevelIndex(String aqilevelIndex) { this.aqilevelIndex = aqilevelIndex; }

    public String getAqilevelState() { return aqilevelState; }
    public void setAqilevelState(String aqilevelState) { this.aqilevelState = aqilevelState; }

    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getNo() { return no; }
    public void setNo(Double no) { this.no = no; }

    public Double getNox() { return nox; }
    public void setNox(Double nox) { this.nox = nox; }

    public Double getNo_IAQI() { return no_IAQI; }
    public void setNo_IAQI(Double no_IAQI) { this.no_IAQI = no_IAQI; }

    public Double getNox_IAQI() { return nox_IAQI; }
    public void setNox_IAQI(Double nox_IAQI) { this.nox_IAQI = nox_IAQI; }
}
