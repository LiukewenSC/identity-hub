package com.cu.identityhub.kernel.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束内核与宿主域 impl 的边界：内核主代码只能依赖各域 api，
 * 不得穿透到任何域 impl 的内部持久化类型（插件装配例外由依赖图审计单独列明）。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = "com.cu.identityhub.kernel",
        importOptions = ImportOption.DoNotIncludeTests.class)
class KernelModuleBoundaryTest {

    /** 内核主代码不得依赖任何宿主域 impl 的内部包。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnDomainInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.application.internal..",
                            "com.cu.identityhub.host.authentication.internal..",
                            "com.cu.identityhub.host.notification.internal..",
                            "com.cu.identityhub.host.userdirectory.internal..",
                            "com.cu.identityhub.host.permission.internal..")
                    .allowEmptyShould(true);
}
