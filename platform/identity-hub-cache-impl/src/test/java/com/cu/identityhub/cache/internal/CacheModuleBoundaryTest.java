package com.cu.identityhub.cache.internal;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束缓存能力边界：api 包无框架/实现依赖，实现包不反向依赖宿主域、内核、应用端、插件或其他能力模块。
 *
 * @author kewen
 * @since 2026-12-31
 */
class CacheModuleBoundaryTest {

    @Test
    void cacheApiDoesNotDependOnFrameworksOrImplementations() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.cache");
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.cu.identityhub.cache..")
                .and().resideOutsideOfPackage("com.cu.identityhub.cache.internal..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "com.baomidou..",
                        "tools.jackson..",
                        "com.fasterxml.jackson..",
                        "io.lettuce..",
                        "com.rabbitmq..",
                        "com.cu.identityhub.cache.internal..",
                        "com.cu.identityhub.mq..",
                        "com.cu.identityhub.crypto..",
                        "com.cu.identityhub.file..",
                        "com.cu.identityhub.host..",
                        "com.cu.identityhub.kernel..",
                        "com.cu.identityhub.admin..",
                        "com.cu.identityhub.portal..",
                        "com.cu.identityhub.starter..",
                        "com.cu.identityhub.plugin..");
        rule.check(classes);
    }

    @Test
    void cacheImplementationDoesNotDependOnHostOrOtherPlatformCapabilities() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.cache.internal");
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "com.cu.identityhub.mq..",
                        "com.cu.identityhub.crypto..",
                        "com.cu.identityhub.file..",
                        "com.cu.identityhub.host..",
                        "com.cu.identityhub.kernel..",
                        "com.cu.identityhub.admin..",
                        "com.cu.identityhub.portal..",
                        "com.cu.identityhub.starter..",
                        "com.cu.identityhub.plugin..");
        rule.check(classes);
    }
}
