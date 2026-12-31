package com.cu.identityhub.mq.internal;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束消息能力边界：api 包无框架/实现依赖，实现包不反向依赖宿主域、内核、应用端、插件或缓存实现。
 *
 * @author kewen
 * @since 2026-12-14
 */
class MqModuleBoundaryTest {

    @Test
    void mqApiDoesNotDependOnFrameworksOrImplementations() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.mq");
        ArchRule rule = noClasses()
                .that().resideInAPackage("com.cu.identityhub.mq..")
                .and().resideOutsideOfPackage("com.cu.identityhub.mq.internal..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "com.baomidou..",
                        "tools.jackson..",
                        "com.fasterxml.jackson..",
                        "com.rabbitmq..",
                        "com.cu.identityhub.mq.internal..",
                        "com.cu.identityhub.cache..",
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
    void mqImplementationDoesNotDependOnHostOrOtherPlatformCapabilities() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.mq.internal");
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "com.cu.identityhub.cache..",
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
