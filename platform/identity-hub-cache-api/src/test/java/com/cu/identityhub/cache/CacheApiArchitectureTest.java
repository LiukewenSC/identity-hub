package com.cu.identityhub.cache;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 验证缓存契约模块只包含无框架依赖的契约与命名空间工具，不反向依赖任何实现或其他能力模块。
 *
 * @author kewen
 * @since 2026-12-31
 */
class CacheApiArchitectureTest {

    @Test
    void cacheApiDoesNotDependOnFrameworksImplementationsOrOtherModules() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.cache");
        ArchRule rule = noClasses()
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
}
