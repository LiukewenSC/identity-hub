package com.cu.sso.plugin.saml;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * SAML 认证插件必须保持独立：只依赖插件契约与核心缓存 SPI，
 * 不得引用宿主类型或缓存实现。
 *
 * @author kewen
 * @since 2026-12-08
 */
@AnalyzeClasses(packages = "com.cu.sso.plugin.saml")
class SamlPluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.plugin.saml..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server..");
}
