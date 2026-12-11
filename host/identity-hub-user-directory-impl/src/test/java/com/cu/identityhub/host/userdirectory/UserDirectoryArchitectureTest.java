package com.cu.identityhub.host.userdirectory;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束 user-directory 的包边界：公共 API 不依赖内部实现，也不依赖认证契约。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.userdirectory", importOptions = ImportOption.DoNotIncludeTests.class)
class UserDirectoryArchitectureTest {

    @ArchTest
    static final ArchRule publicApiMustNotDependOnInternal =
            noClasses()
                    .that().resideOutsideOfPackage("com.cu.identityhub.host.userdirectory.internal..")
                    .and().haveNameNotMatching(".*Test")
                    .and().doNotHaveSimpleName("UserDirectoryAutoConfiguration")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.userdirectory.internal..");

    @ArchTest
    static final ArchRule userDirectoryMustNotDependOnAuthenticationModules =
            noClasses()
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("com.cu.identityhub.kernel..", "com.cu.identityhub.plugin.authentication..");

    @ArchTest
    static final ArchRule mybatisEntitiesMustStayInPersistenceLayer =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.userdirectory.internal.repository..",
                            "com.cu.identityhub.host.userdirectory.internal.mapper..",
                            "com.cu.identityhub.host.userdirectory.internal.entity..")
                    .and().haveNameNotMatching(".*(Test|TestSupport)")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.userdirectory.internal.entity..");

    @ArchTest
    static final ArchRule mybatisMappersMustStayInPersistenceLayer =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.userdirectory.internal.repository..",
                            "com.cu.identityhub.host.userdirectory.internal.mapper..")
                    .and().haveNameNotMatching(".*(Test|TestSupport)")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.userdirectory.internal.mapper..");
}
