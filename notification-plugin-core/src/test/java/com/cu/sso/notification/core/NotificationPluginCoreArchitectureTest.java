package com.cu.sso.notification.core;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 通知契约模块必须保持独立：不得引用主模块的领域实体、仓储、服务或异常类型。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AnalyzeClasses(packages = "com.cu.sso.notification.core")
class NotificationPluginCoreArchitectureTest {

    @ArchTest
    static final ArchRule coreMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.notification.core..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server..");
}
