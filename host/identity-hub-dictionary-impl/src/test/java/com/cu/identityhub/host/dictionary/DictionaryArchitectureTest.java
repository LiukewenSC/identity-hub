package com.cu.identityhub.host.dictionary;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束数据字典域边界：api 无框架依赖，实现不依赖其他宿主域，Entity/Mapper 只在持久化层，装配类自注册。
 *
 * @author kewen
 * @since 2026-12-30
 */
@AnalyzeClasses(packages = "com.cu.identityhub.host.dictionary", importOptions = ImportOption.DoNotIncludeTests.class)
class DictionaryArchitectureTest {

    /** api 包只承载契约与值对象，不得依赖 Spring/MyBatis/Jackson/Servlet。 */
    @ArchTest
    static final ArchRule apiMustStayFrameworkFree =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.dictionary..")
                    .and().resideOutsideOfPackage("com.cu.identityhub.host.dictionary.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..",
                            "com.baomidou..",
                            "tools.jackson..",
                            "jakarta.servlet..",
                            "javax.sql..")
                    .allowEmptyShould(true);

    /** 公网可见的 api 类型不得引用 internal 实现。 */
    @ArchTest
    static final ArchRule publicApiMustNotDependOnInternal =
            noClasses()
                    .that().resideOutsideOfPackage("com.cu.identityhub.host.dictionary.internal..")
                    .and().haveNameNotMatching(".*Test")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.host.dictionary.internal..")
                    .allowEmptyShould(true);

    /** 数据字典实现是被依赖的底座，不得反向依赖用户目录、权限、内核或应用端。 */
    @ArchTest
    static final ArchRule implementationMustNotDependOnOtherHostDomains =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.host.dictionary.internal..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.userdirectory..",
                            "com.cu.identityhub.host.permission..",
                            "com.cu.identityhub.host.application..",
                            "com.cu.identityhub.host.authentication..",
                            "com.cu.identityhub.host.notification..",
                            "com.cu.identityhub.host.audit..",
                            "com.cu.identityhub.host.file..",
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..")
                    .allowEmptyShould(true);

    /** Entity 与 Mapper 仅允许仓储实现、持久化装配与 Mapper 包本身访问。 */
    @ArchTest
    static final ArchRule entitiesAndMappersStayInPersistenceLayer =
            noClasses()
                    .that().resideOutsideOfPackages(
                            "com.cu.identityhub.host.dictionary.internal.repository..",
                            "com.cu.identityhub.host.dictionary.internal.mapper..",
                            "com.cu.identityhub.host.dictionary.internal.entity..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.dictionary.internal.entity..",
                            "com.cu.identityhub.host.dictionary.internal.mapper..")
                    .allowEmptyShould(true);
}
