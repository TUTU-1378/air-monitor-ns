package com.example.air.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class DayDataDto extends AirDataDto {

    @JsonProperty("POINTTYPE")
    private String pointType;

    public String getPointType() { return pointType; }
    public void setPointType(String pointType) { this.pointType = pointType; }
}
