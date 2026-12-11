package com.cu.identityhub.plugin.notification.core;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 通知契约模块必须保持独立：不得引用主模块的领域实体、仓储、服务或异常类型。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin.notification.core")
class NotificationPluginCoreArchitectureTest {

    @ArchTest
    static final ArchRule coreMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.notification.core..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.kernel..");

    /** 宿主分层后缀不得出现在 SPI 类型名中（命中即失败：该包不存在，合法 SPI 类型不会落入）。 */
    @ArchTest
    static final ArchRule spiTypesMustNotUseHostSuffixes =
            classes()
                    .that().haveNameMatching(".*(Req|Resp|Bo|Entity)$")
                    .should().resideInAPackage("com.cu.identityhub.plugin.notification.core.__spi_suffix_ban__")
                    .allowEmptyShould(true);
}
