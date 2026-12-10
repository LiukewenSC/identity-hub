package com.cu.sso.plugin.notification.bridge;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 统一桥接必须保持边界：不得依赖 sso-server、通知插件实现或宿主类型。
 *
 * @author kewen
 * @since 2026-12-10
 */
@AnalyzeClasses(packages = "com.cu.sso.plugin.notification.bridge")
class AuthenticationNotificationBridgeArchitectureTest {

    @ArchTest
    static final ArchRule bridgeMustNotDependOnHostOrNotificationImplementation =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.plugin.notification.bridge..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server..",
                            "com.cu.sso.notification.email..",
                            "com.cu.sso.notification.sms..");
}
