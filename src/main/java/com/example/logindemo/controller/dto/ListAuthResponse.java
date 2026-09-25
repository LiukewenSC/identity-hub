package com.example.logindemo.controller.dto;

import com.example.logindemo.model.AuthInfoDto;

import java.util.List;

public class ListAuthResponse {

    private int appSecurityLevel;
    private List<AuthInfoDto> items;

    public ListAuthResponse() {
    }

    public ListAuthResponse(int appSecurityLevel, List<AuthInfoDto> items) {
        this.appSecurityLevel = appSecurityLevel;
        this.items = items;
    }

    public int getAppSecurityLevel() {
        return appSecurityLevel;
    }

    public void setAppSecurityLevel(int appSecurityLevel) {
        this.appSecurityLevel = appSecurityLevel;
    }

    public List<AuthInfoDto> getItems() {
        return items;
    }

    public void setItems(List<AuthInfoDto> items) {
        this.items = items;
    }
}
