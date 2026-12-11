package com.cu.identityhub.core.cache;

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
        JavaClasses classes = new ClassFileImporter().importPackages("com.cu.identityhub.core");
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "tools.jackson..",
                        "com.fasterxml.jackson..",
                        "org.springframework.data.redis..",
                        "io.lettuce..",
                        "com.cu.identityhub.kernel..",
                        "com.cu.identityhub.plugin.authentication..",
                        "com.cu.identityhub.plugin.application..",
                        "com.cu.identityhub.plugin.notification..",
                        "com.cu.identityhub.host.userdirectory..");
        rule.check(classes);
    }
}
