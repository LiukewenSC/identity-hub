package com.cu.identityhub.plugin.application.oauth2;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * OAuth2 应用插件必须保持独立：只依赖应用插件契约与核心缓存 SPI，
 * 不得引用宿主类型或缓存实现。
 *
 * @author kewen
 * @since 2026-12-08
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin.application.oauth2")
class OAuth2ApplicationPluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.application.oauth2..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.kernel..");
}
