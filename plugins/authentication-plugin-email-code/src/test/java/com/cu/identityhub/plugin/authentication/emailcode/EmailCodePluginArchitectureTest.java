package com.cu.identityhub.plugin.authentication.emailcode;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 邮箱插件必须保持独立：不得引用主模块的领域实体、服务或异常类型。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin.authentication.emailcode")
class EmailCodePluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin.authentication.emailcode..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.kernel..");
}
