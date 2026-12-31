package com.cu.identityhub.kernel.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;

/**
 * 约束内核与宿主域 impl 的边界：内核主代码只能依赖各域 api，
 * 不得穿透到任何域 impl 的内部持久化类型；插件实现依赖仅允许三项装配例外
 * （OIDC 配置解析器与 id_token 验签 Bean、邮箱/短信验证码发送端口），
 * 见 kernelMustNotDependOnPluginImplementations；Nimbus 只允许出现在 OIDC 应用插件内，
 * 见 kernelMustNotDependOnNimbus 与 hostAndKernelMainClassesMustNotDependOnNimbus。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = "com.cu.identityhub.kernel",
        importOptions = ImportOption.DoNotIncludeTests.class)
class KernelModuleBoundaryTest {

    /** 内核主代码不得依赖任何宿主域或平台能力 impl 的内部包。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnDomainInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.cache.internal..",
                            "com.cu.identityhub.mq.internal..",
                            "com.cu.identityhub.crypto.internal..",
                            "com.cu.identityhub.file.internal..",
                            "com.cu.identityhub.host.application.internal..",
                            "com.cu.identityhub.host.authentication.internal..",
                            "com.cu.identityhub.host.notification.internal..",
                            "com.cu.identityhub.host.userdirectory.internal..",
                            "com.cu.identityhub.host.dictionary.internal..",
                            "com.cu.identityhub.host.permission.internal..")
                    .allowEmptyShould(true);

    /** 内核主代码不得依赖消息实现模块；消息能力只通过 identity-hub-mq-api 契约使用。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnMqImplementation =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.mq.internal..")
                    .allowEmptyShould(true);

    /** 内核主代码不得直接依赖 Nimbus；id_token 验签经 OIDC 插件的验签 Bean，协议库只存在于该插件。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnNimbus =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.nimbusds..")
                    .allowEmptyShould(true);

    /**
     * 宿主内核与宿主域模块的主代码均不得引用 Nimbus 类型；Nimbus 只允许出现在
     * OIDC 应用插件（application-plugin-oidc）内。本测试同时以导入范围内的 OIDC 插件类
     * 确实依赖 Nimbus 作正向控制，避免禁令因未导入目标类而空转。
     */
    @Test
    void hostAndKernelMainClassesMustNotDependOnNimbus() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(
                        "com.cu.identityhub.kernel",
                        "com.cu.identityhub.host",
                        "com.cu.identityhub.plugin.application.oidc");

        noClasses()
                .that().resideInAnyPackage(
                        "com.cu.identityhub.kernel..",
                        "com.cu.identityhub.host..")
                .should().dependOnClassesThat()
                .resideInAPackage("com.nimbusds..")
                .allowEmptyShould(true)
                .check(classes);

        boolean oidcPluginUsesNimbus = StreamSupport.stream(classes.spliterator(), false)
                .filter(clazz -> clazz.getPackageName()
                        .startsWith("com.cu.identityhub.plugin.application.oidc"))
                .anyMatch(clazz -> clazz.getDirectDependenciesFromSelf().stream()
                        .anyMatch(dependency -> dependency.getTargetClass().getPackageName()
                                .startsWith("com.nimbusds")));
        assertThat(oidcPluginUsesNimbus)
                .as("导入范围内的 OIDC 应用插件类应依赖 Nimbus（正向控制）")
                .isTrue();
    }

    /**
     * 内核主代码不得依赖插件实现包，集中列明的装配例外只有三项：
     * plugin.application.oidc（内部客户端回环登录的配置解析器与 id_token 验签 Bean）、
     * plugin.authentication.emailcode 与 plugin.authentication.smscode
     * （内核内验证码通知桥接实现的发送端口）。
     */
    @ArchTest
    static final ArchRule kernelMustNotDependOnPluginImplementations =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.plugin.application.oauth2..",
                            "com.cu.identityhub.plugin.application.saml..",
                            "com.cu.identityhub.plugin.authentication.oidc..",
                            "com.cu.identityhub.plugin.authentication.password..",
                            "com.cu.identityhub.plugin.authentication.saml..",
                            "com.cu.identityhub.plugin.notification.email..",
                            "com.cu.identityhub.plugin.notification.sms..",
                            "com.cu.identityhub.plugin.notification.serverchan..")
                    .allowEmptyShould(true);
}
