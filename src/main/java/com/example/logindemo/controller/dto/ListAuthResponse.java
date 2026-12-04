package com.example.logindemo.controller.dto;

import com.example.logindemo.model.AuthInfoDto;

import java.util.List;

/**
 * 第一步认证源列表响应。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class ListAuthResponse {

    /** 应用整体安全等级；当前固定为 5。 */
    private int appSecurityLevel;

    /** 可用认证源列表，按 display_order 升序。 */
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
