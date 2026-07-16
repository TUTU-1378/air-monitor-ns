package com.example.air.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 南山区气象站观测数据（来自 T_BAS_STATION 站点 + T_ENV_AUTOMONI_WEATHER_HOUR 最新小时气象）。
 * 用于风场叠加：WD10DF=10分钟平均风向(度,风的来向), WD10DD=10分钟平均风速。
 */
public class WeatherStationDto {

    @JsonProperty("OBTID")
    private String obtId;

    @JsonProperty("OBTNAME")
    private String obtName;

    @JsonProperty("LON")
    private Double lon;

    @JsonProperty("LAT")
    private Double lat;

    @JsonProperty("REGIONNAME")
    private String regionName;

    @JsonProperty("TYPE")
    private String type;

    @JsonProperty("DDATETIME")
    private String ddatetime;

    /** 10分钟平均风向（度，风的来向；0=北, 90=东）。 */
    @JsonProperty("WD10DF")
    private Double wd10df;

    /** 10分钟平均风速（m/s）。 */
    @JsonProperty("WD10DD")
    private Double wd10dd;

    public String getObtId() { return obtId; }
    public void setObtId(String obtId) { this.obtId = obtId; }

    public String getObtName() { return obtName; }
    public void setObtName(String obtName) { this.obtName = obtName; }

    public Double getLon() { return lon; }
    public void setLon(Double lon) { this.lon = lon; }

    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }

    public String getRegionName() { return regionName; }
    public void setRegionName(String regionName) { this.regionName = regionName; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getDdatetime() { return ddatetime; }
    public void setDdatetime(String ddatetime) { this.ddatetime = ddatetime; }

    public Double getWd10df() { return wd10df; }
    public void setWd10df(Double wd10df) { this.wd10df = wd10df; }

    public Double getWd10dd() { return wd10dd; }
    public void setWd10dd(Double wd10dd) { this.wd10dd = wd10dd; }
}
