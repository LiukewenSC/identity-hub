package com.cu.identityhub.plugin.application.oidc;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * OIDC 应用插件必须保持独立：只依赖应用插件契约与核心缓存 SPI，
 * 不得引用宿主类型、JDBC 或数据库访问实现；签名密钥通过宿主状态存储持久化。
 *
 * <p>插件间依赖边：仅允许 {@code application-plugin-oidc → application-plugin-oauth2}
 * （OIDC 共享 OAuth2 的授权码/token/userinfo 协议逻辑，见本模块 pom 注释）；
 * 通往其他插件（SAML 应用插件、认证插件、通知插件）的边禁止，反向边见
 * OAuth2ApplicationPluginArchitectureTest。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin.application.oidc")
class OidcApplicationPluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.application.oidc..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.kernel..");

    @ArchTest
    static final ArchRule pluginMustNotDependOnJdbc =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.application.oidc..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("java.sql..", "javax.sql..", "org.springframework.jdbc..");

    /**
     * 插件间唯一允许的边是 oidc → oauth2（共享 OAuth2 协议逻辑）；指向 SAML 应用插件处、
     * 认证插件与通知插件的边一律禁止，防插件族横向耦合扩散。
     */
    @ArchTest
    static final ArchRule pluginMustNotDependOnOtherPlugins =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.application.oidc..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.plugin.application.saml..",
                            "com.cu.identityhub.plugin.authentication..",
                            "com.cu.identityhub.plugin.notification..")
                    .allowEmptyShould(true);
}
