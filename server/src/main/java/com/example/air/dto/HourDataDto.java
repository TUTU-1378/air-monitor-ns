package com.example.air.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class HourDataDto extends AirDataDto {

    @JsonProperty("STATUS")
    private String status;

    @JsonProperty("FS")
    private Double fs;

    @JsonProperty("FX")
    private Double fx;

    @JsonProperty("QW")
    private Double qw;

    @JsonProperty("SD")
    private Double sd;

    @JsonProperty("QY")
    private Double qy;

    @JsonProperty("YL")
    private Double yl;

    @JsonProperty("PM1")
    private Double pm1;

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Double getFs() { return fs; }
    public void setFs(Double fs) { this.fs = fs; }

    public Double getFx() { return fx; }
    public void setFx(Double fx) { this.fx = fx; }

    public Double getQw() { return qw; }
    public void setQw(Double qw) { this.qw = qw; }

    public Double getSd() { return sd; }
    public void setSd(Double sd) { this.sd = sd; }

    public Double getQy() { return qy; }
    public void setQy(Double qy) { this.qy = qy; }

    public Double getYl() { return yl; }
    public void setYl(Double yl) { this.yl = yl; }

    public Double getPm1() { return pm1; }
    public void setPm1(Double pm1) { this.pm1 = pm1; }
}
