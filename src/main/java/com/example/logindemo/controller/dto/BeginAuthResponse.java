package com.example.logindemo.controller.dto;

public class BeginAuthResponse {

    private String locationURL;
    private String traceId;

    public BeginAuthResponse() {
    }

    public BeginAuthResponse(String locationURL, String traceId) {
        this.locationURL = locationURL;
        this.traceId = traceId;
    }

    public String getLocationURL() {
        return locationURL;
    }

    public void setLocationURL(String locationURL) {
        this.locationURL = locationURL;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
