package com.cu.sso.notification.serverchan;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * ServerChan 通知插件必须保持独立：不得引用宿主模块或其他插件族的类型。
 *
 * @author kewen
 * @since 2026-12-09
 */
@AnalyzeClasses(packages = "com.cu.sso.notification.serverchan")
class ServerChanNotificationPluginArchitectureTest {

    /** 插件不得依赖宿主模块。 */
    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.notification.serverchan..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server..");

    /** 插件不得依赖其他插件族。 */
    @ArchTest
    static final ArchRule pluginMustNotDependOnOtherPluginFamilies =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.notification.serverchan..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("com.cu.sso.plugin..", "com.cu.sso.application..",
                            "com.cu.sso.authentication..");
}
