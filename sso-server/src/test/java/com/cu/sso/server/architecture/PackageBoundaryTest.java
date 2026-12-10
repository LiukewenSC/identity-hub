package com.cu.sso.server.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束功能优先分包后的依赖方向：业务功能不得反向依赖 admin，
 * 基础设施不得依赖业务功能，api/domain 不得穿透到持久化实现或外层服务。
 *
 * <p>规则在目标包尚未建立时按空集合通过，随着各功能迁移逐步生效。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
@AnalyzeClasses(packages = "com.cu.sso.server", importOptions = ImportOption.DoNotIncludeTests.class)
class PackageBoundaryTest {

    /** MyBatis 实体位于各功能功能级 entity 包，Mapper 位于 repository.mybatis.mapper 包。 */
    @ArchTest
    static final ArchRule mybatisTypesMustStayInFeatureRepository =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.sso.server..repository..",
                            "com.cu.sso.server..entity..")
                    .and().haveNameNotMatching(".*(Test|TestSupport)")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server..entity..",
                            "com.cu.sso.server..repository.mybatis.mapper..")
                    .allowEmptyShould(true);

    /** 各功能 api 包不得直接依赖 MyBatis 实体或 Mapper。 */
    @ArchTest
    static final ArchRule apiMustNotDependOnMyBatis =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.sso.server.login.api..",
                            "com.cu.sso.server.authentication.api..",
                            "com.cu.sso.server.application.api..",
                            "com.cu.sso.server.notification.api..")
                    .and().haveNameNotMatching(".*(Test|TestSupport)")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server..entity..",
                            "com.cu.sso.server..repository.mybatis.mapper..")
                    .allowEmptyShould(true);

    /** 各功能 domain 包不得依赖本功能的 api 或 service。 */
    @ArchTest
    static final ArchRule domainMustNotDependOnApiOrService =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.sso.server.login.domain..",
                            "com.cu.sso.server.authentication.domain..",
                            "com.cu.sso.server.application.domain..",
                            "com.cu.sso.server.notification.domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server.login.api..",
                            "com.cu.sso.server.login.service..",
                            "com.cu.sso.server.authentication.api..",
                            "com.cu.sso.server.authentication.service..",
                            "com.cu.sso.server.application.api..",
                            "com.cu.sso.server.application.service..",
                            "com.cu.sso.server.notification.api..",
                            "com.cu.sso.server.notification.service..")
                    .allowEmptyShould(true);

    /** authentication 不得反向依赖 login；轨迹错误拆分后保持 login -> authentication 单向。 */
    @ArchTest
    static final ArchRule authenticationMustNotDependOnLogin =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.server.authentication..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server.login..")
                    .allowEmptyShould(true);

    /** 权限管理控制器不得穿透到授权模块的持久化实现。 */
    @ArchTest
    static final ArchRule permissionAdminMustNotDependOnInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.sso.server.admin.permission..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.permission.internal..")
                    .allowEmptyShould(true);

    /** 业务功能不得反向依赖管理端。 */
    @ArchTest
    static final ArchRule businessFeaturesMustNotDependOnAdmin =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.sso.server.login..",
                            "com.cu.sso.server.authentication..",
                            "com.cu.sso.server.application..",
                            "com.cu.sso.server.notification..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.sso.server.admin..")
                    .allowEmptyShould(true);

    /** web、cache、error 等基础设施不得依赖业务功能。 */
    @ArchTest
    static final ArchRule infrastructureMustNotDependOnBusinessFeatures =
            noClasses()
                    .that().resideInAnyPackage(
                            "com.cu.sso.server.web..",
                            "com.cu.sso.server.cache..",
                            "com.cu.sso.server.error..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.sso.server.login..",
                            "com.cu.sso.server.authentication..",
                            "com.cu.sso.server.application..",
                            "com.cu.sso.server.notification..",
                            "com.cu.sso.server.admin..")
                    .allowEmptyShould(true);
}
