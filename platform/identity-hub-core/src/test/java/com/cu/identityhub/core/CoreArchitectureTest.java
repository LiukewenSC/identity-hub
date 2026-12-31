package com.cu.identityhub.core;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证共享内核只承载无运行期实现的共享原语与纯工具，不依赖框架、平台能力契约或任何项目模块。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CoreArchitectureTest {

    private static final List<String> FORBIDDEN_CAPABILITY_PACKAGES = List.of(
            "com.cu.identityhub.cache",
            "com.cu.identityhub.mq",
            "com.cu.identityhub.core.file");

    @Test
    void coreDoesNotDependOnFrameworksOrOtherModules() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.core");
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
                        "com.baomidou..",
                        "org.bouncycastle..",
                        "software.amazon.awssdk..",
                        "com.cu.identityhub.cache..",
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
    void coreDoesNotContainCapabilityContractOrImplementationPackages() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.cu.identityhub.core");
        for (String forbidden : FORBIDDEN_CAPABILITY_PACKAGES) {
            boolean present = classes.stream()
                    .anyMatch(javaClass -> javaClass.getPackageName().equals(forbidden)
                            || javaClass.getPackageName().startsWith(forbidden + "."));
            assertTrue(!present, "core must not contain capability package: " + forbidden);
        }
    }
}
