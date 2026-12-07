package com.cu.sso.notification.sms;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 短信通知插件必须保持独立：不得引用宿主模块或其他插件族的类型。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AnalyzeClasses(packages = "com.cu.sso.notification.sms")
class SmsNotificationPluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.notification.sms..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server..");

    @ArchTest
    static final ArchRule pluginMustNotDependOnOtherPluginFamilies =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.notification.sms..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("com.cu.sso.plugin..", "com.cu.sso.application..");
}
