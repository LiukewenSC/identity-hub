package com.cu.identityhub.plugin.notification.runtime;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 通知运行时核心必须保持中立：不得依赖 identity-hub-sso-impl、认证插件或通知插件实现。
 *
 * @author kewen
 * @since 2026-12-10
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin.notification.runtime")
class NotificationRuntimeArchitectureTest {

    @ArchTest
    static final ArchRule runtimeMustStayHostAndPluginNeutral =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.notification.runtime..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.plugin.authentication..",
                            "com.cu.identityhub.plugin.notification.email..",
                            "com.cu.identityhub.plugin.notification.sms..");
}
