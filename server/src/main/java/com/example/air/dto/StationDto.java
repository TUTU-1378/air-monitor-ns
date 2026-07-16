package com.example.air.dto;

public class StationDto {
    private String pointCode;
    private String pointName;
    private String regionCode;
    private String regionName;
    private String pointType;
    private Double longitude;
    private Double latitude;
    private String regionType;
    private String oldName;
    private String pointType1;
    private String isEnable;

    public String getPointCode() { return pointCode; }
    public void setPointCode(String pointCode) { this.pointCode = pointCode; }

    public String getPointName() { return pointName; }
    public void setPointName(String pointName) { this.pointName = pointName; }

    public String getRegionCode() { return regionCode; }
    public void setRegionCode(String regionCode) { this.regionCode = regionCode; }

    public String getRegionName() { return regionName; }
    public void setRegionName(String regionName) { this.regionName = regionName; }

    public String getPointType() { return pointType; }
    public void setPointType(String pointType) { this.pointType = pointType; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public String getRegionType() { return regionType; }
    public void setRegionType(String regionType) { this.regionType = regionType; }

    public String getOldName() { return oldName; }
    public void setOldName(String oldName) { this.oldName = oldName; }

    public String getPointType1() { return pointType1; }
    public void setPointType1(String pointType1) { this.pointType1 = pointType1; }

    public String getIsEnable() { return isEnable; }
    public void setIsEnable(String isEnable) { this.isEnable = isEnable; }
}
