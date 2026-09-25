package com.example.logindemo.service;

public class BeginAuthResult {

    private final String locationURL;
    private final String traceId;

    public BeginAuthResult(String locationURL, String traceId) {
        this.locationURL = locationURL;
        this.traceId = traceId;
    }

    public String getLocationURL() {
        return locationURL;
    }

    public String getTraceId() {
        return traceId;
    }
}
