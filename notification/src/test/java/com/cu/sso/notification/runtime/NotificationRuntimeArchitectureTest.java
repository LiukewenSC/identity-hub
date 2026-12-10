package com.cu.sso.notification.runtime;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 通知运行时核心必须保持中立：不得依赖 sso-server、认证插件或通知插件实现。
 *
 * @author kewen
 * @since 2026-12-10
 */
@AnalyzeClasses(packages = "com.cu.sso.notification.runtime")
class NotificationRuntimeArchitectureTest {

    @ArchTest
    static final ArchRule runtimeMustStayHostAndPluginNeutral =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.notification.runtime..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server..",
                            "com.cu.sso.plugin..",
                            "com.cu.sso.notification.email..",
                            "com.cu.sso.notification.sms..");
}
