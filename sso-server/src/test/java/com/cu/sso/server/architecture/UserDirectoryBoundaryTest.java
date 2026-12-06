package com.cu.sso.server.architecture;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束跨模块边界：user-directory 之外不得引用其 internal 实现包。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AnalyzeClasses(packages = "com.cu.sso")
class UserDirectoryBoundaryTest {

    @ArchTest
    static final ArchRule externalModulesMustNotDependOnUserDirectoryInternal =
            noClasses()
                    .that().resideOutsideOfPackage("com.cu.sso.user.directory..")
                    .and().haveNameNotMatching(".*Test")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.user.directory.internal..");
}
