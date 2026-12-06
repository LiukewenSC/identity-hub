package com.cu.sso.server.config;

import com.cu.sso.plugin.core.model.AuthResult;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 契约类型的对外序列化裁剪：AuthResult 既是插件返回体也是 validate_password 的响应体，
 * 但其中的宿主内部字段不应出现在对外 JSON 里，以保持既有接口结构不变。
 * 契约模块本身不依赖 Jackson，因此裁剪放在宿主侧。
 *
 * @author kewen
 * @since 2026-12-06
 */
@Configuration
public class PluginContractSerializationConfig {

    /** 屏蔽插件契约字段，对外结构维持重构前的字段集合。 */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer hidePluginContractInternals() {
        return builder -> builder.mixIn(AuthResult.class, AuthResultMixin.class);
    }

    /** AuthResult 的序列化视图混入。 */
    abstract static class AuthResultMixin {

        @JsonIgnore
        abstract String getPluginErrorCode();

        @JsonIgnore
        abstract String getExternalSubject();
    }
}
