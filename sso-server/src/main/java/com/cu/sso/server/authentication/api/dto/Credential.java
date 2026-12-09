package com.cu.sso.server.authentication.api.dto;

import java.util.Map;

/**
 * 统一认证端点的渠道无关凭据：{@code type} 标识凭据类型，
 * {@code values} 保存该类型的字段，由插件自行解释和校验。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class Credential {

    /** 凭据类型，例如 password、verification_code。 */
    private String type;

    /** 凭据字段，由插件解释。 */
    private Map<String, String> values;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Map<String, String> getValues() {
        return values;
    }

    public void setValues(Map<String, String> values) {
        this.values = values;
    }
}
