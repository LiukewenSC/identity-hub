package com.cu.identityhub.starter;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 校验插件依赖白名单边界：插件只能引用共享内核、经 plugin-core 暴露的缓存契约与白名单加密契约 api，
 * 不得引用宿主业务域、文件/消息平台 api、任何实现、内核或应用端类型。
 *
 * @author kewen
 * @since 2026-12-31
 */
@AnalyzeClasses(packages = "com.cu.identityhub.plugin",
        importOptions = ImportOption.DoNotIncludeTests.class)
class PluginDependencyBoundaryTest {

    /** 插件不得依赖宿主业务域 api/impl、文件/消息平台 api、平台实现 internal 包、内核或应用端。 */
    @ArchTest
    static final ArchRule pluginsMayOnlyDependOnWhitelistedHostApi =
            noClasses()
                    .that().resideInAPackage("com.cu.identityhub.plugin..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.cu.identityhub.host.application..",
                            "com.cu.identityhub.host.authentication..",
                            "com.cu.identityhub.host.notification..",
                            "com.cu.identityhub.host.userdirectory..",
                            "com.cu.identityhub.host.permission..",
                            "com.cu.identityhub.host.dictionary..",
                            "com.cu.identityhub.host.audit..",
                            "com.cu.identityhub.file..",
                            "com.cu.identityhub.mq..",
                            "com.cu.identityhub.cache.internal..",
                            "com.cu.identityhub.mq.internal..",
                            "com.cu.identityhub.crypto.internal..",
                            "com.cu.identityhub.file.internal..",
                            "com.cu.identityhub.kernel..",
                            "com.cu.identityhub.admin..",
                            "com.cu.identityhub.portal..",
                            "com.cu.identityhub.starter..")
                    .allowEmptyShould(true);
}
