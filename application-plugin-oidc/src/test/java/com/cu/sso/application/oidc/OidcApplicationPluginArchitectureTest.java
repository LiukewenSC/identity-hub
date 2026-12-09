package com.cu.sso.application.oidc;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * OIDC 应用插件必须保持独立：只依赖应用插件契约与核心缓存 SPI，
 * 不得引用宿主类型、JDBC 或数据库访问实现；签名密钥通过宿主状态存储持久化。
 *
 * @author kewen
 * @since 2026-12-08
 */
@AnalyzeClasses(packages = "com.cu.sso.application.oidc")
class OidcApplicationPluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.application.oidc..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server..");

    @ArchTest
    static final ArchRule pluginMustNotDependOnJdbc =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.application.oidc..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("java.sql..", "javax.sql..", "org.springframework.jdbc..");
}
