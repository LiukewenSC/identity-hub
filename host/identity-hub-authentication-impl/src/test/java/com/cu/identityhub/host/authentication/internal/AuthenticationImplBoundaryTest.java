package com.cu.identityhub.host.authentication.internal;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束 authentication impl 的跨域边界：只能经 api 使用其他宿主域，不得穿透其 internal。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.authentication",
        importOptions = ImportOption.DoNotIncludeTests.class)
class AuthenticationImplBoundaryTest {

    /** authentication 主代码不得依赖其他域 impl 的内部包。 */
    @ArchTest
    static final ArchRule authenticationMustNotDependOnOtherDomainInternal =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.identityhub.host.authentication.internal..",
                            "com.cu.identityhub.host.authentication..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.application.internal..",
                            "com.cu.identityhub.host.notification.internal..",
                            "com.cu.identityhub.host.userdirectory.internal..",
                            "com.cu.identityhub.host.permission.internal..")
                    .allowEmptyShould(true);
}
