package com.example.logindemo.controller.dto;

import com.example.logindemo.model.CrossSiteRedirectDirective;

/**
 * 获取登录结果的响应：携带跨站跳转指令。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class FetchResultResponse {

    /** 登录完成后的跨站跳转指令，由前端 handleCsrdRedirect 消费。 */
    private CrossSiteRedirectDirective crossSiteRedirectDirective;

    public FetchResultResponse() {
    }

    public CrossSiteRedirectDirective getCrossSiteRedirectDirective() {
        return crossSiteRedirectDirective;
    }

    public void setCrossSiteRedirectDirective(CrossSiteRedirectDirective crossSiteRedirectDirective) {
        this.crossSiteRedirectDirective = crossSiteRedirectDirective;
    }
}
