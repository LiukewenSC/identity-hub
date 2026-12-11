package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.login.api.dto.AuthInfoResp;

import java.util.List;

/**
 * 第一步认证源列表结果：应用整体安全等级与可用认证源。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class ListAuthResult {

    /** 应用整体安全等级；当前固定为 5。 */
    private final int appSecurityLevel;

    /** 可用的认证源列表，按 display_order 升序。 */
    private final List<AuthInfoResp> items;

    public ListAuthResult(int appSecurityLevel, List<AuthInfoResp> items) {
        this.appSecurityLevel = appSecurityLevel;
        this.items = items;
    }

    public int getAppSecurityLevel() {
        return appSecurityLevel;
    }

    public List<AuthInfoResp> getItems() {
        return items;
    }
}
