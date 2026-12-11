package com.cu.identityhub.host.permission;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束 permission-system 的持久化边界和模块依赖方向。
 *
 * @author kewen
 * @since 2026-12-10
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.permission", importOptions = ImportOption.DoNotIncludeTests.class)
class PermissionSystemArchitectureTest {

    /** Entity/Mapper 只能被 internal.repository 访问。 */
    @ArchTest
    static final ArchRule entitiesAndMappersStayInRepository =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.permission.internal.repository..",
                            "com.cu.identityhub.host.permission.internal.mapper..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.permission.internal.entity..",
                            "com.cu.identityhub.host.permission.internal.mapper..")
                    .allowEmptyShould(true);

    /** 授权模块不得反向依赖宿主。 */
    @ArchTest
    static final ArchRule mustNotDependOnHost =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.permission..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.kernel..")
                    .allowEmptyShould(true);
}
