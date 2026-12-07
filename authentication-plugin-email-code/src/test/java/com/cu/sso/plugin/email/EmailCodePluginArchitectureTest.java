package com.cu.sso.plugin.email;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 邮箱插件必须保持独立：不得引用主模块的领域实体、仓储、服务或异常类型。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AnalyzeClasses(packages = "com.cu.sso.plugin.email")
class EmailCodePluginArchitectureTest {

    @ArchTest
    static final ArchRule pluginMustNotDependOnServerModule =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.plugin.email..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server..");
}
