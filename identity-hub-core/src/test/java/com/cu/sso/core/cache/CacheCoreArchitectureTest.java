package com.cu.sso.core.cache;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 验证共享内核不依赖 Spring、Jackson、Redis 或项目其他模块。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheCoreArchitectureTest {

    @Test
    void coreDoesNotDependOnFrameworksOrOtherModules() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.cu.sso.core");
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "tools.jackson..",
                        "com.fasterxml.jackson..",
                        "org.springframework.data.redis..",
                        "io.lettuce..",
                        "com.cu.sso.server..",
                        "com.cu.sso.plugin..",
                        "com.cu.sso.application..",
                        "com.cu.sso.notification..",
                        "com.cu.sso.user..");
        rule.check(classes);
    }
}
