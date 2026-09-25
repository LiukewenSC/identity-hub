package com.example.logindemo.service;

import com.example.logindemo.model.AuthInfoDto;

import java.util.List;

public class ListAuthResult {

    private final int appSecurityLevel;
    private final List<AuthInfoDto> items;

    public ListAuthResult(int appSecurityLevel, List<AuthInfoDto> items) {
        this.appSecurityLevel = appSecurityLevel;
        this.items = items;
    }

    public int getAppSecurityLevel() {
        return appSecurityLevel;
    }

    public List<AuthInfoDto> getItems() {
        return items;
    }
}
