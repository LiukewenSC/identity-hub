package com.cu.identityhub.file;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 文件能力架构边界测试：api 保持零框架依赖，实现不依赖其他平台能力、宿主域与应用端，持久化类型只在仓储层。
 *
 * @author kewen
 * @since 2026-12-15
 */
@AnalyzeClasses(packages = "com.cu.identityhub.file", importOptions = ImportOption.DoNotIncludeTests.class)
class FileArchitectureTest {

    /** api 包不得依赖 Spring、MyBatis、Servlet 或数据库实现。 */
    @ArchTest
    static final ArchRule apiMustStayFrameworkFree =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.file..")
                    .and().resideOutsideOfPackage("com.cu.identityhub.file.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "com.baomidou..",
                            "jakarta.servlet..",
                            "javax.sql..",
                            "software.amazon.awssdk..")
                    .allowEmptyShould(true);

    /** 文件实现是平台底座，不得依赖其他平台能力、宿主域、内核、应用端或插件。 */
    @ArchTest
    static final ArchRule implementationMustNotDependOnOtherHostDomains =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.file.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.cache..",
                            "com.cu.identityhub.mq..",
                            "com.cu.identityhub.crypto..",
                            "com.cu.identityhub.host.application..",
                            "com.cu.identityhub.host.authentication..",
                            "com.cu.identityhub.host.notification..",
                            "com.cu.identityhub.host.userdirectory..",
                            "com.cu.identityhub.host.permission..",
                            "com.cu.identityhub.host.audit..",
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..",
                            "com.cu.identityhub.starter..",
                            "com.cu.identityhub.plugin..")
                    .allowEmptyShould(true);

    /** Entity 与 Mapper 只能在文件持久化包内使用。 */
    @ArchTest
    static final ArchRule persistenceTypesStayInRepository =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.file.internal.entity..",
                            "com.cu.identityhub.file.internal.repository..")
                    .should().dependOnClassesThat()
                    .haveNameMatching("com.cu.identityhub.file.internal."
                            + "(entity.FileObjectEntity|entity.FileBlobEntity"
                            + "|repository.mapper.FileObjectMapper|repository.mapper.FileBlobMapper)")
                    .allowEmptyShould(true);
}
