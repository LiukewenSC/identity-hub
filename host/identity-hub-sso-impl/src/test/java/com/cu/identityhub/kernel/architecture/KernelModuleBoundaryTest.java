package com.cu.identityhub.kernel.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 约束内核与宿主域 impl 的边界：内核主代码只能依赖各域 api，
 * 不得穿透到任何域 impl 的内部持久化类型；插件实现依赖仅允许三项装配例外
 * （OIDC 配置解析器、邮箱/短信验证码发送端口），见 kernelMustNotDependOnPluginImplementations。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AnalyzeClasses(packages = "com.cu.identityhub.kernel",
        importOptions = ImportOption.DoNotIncludeTests.class)
class KernelModuleBoundaryTest {

    /** 内核主代码不得依赖任何宿主域 impl 的内部包。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnDomainInternal =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.application.internal..",
                            "com.cu.identityhub.host.authentication.internal..",
                            "com.cu.identityhub.host.notification.internal..",
                            "com.cu.identityhub.host.userdirectory.internal..",
                            "com.cu.identityhub.host.permission.internal..")
                    .allowEmptyShould(true);

    /** 内核主代码不得依赖消息实现模块；消息能力只通过 core 的契约使用。 */
    @ArchTest
    static final ArchRule kernelMustNotDependOnMqImplementation =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.kernel..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("com.cu.identityhub.mq..")
                    .allowEmptyShould(true);

    /**
     * 内核主代码不得依赖插件实现包，集中列明的装配例外只有三项：
     * plugin.application.oidc（内部客户端回环登录的配置解析器）、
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
