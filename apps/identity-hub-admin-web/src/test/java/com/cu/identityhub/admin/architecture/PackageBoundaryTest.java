package com.cu.identityhub.admin.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束管理端与内核的模块边界：管理端主代码只能依赖各域 api 与内核 api，
 * 不得穿透到任何域 impl 的 internal 持久化类型；内核不得反向依赖应用端。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = {"com.cu.identityhub.admin", "com.cu.identityhub.kernel"},
        importOptions = ImportOption.DoNotIncludeTests.class)
class PackageBoundaryTest {

    /** 管理端主代码不得依赖任何宿主域或平台能力 impl 的内部包。 */
    @ArchTest
    static final ArchRule adminMustNotDependOnDomainInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.admin..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.cache.internal..",
                            "com.cu.identityhub.mq.internal..",
                            "com.cu.identityhub.crypto.internal..",
                            "com.cu.identityhub.file.internal..",
                            "com.cu.identityhub.host..internal..",
                            "com.cu.identityhub.host..repository..",
                            "com.cu.identityhub.host..entity..",
                            "com.cu.identityhub.host..mapper..")
                    .allowEmptyShould(true);

    /** 内核主代码不得反向依赖应用端（admin/portal）。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnWebApps =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..")
                    .allowEmptyShould(true);

    /** 权限管理端不得穿透到权限域 impl 内部实现。 */
    @ArchTest
    static final ArchRule permissionAdminMustNotDependOnInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.admin.permission..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.permission.internal..")
                    .allowEmptyShould(true);
}
