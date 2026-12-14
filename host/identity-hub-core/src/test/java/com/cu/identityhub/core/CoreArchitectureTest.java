package com.cu.identityhub.core;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 验证共享内核不依赖 Spring、Jackson、AMQP、Redis 或任何项目模块。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CoreArchitectureTest {

    @Test
    void coreDoesNotDependOnFrameworksOrOtherModules() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.cu.identityhub.core");
        ArchRule rule = noClasses()
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "org.springframework.data.redis..",
                        "org.springframework.amqp..",
                        "com.rabbitmq..",
                        "tools.jackson..",
                        "com.fasterxml.jackson..",
                        "io.lettuce..",
                        "com.cu.identityhub.cache..",
                        "com.cu.identityhub.mq..",
                        "com.cu.identityhub.host..",
                        "com.cu.identityhub.kernel..",
                        "com.cu.identityhub.admin..",
                        "com.cu.identityhub.portal..",
                        "com.cu.identityhub.starter..",
                        "com.cu.identityhub.plugin..");
        rule.check(classes);
    }
}
