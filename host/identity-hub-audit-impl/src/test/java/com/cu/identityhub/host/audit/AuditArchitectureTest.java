package com.cu.identityhub.host.audit;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束审计 api 的框架纯度、实现层的跨域边界与持久化类型归属。
 *
 * @author kewen
 * @since 2026-12-14
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.audit",
        importOptions = ImportOption.DoNotIncludeTests.class)
class AuditArchitectureTest {

    /** api 包不得依赖 Spring、MyBatis、Servlet 或数据库实现。 */
    @ArchTest
    static final ArchRule apiMustStayFrameworkFree =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.audit..")
                    .and().resideOutsideOfPackage("com.cu.identityhub.host.audit.internal..")
                    .and().haveSimpleNameNotEndingWith("AutoConfiguration")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "com.baomidou..",
                            "jakarta.servlet..",
                            "javax.sql..")
                    .allowEmptyShould(true);

    /** 审计实现不得依赖其他宿主域、内核或应用端。 */
    @ArchTest
    static final ArchRule implementationMustNotDependOnOtherHostDomains =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.audit.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.application..",
                            "com.cu.identityhub.host.authentication..",
                            "com.cu.identityhub.host.notification..",
                            "com.cu.identityhub.host.userdirectory..",
                            "com.cu.identityhub.host.permission..",
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..")
                    .allowEmptyShould(true);

    /** Elasticsearch 客户端类型只能在审计持久化与配置装配包内使用，不得泄漏到其他包。 */
    @ArchTest
    static final ArchRule elasticsearchClientTypesStayInPersistencePackages =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.audit.internal.repository..",
                            "com.cu.identityhub.host.audit.internal.config..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "co.elastic.clients..",
                            "org.elasticsearch.client..")
                    .allowEmptyShould(true);

    /** Entity 与 Mapper 只能在审计持久化包内使用。 */
    @ArchTest
    static final ArchRule persistenceTypesStayInRepository =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.audit.internal.entity..",
                            "com.cu.identityhub.host.audit.internal.repository..")
                    .should().dependOnClassesThat()
                    .haveNameMatching("com.cu.identityhub.host.audit.internal."
                            + "(entity.AuditEventEntity|repository.mapper.AuditEventMapper)")
                    .allowEmptyShould(true);
}
