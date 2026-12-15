package com.cu.identityhub.host.file;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 文件域架构边界测试：api 保持零框架依赖，实现不依赖其它宿主域与应用端，持久化类型只在仓储层。
 *
 * @author kewen
 * @since 2026-12-15
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.file", importOptions = ImportOption.DoNotIncludeTests.class)
class FileArchitectureTest {

    /** api 包不得依赖 Spring、MyBatis、Servlet 或数据库实现。 */
    @ArchTest
    static final ArchRule apiMustStayFrameworkFree =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.file..")
                    .and().resideOutsideOfPackage("com.cu.identityhub.host.file.internal..")
                    .and().haveSimpleNameNotEndingWith("AutoConfiguration")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "com.baomidou..",
                            "jakarta.servlet..",
                            "javax.sql..")
                    .allowEmptyShould(true);

    /** 文件实现是被依赖的底座，不得依赖其他宿主域、内核或应用端。 */
    @ArchTest
    static final ArchRule implementationMustNotDependOnOtherHostDomains =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.file.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.application..",
                            "com.cu.identityhub.host.authentication..",
                            "com.cu.identityhub.host.notification..",
                            "com.cu.identityhub.host.userdirectory..",
                            "com.cu.identityhub.host.permission..",
                            "com.cu.identityhub.host.audit..",
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..")
                    .allowEmptyShould(true);

    /** Entity 与 Mapper 只能在文件持久化包内使用。 */
    @ArchTest
    static final ArchRule persistenceTypesStayInRepository =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.file.internal.entity..",
                            "com.cu.identityhub.host.file.internal.repository..")
                    .should().dependOnClassesThat()
                    .haveNameMatching("com.cu.identityhub.host.file.internal."
                            + "(entity.FileObjectEntity|entity.FileBlobEntity"
                            + "|repository.mapper.FileObjectMapper|repository.mapper.FileBlobMapper)")
                    .allowEmptyShould(true);
}
