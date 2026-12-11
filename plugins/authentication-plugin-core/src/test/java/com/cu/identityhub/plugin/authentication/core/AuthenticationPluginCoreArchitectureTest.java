package com.cu.identityhub.plugin.authentication.core;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 认证插件契约模块必须保持独立与词汇纯净：不得引用宿主模块类型，
 * 类型命名不得使用宿主分层后缀（Req/Resp/Bo/Entity），保持语义词汇族。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin.authentication.core")
class AuthenticationPluginCoreArchitectureTest {

    @ArchTest
    static final ArchRule coreMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.authentication.core..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.kernel..");

    /** 宿主分层后缀不得出现在 SPI 类型名中（命中即失败：该包不存在，合法 SPI 类型不会落入）。 */
    @ArchTest
    static final ArchRule spiTypesMustNotUseHostSuffixes =
            classes()
                    .that().haveNameMatching(".*(Req|Resp|Bo|Entity)$")
                    .should().resideInAPackage("com.cu.identityhub.plugin.authentication.core.__spi_suffix_ban__")
                    .allowEmptyShould(true);
}
