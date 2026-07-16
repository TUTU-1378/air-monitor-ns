package com.example.air.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AQI 分级断点（国标 GB 3095-2012 静态表）的一行。
 *
 * 每个污染物(POLLUTE)的浓度区间[MIN,MAX]映射到 IAQI 区间[AQIMIN,AQIMAX]和等级序号
 * INDEXNUM(1~6)；LEVELCHINESE 为等级名(优/良/轻度污染...)，HEALTH/MEASURE 为该等级
 * 健康影响与防护建议。前端启动时拉取此表，重建浓度限值/断点结构（替换硬编码）。
 */
public class AqiLevelDto {

    @JsonProperty("POLLUTE")
    private String pollute;

    @JsonProperty("MIN")
    private Double min;

    @JsonProperty("MAX")
    private Double max;

    @JsonProperty("INDEXNUM")
    private Integer indexnum;

    @JsonProperty("AQIMIN")
    private Double aqimin;

    @JsonProperty("AQIMAX")
    private Double aqimax;

    @JsonProperty("LEVELTAG")
    private String leveltag;

    @JsonProperty("HEALTH")
    private String health;

    @JsonProperty("MEASURE")
    private String measure;

    @JsonProperty("LEVELCHINESE")
    private String levelchinese;

    public String getPollute() { return pollute; }
    public void setPollute(String pollute) { this.pollute = pollute; }

    public Double getMin() { return min; }
    public void setMin(Double min) { this.min = min; }

    public Double getMax() { return max; }
    public void setMax(Double max) { this.max = max; }

    public Integer getIndexnum() { return indexnum; }
    public void setIndexnum(Integer indexnum) { this.indexnum = indexnum; }

    public Double getAqimin() { return aqimin; }
    public void setAqimin(Double aqimin) { this.aqimin = aqimin; }

    public Double getAqimax() { return aqimax; }
    public void setAqimax(Double aqimax) { this.aqimax = aqimax; }

    public String getLeveltag() { return leveltag; }
    public void setLeveltag(String leveltag) { this.leveltag = leveltag; }

    public String getHealth() { return health; }
    public void setHealth(String health) { this.health = health; }

    public String getMeasure() { return measure; }
    public void setMeasure(String measure) { this.measure = measure; }

    public String getLevelchinese() { return levelchinese; }
    public void setLevelchinese(String levelchinese) { this.levelchinese = levelchinese; }
}
