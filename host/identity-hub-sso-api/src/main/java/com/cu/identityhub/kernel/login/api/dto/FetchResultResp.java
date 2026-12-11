package com.cu.identityhub.kernel.login.api.dto;

import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;

/**
 * 获取登录最终结果的响应，携带跨站跳转指令。
 *
 * @param crossSiteRedirectDirective 登录完成后目标跨站跳转指令，当前由 handleCsrdRedirect 消费
 * @author kewen
 * @since 2026-09-25
 */
public record FetchResultResp(CrossSiteRedirectDirective crossSiteRedirectDirective) {
}
